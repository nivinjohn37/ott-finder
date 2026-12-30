package com.ottfinder.service;

import com.ottfinder.dto.response.ImportPreviewItem;
import com.ottfinder.dto.response.ImportPreviewItem.Status;
import com.ottfinder.dto.response.MovieSearchResult;
import com.ottfinder.exception.ExternalApiException;
import com.ottfinder.security.FirebasePrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WatchlistImportServiceTest {

    @Mock TMDBService tmdbService;
    @Mock WatchlistService watchlistService;
    @Mock AiService aiService;

    private WatchlistImportService service;
    private final FirebasePrincipal principal = new FirebasePrincipal("uid", "a@example.com", "A");

    @BeforeEach
    void setUp() {
        service = new WatchlistImportService(tmdbService, watchlistService, aiService, Runnable::run);
        when(watchlistService.watchlistKeys(principal)).thenReturn(Set.of("tv:1"));
    }

    private MovieSearchResult result(int id, String title, String type) {
        return new MovieSearchResult(id, title, null, null, null, "2024-01-01", type, 7.0, List.of());
    }

    @Test
    void sortsLinesIntoMatchedAmbiguousNotFoundAndFailed() {
        when(tmdbService.searchStrict("Black Doves")).thenReturn(List.of(result(1, "Black Doves", "tv")));
        // one space before the number, so the whole line is also tried as a title
        when(tmdbService.searchStrict("Black Doves 7.2")).thenReturn(List.of());
        when(tmdbService.searchStrict("Corporate"))
                .thenReturn(List.of(result(2, "Corporate", "tv"), result(3, "Corporate", "movie")));
        when(tmdbService.searchStrict("Afsos")).thenReturn(List.of(result(4, "Afsos Nahi", "movie")));
        when(tmdbService.searchStrict("Velma")).thenThrow(new ExternalApiException("TMDB", "down"));

        List<ImportPreviewItem> items =
                service.preview(principal, "Black Doves 7.2\nCorporate\nAfsos\nVelma", false, 0).items();

        assertThat(items).extracting(ImportPreviewItem::status).containsExactly(
                Status.MATCHED, Status.AMBIGUOUS, Status.NOT_FOUND, Status.LOOKUP_FAILED);
        assertThat(items.get(0).candidates().get(0).inWatchlist()).isTrue();
        assertThat(items.get(2).candidates()).isEmpty();
    }

    @Test
    void freeTextDropsTitlesThatAreNotInTheText() {
        String text = "you have to watch black doves this weekend";
        when(aiService.extractTitles(text)).thenReturn(List.of("black doves", "Slow Horses"));
        when(tmdbService.searchStrict("black doves")).thenReturn(List.of(result(1, "Black Doves", "tv")));

        assertThat(service.preview(principal, text, true, 0).items())
                .extracting(ImportPreviewItem::title).containsExactly("black doves");
    }

    @Test
    void longListsArePagedAndHeadingsAreNotSearched() {
        StringBuilder text = new StringBuilder("Films\nMovie\tIMDb\n");
        for (int i = 1; i <= 50; i++) text.append("Film number ").append(i).append("\t7.0\n");
        when(tmdbService.searchStrict(org.mockito.ArgumentMatchers.anyString())).thenReturn(List.of());

        var first = service.preview(principal, text.toString(), false, 0);
        var second = service.preview(principal, text.toString(), false, first.nextOffset());

        assertThat(first.total()).isEqualTo(52);
        assertThat(first.items()).hasSize(40);
        assertThat(first.items()).filteredOn(i -> i.status() == Status.SKIPPED).hasSize(2);
        assertThat(second.items()).hasSize(12);
        assertThat(second.nextOffset()).isNull();
    }
}
