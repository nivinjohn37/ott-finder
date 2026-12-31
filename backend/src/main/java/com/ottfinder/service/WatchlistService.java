package com.ottfinder.service;

import com.ottfinder.config.RequestCountry;
import com.ottfinder.dto.response.ImportAddResult;
import com.ottfinder.dto.response.MovieSearchResult;
import com.ottfinder.dto.response.OttAvailability;
import com.ottfinder.dto.response.WatchlistItem;
import com.ottfinder.entity.Movie;
import com.ottfinder.entity.User;
import com.ottfinder.entity.Watchlist;
import com.ottfinder.exception.MovieNotFoundException;
import com.ottfinder.exception.WatchlistLimitException;
import com.ottfinder.repository.MovieRepository;
import com.ottfinder.repository.UserRepository;
import com.ottfinder.repository.WatchlistRepository;
import com.ottfinder.security.FirebasePrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
@Slf4j
public class WatchlistService {

    private static final int FREE_TIER_LIMIT = 5;
    private static final int AVAILABILITY_WAIT_SECONDS = 10;

    // Not a bean, so it does not change which executor plain @Async methods use
    private final ExecutorService availabilityExecutor = Executors.newFixedThreadPool(8, task -> {
        Thread thread = new Thread(task, "availability");
        thread.setDaemon(true);
        return thread;
    });

    @Value("${tmdb.image-base-url}")
    private String imageBaseUrl;

    private final WatchlistRepository watchlistRepository;
    private final UserRepository userRepository;
    private final MovieRepository movieRepository;
    private final TMDBService tmdbService;
    private final OTTAvailabilityService ottAvailabilityService;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    // Deliberately not transactional: it waits on external lookups and must not hold a DB connection
    public List<WatchlistItem> getWatchlist(FirebasePrincipal principal) {
        // Platform data lives in ott:availability:{tmdbId} (6h TTL, per-movie).
        // Baking platforms into a watchlist-level cache causes stale data when
        // JustWatch results change, so we skip the list-level cache entirely.
        User user = userRepository.findByFirebaseUid(principal.uid()).orElse(null);
        if (user == null) return Collections.emptyList();

        return toWatchlistItems(watchlistRepository.findByUserIdWithMovie(user.getId()));
    }

    /**
     * Looks up platforms in parallel so a long list does not time out. Titles still pending after
     * the wait are returned without platforms; their lookups finish and fill the cache.
     */
    private List<WatchlistItem> toWatchlistItems(List<Watchlist> entries) {
        String country = RequestCountry.current();  // the lookups below run on other threads
        List<CompletableFuture<WatchlistItem>> futures = entries.stream()
                .map(w -> CompletableFuture
                        .supplyAsync(() -> toWatchlistItem(w, country), availabilityExecutor)
                        .exceptionally(ex -> toWatchlistItem(w, Collections.emptyList())))
                .toList();
        try {
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                    .get(AVAILABILITY_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ex) {
            log.warn("Watchlist availability still loading for some titles");
        }
        List<WatchlistItem> items = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            WatchlistItem done = futures.get(i).getNow(null);
            items.add(done != null ? done : toWatchlistItem(entries.get(i), Collections.emptyList()));
        }
        return items;
    }

    @Transactional
    public WatchlistItem addToWatchlist(FirebasePrincipal principal, Integer tmdbId, String mediaType) {
        User user = getOrCreateUser(principal);

        if (!"admin".equals(user.getRole()) && watchlistRepository.countByUserId(user.getId()) >= FREE_TIER_LIMIT) {
            throw new WatchlistLimitException();
        }

        Movie movie = movieRepository.findByTmdbId(tmdbId)
                .orElseGet(() -> fetchAndSaveMovie(tmdbId, mediaType, true));

        if (movie.getGenres() == null) {
            backfillGenres(movie, mediaType);
        }

        Watchlist entry = watchlistRepository.save(
                Watchlist.builder().user(user).movie(movie).build()
        );

        invalidateCache(user.getId());
        eventPublisher.publishEvent(new BadgeCheckEvent(user.getId()));
        return toWatchlistItem(entry);
    }

