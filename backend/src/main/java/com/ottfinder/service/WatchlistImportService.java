package com.ottfinder.service;

import com.ottfinder.dto.request.ImportAddRequest;
import com.ottfinder.dto.response.ImportAddResult;
import com.ottfinder.dto.response.ImportPreviewItem;
import com.ottfinder.dto.response.ImportPreviewItem.Candidate;
import com.ottfinder.dto.response.ImportPreviewItem.Status;
import com.ottfinder.dto.response.ImportPreviewPage;
import com.ottfinder.dto.response.MovieSearchResult;
import com.ottfinder.exception.ExternalApiException;
import com.ottfinder.security.FirebasePrincipal;
import com.ottfinder.service.TitleListParser.ParsedLine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class WatchlistImportService {

    public static final int MAX_TITLES = 500;
    public static final int PAGE_SIZE = 40;
    private static final int MAX_FREE_TEXT = 5000;
    // Small batches keep within TMDB's rate limit and the executor's queue
    private static final int BATCH_SIZE = 5;

    private final TMDBService tmdbService;
    private final WatchlistService watchlistService;
    private final AiService aiService;
    private final Executor apiCallExecutor;

    public WatchlistImportService(TMDBService tmdbService,
                                  WatchlistService watchlistService,
                                  AiService aiService,
                                  @Qualifier("apiCallExecutor") Executor apiCallExecutor) {
        this.tmdbService = tmdbService;
        this.watchlistService = watchlistService;
        this.aiService = aiService;
        this.apiCallExecutor = apiCallExecutor;
    }

    public ImportPreviewPage preview(FirebasePrincipal principal, String text, boolean freeText, int offset) {
        if (freeText && text.length() > MAX_FREE_TEXT) {
            throw new IllegalArgumentException(
                    "The AI option reads up to 5,000 characters. Untick it for a list.");
        }
        List<ParsedLine> lines = freeText ? extractFromProse(text) : TitleListParser.parse(text);

        Map<String, ParsedLine> unique = new LinkedHashMap<>();
        lines.forEach(l -> unique.putIfAbsent(
                l.skipped() ? "skipped|" + l.input() : TitleListParser.key(l.title()) + "|" + l.year(), l));
        List<ParsedLine> all = List.copyOf(unique.values());
        if (all.stream().filter(l -> !l.skipped()).count() > MAX_TITLES) {
            throw new IllegalArgumentException("Import up to " + MAX_TITLES + " titles at a time");
        }
        int from = Math.min(offset, all.size());
        int to = Math.min(from + PAGE_SIZE, all.size());
        List<ParsedLine> todo = all.subList(from, to);

        Set<String> owned = watchlistService.watchlistKeys(principal);
        List<ImportPreviewItem> items = new ArrayList<>();
        for (int i = 0; i < todo.size(); i += BATCH_SIZE) {
            List<CompletableFuture<ImportPreviewItem>> batch = todo
                    .subList(i, Math.min(i + BATCH_SIZE, todo.size())).stream()
                    .map(line -> CompletableFuture
                            .supplyAsync(() -> lookUp(line, owned), apiCallExecutor)
                            .completeOnTimeout(failed(line), 12, TimeUnit.SECONDS))
                    .toList();
            batch.forEach(f -> items.add(f.join()));
        }
        return new ImportPreviewPage(items, to < all.size() ? to : null, all.size());
    }

    public List<ImportAddResult> add(FirebasePrincipal principal, List<ImportAddRequest.Item> items) {
        return items.stream()
                .distinct()
                .map(item -> {
                    ImportAddResult.Status status;
                    try {
                        status = watchlistService.addExact(principal, item.tmdbId(), item.mediaType());
                    } catch (Exception ex) {
                        log.warn("Import failed for tmdbId={}: {}", item.tmdbId(), ex.getMessage());
                        status = ImportAddResult.Status.FAILED;
                    }
                    return new ImportAddResult(item.tmdbId(), item.mediaType(), status);
                })
                .toList();
    }

    private List<ParsedLine> extractFromProse(String text) {
        String haystack = " " + TitleListParser.words(text) + " ";
        // Only titles that really appear in the text are kept, so the AI cannot introduce one
        return aiService.extractTitles(text).stream()
                .filter(t -> !TitleListParser.words(t).isEmpty()
                        && haystack.contains(" " + TitleListParser.words(t) + " "))
                .map(t -> new ParsedLine(t, t, null, null, null, false))
                .toList();
    }

    private ImportPreviewItem lookUp(ParsedLine line, Set<String> owned) {
        if (line.skipped()) {
            return new ImportPreviewItem(line.input(), line.title(), null, Status.SKIPPED, List.of());
        }
        try {
            Map<String, Candidate> matches = new LinkedHashMap<>();
            collectExact(line.title(), line.year(), owned, matches);
            if (line.fullTitle() != null) collectExact(line.fullTitle(), null, owned, matches);

            Status status = switch (matches.size()) {
                case 0 -> Status.NOT_FOUND;
                case 1 -> Status.MATCHED;
                default -> Status.AMBIGUOUS;
            };
            return new ImportPreviewItem(line.input(), line.title(), line.rating(), status,
                    List.copyOf(matches.values()));
        } catch (ExternalApiException ex) {
            return failed(line);
        }
    }

    private void collectExact(String title, Integer year, Set<String> owned, Map<String, Candidate> into) {
        String wanted = TitleListParser.key(title);
        if (wanted.isEmpty()) return;
        for (MovieSearchResult r : tmdbService.searchStrict(title)) {
            if (!wanted.equals(TitleListParser.key(r.title()))) continue;
            if (year != null && (r.releaseDate() == null || !r.releaseDate().startsWith(year.toString()))) continue;
            String id = r.mediaType() + ":" + r.tmdbId();
            into.put(id, new Candidate(r.tmdbId(), r.mediaType(), r.title(), r.releaseDate(),
                    r.posterUrl(), owned.contains(id)));
        }
    }

    private ImportPreviewItem failed(ParsedLine line) {
        return new ImportPreviewItem(line.input(), line.title(), line.rating(), Status.LOOKUP_FAILED, List.of());
    }
}