    /** "movie:123" / "tv:123" for everything already on the user's watchlist. */
    @Transactional(readOnly = true)
    public Set<String> watchlistKeys(FirebasePrincipal principal) {
        return userRepository.findByFirebaseUid(principal.uid())
                .map(user -> watchlistRepository.findByUserIdWithMovie(user.getId()).stream()
                        .map(w -> w.getMovie().getMediaType() + ":" + w.getMovie().getTmdbId())
                        .collect(Collectors.toSet()))
                .orElseGet(Collections::emptySet);
    }

    /** Adds exactly this title or nothing: never falls back to the other media type. */
    @Transactional
    public ImportAddResult.Status addExact(FirebasePrincipal principal, Integer tmdbId, String mediaType) {
        User user = getOrCreateUser(principal);

        Movie movie = movieRepository.findByTmdbId(tmdbId).orElse(null);
        // movies.tmdb_id is unique, so a row of the other type is a different title
        if (movie != null && !mediaType.equals(movie.getMediaType())) return ImportAddResult.Status.CONFLICT;
        if (movie != null && watchlistRepository.existsByUserIdAndMovieId(user.getId(), movie.getId())) {
            return ImportAddResult.Status.ALREADY_ADDED;
        }
        if (!"admin".equals(user.getRole()) && watchlistRepository.countByUserId(user.getId()) >= FREE_TIER_LIMIT) {
            return ImportAddResult.Status.LIMIT_REACHED;
        }
        if (movie == null) movie = fetchAndSaveMovie(tmdbId, mediaType, false);

        watchlistRepository.save(Watchlist.builder().user(user).movie(movie).build());
        eventPublisher.publishEvent(new BadgeCheckEvent(user.getId()));
        return ImportAddResult.Status.ADDED;
    }

    @Transactional
    public void removeFromWatchlist(FirebasePrincipal principal, Long watchlistId) {
        User user = getOrCreateUser(principal);
        Watchlist entry = watchlistRepository.findById(watchlistId)
                .filter(w -> w.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new MovieNotFoundException(-1));

        watchlistRepository.delete(entry);
        invalidateCache(user.getId());
    }

    public WatchlistItem toggleWatched(FirebasePrincipal principal, Long watchlistId) {
        User user = getOrCreateUser(principal);
        Watchlist entry = watchlistRepository.findById(watchlistId)
                .filter(w -> w.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new MovieNotFoundException(-1));

        entry.setWatchedAt(entry.getWatchedAt() == null ? OffsetDateTime.now() : null);
        watchlistRepository.save(entry);
        invalidateCache(user.getId());
        eventPublisher.publishEvent(new BadgeCheckEvent(user.getId()));
        return toWatchlistItem(entry);
    }

    @Transactional(readOnly = true)
    public List<WatchlistItem> getExpiring(FirebasePrincipal principal) {
        User user = userRepository.findByFirebaseUid(principal.uid()).orElse(null);
        if (user == null) return Collections.emptyList();
        OffsetDateTime cutoff = OffsetDateTime.now().plusDays(7);
        return watchlistRepository
                .findExpiringByUserId(user.getId(), cutoff)
                .stream()
                .map(w -> toWatchlistItem(w))
                .toList();
    }

    private User getOrCreateUser(FirebasePrincipal principal) {
        return userRepository.findByFirebaseUid(principal.uid())
                .orElseGet(() -> userRepository.save(User.builder()
                        .firebaseUid(principal.uid())
                        .email(principal.email() != null
                                ? principal.email()
                                : principal.uid() + "@firebase.local")
                        .displayName(principal.displayName())
                        .build()));
    }

    private void backfillGenres(Movie movie, String mediaType) {
        try {
            String resolvedType = "tv".equals(mediaType) ? "tv" : "movie";
            var detail = tmdbService.getDetails(movie.getTmdbId(), resolvedType);
            if (detail == null) detail = tmdbService.getDetails(movie.getTmdbId(),
                    "tv".equals(resolvedType) ? "movie" : "tv");
            if (detail != null && detail.genres() != null && !detail.genres().isEmpty()) {
                movie.setGenres(String.join(",", detail.genres()));
                movieRepository.save(movie);
            }
        } catch (Exception ex) {
            log.warn("Genre backfill failed for tmdbId={}: {}", movie.getTmdbId(), ex.getMessage());
        }
    }

    private Movie fetchAndSaveMovie(Integer tmdbId, String mediaType, boolean allowTvFallback) {
        String resolvedType = "tv".equals(mediaType) ? "tv" : "movie";
        var detail = tmdbService.getDetails(tmdbId, resolvedType);
        if (detail == null && allowTvFallback && "movie".equals(resolvedType)) {
            detail = tmdbService.getDetails(tmdbId, "tv");
            resolvedType = "tv";
        }
        if (detail == null) throw new MovieNotFoundException(tmdbId);

        String type = resolvedType;
        var d = detail;
        return movieRepository.save(Movie.builder()
                .tmdbId(tmdbId)
                .title(d.title())
                .posterPath(extractPath(d.posterUrl()))
                .backdropPath(extractPath(d.backdropUrl()))
                .overview(d.overview())
                .releaseDate(parseDate(d.releaseDate()))
                .voteAverage(d.voteAverage() != null ? BigDecimal.valueOf(d.voteAverage()) : null)
                .voteCount(d.voteCount())
                .mediaType(type)
                .genres(d.genres() != null && !d.genres().isEmpty()
                        ? String.join(",", d.genres()) : null)
                .build());
    }

    private WatchlistItem toWatchlistItem(Watchlist w) {
        return toWatchlistItem(w, RequestCountry.current());
    }

    private WatchlistItem toWatchlistItem(Watchlist w, String country) {
        Movie m = w.getMovie();
        // Use OTTAvailabilityService (Redis-first → JustWatch fallback) so the
        // watchlist shows the same platforms as the movie detail page.
        List<OttAvailability> platforms = ottAvailabilityService
                .findAvailability(m.getTmdbId(), m.getMediaType(), m.getTitle(), country);
        return toWatchlistItem(w, platforms);
    }

    private WatchlistItem toWatchlistItem(Watchlist w, List<OttAvailability> platforms) {
        Movie m = w.getMovie();
        List<OttAvailability> expiring = platforms.stream()
                .filter(p -> p.availableUntil() != null)
                .filter(p -> {
                    try {
                        return OffsetDateTime.parse(p.availableUntil())
                                .isBefore(OffsetDateTime.now().plusDays(7));
                    } catch (Exception ex) {
                        return false;
                    }
                })
                .toList();

        MovieSearchResult movie = new MovieSearchResult(
                m.getTmdbId(), m.getTitle(),
                m.getPosterPath() != null ? imageBaseUrl + m.getPosterPath() : null,
                m.getBackdropPath() != null ? imageBaseUrl + m.getBackdropPath() : null,
                m.getOverview(),
                m.getReleaseDate() != null ? m.getReleaseDate().toString() : null,
                m.getMediaType(),
                m.getVoteAverage() != null ? m.getVoteAverage().doubleValue() : null,
                platforms
        );

        return new WatchlistItem(
                w.getId(), movie,
                w.getAddedAt() != null ? w.getAddedAt().toString() : null,
                w.getWatchedAt() != null ? w.getWatchedAt().toString() : null,
                expiring
        );
    }

    private void invalidateCache(Long userId) {
        // watchlist:user:{userId} list cache removed — platform data is served
        // from per-movie ott:availability:{tmdbId} keys (6h TTL, always fresh).
        // This method is kept as a no-op so call sites need no changes.
    }

    private String extractPath(String imageUrl) {
        if (imageUrl == null) return null;
        int idx = imageUrl.lastIndexOf("/t/p/w500");
        return idx >= 0 ? imageUrl.substring(idx + 9) : imageUrl;
    }

    private LocalDate parseDate(String date) {
        if (date == null || date.isBlank()) return null;
        try {
            return LocalDate.parse(date);
        } catch (Exception ex) {
            return null;
        }
    }
}
