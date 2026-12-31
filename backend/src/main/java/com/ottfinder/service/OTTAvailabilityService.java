package com.ottfinder.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ottfinder.config.RequestCountry;
import com.ottfinder.dto.response.OttAvailability;
import com.ottfinder.repository.MovieAvailabilityRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class OTTAvailabilityService {

    private final RestTemplate restTemplate;
    private final StringRedisTemplate redisTemplate;
    private final MovieAvailabilityRepository availabilityRepository;
    private final ObjectMapper objectMapper;

    private static final String JUSTWATCH_GRAPHQL_URL = "https://apis.justwatch.com/graphql";
    private static final String JUSTWATCH_IMAGE_URL = "https://images.justwatch.com";
    private static final Duration AVAILABILITY_TTL = Duration.ofHours(6);
    private static final Set<String> INCLUDED_OFFERS = Set.of("FLATRATE", "FREE", "ADS");
    private static final Pattern VARIANT_SUFFIX =
            Pattern.compile(
            "( Amazon Channel| Apple TV Channel| Basic with Ads| Standard with Ads| with Ads| Premium)$",
            Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> KEY_ALIASES =
            Map.of("amazonprimevideo", "primevideo", "appletvplus", "appletv");
    private static final Map<String, String> DISPLAY_NAMES = Map.of(
            "primevideo", "Prime Video", "disneyplus", "Disney+",
            "paramountplus", "Paramount+", "appletv", "Apple TV+", "binge", "Binge");

    public List<OttAvailability> findAvailability(Integer tmdbId, String mediaType, String title) {
        return findAvailability(tmdbId, mediaType, title, RequestCountry.current());
    }

    public List<OttAvailability> findAvailability(Integer tmdbId, String mediaType, String title, String country) {
        String type = "tv".equals(mediaType) ? "tv" : "movie";
        String cacheKey = "ott:availability:" + country.toLowerCase() + ":v2:" + type + ":" + tmdbId;
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            return deserializeList(cached);
        }

        // Admin-seeded Australian entries take precedence; JustWatch fills the rest
        List<OttAvailability> seeded = fetchFromDb(tmdbId, country);
        List<OttAvailability> jw = fetchFromJustWatch(tmdbId, type, title, country);

        Map<String, OttAvailability> merged = new LinkedHashMap<>();
        seeded.forEach(a -> merged.put(a.platformName(), a));
        if (jw != null) jw.forEach(a -> merged.putIfAbsent(a.platformName(), a));

        List<OttAvailability> result = List.copyOf(merged.values());
        if (jw != null) cache(cacheKey, result);  // a failed lookup is retried next time
        return result;
    }

    private List<OttAvailability> fetchFromDb(Integer tmdbId, String country) {
        try {
            return availabilityRepository.findByMovieTmdbId(tmdbId).stream()
                    .filter(ma -> country.equals(ma.getPlatform().getCountryCode()))
                    .map(ma -> new OttAvailability(
                            ma.getPlatform().getName(),
                            ma.getPlatform().getDisplayName(),
                            ma.getPlatform().getLogoUrl(),
                            ma.getDeepLink(),
                            ma.getAvailableUntil() != null ? ma.getAvailableUntil().toString() : null
                    ))
                    .toList();
        } catch (Exception ex) {
            log.warn("DB availability fetch failed for tmdbId={}: {}", tmdbId, ex.getMessage());
            return Collections.emptyList();
        }
    }

    /** @return null when the lookup itself failed, an empty list when nothing is available */
    @SuppressWarnings("unchecked")
    private List<OttAvailability> fetchFromJustWatch(Integer tmdbId, String type, String title, String country) {
        try {
            String safeTitle = title.replace("\\", "\\\\").replace("\"", "\\\"");
            String query = """
                    query {
                      popularTitles(country: %2$s, first: 10, filter: { searchQuery: "%1$s" }) {
                        edges {
                          node {
                            objectType
                            content(country: %2$s, language: "en") {
                              externalIds { tmdbId }
                            }
                            offers(country: %2$s, platform: WEB) {
                              monetizationType
                              standardWebURL
                              package { clearName icon(profile: S100, format: PNG) }
                            }
                          }
                        }
                      }
                    }
                    """.formatted(safeTitle, country);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("User-Agent", "Mozilla/5.0 (compatible; OTTFinder/1.0)");

            Map<String, Object> body = Map.of("query", query);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

            Map<String, Object> response = restTemplate.postForObject(
                    JUSTWATCH_GRAPHQL_URL, request, Map.class);

            if (response == null || response.containsKey("errors")) {
                log.warn("JustWatch GraphQL error for tmdbId={}", tmdbId);
                return null;
            }

            Map<String, Object> data = (Map<String, Object>) response.get("data");
            Map<String, Object> popularTitles = (Map<String, Object>) data.get("popularTitles");
            List<Map<String, Object>> edges = (List<Map<String, Object>>) popularTitles.get("edges");

            String tmdbIdStr = String.valueOf(tmdbId);
            String objectType = "tv".equals(type) ? "SHOW" : "MOVIE";  // TMDB ids repeat across the two
            Map<String, Object> matchedNode = edges.stream()
                    .map(e -> (Map<String, Object>) e.get("node"))
                    .filter(node -> {
                        Map<String, Object> content = (Map<String, Object>) node.get("content");
                        Map<String, Object> externalIds = (Map<String, Object>) content.get("externalIds");
                        return objectType.equals(node.get("objectType"))
                                && externalIds != null && tmdbIdStr.equals(externalIds.get("tmdbId"));
                    })
                    .findFirst()
                    .orElse(null);

            if (matchedNode == null) {
                log.debug("No JustWatch match for tmdbId={} title={}", tmdbId, title);
                return Collections.emptyList();
            }

            return extractOffers(matchedNode);

        } catch (RestClientException ex) {
            log.warn("JustWatch API unavailable for tmdbId={}: {}", tmdbId, ex.getMessage());
            return null;
        } catch (Exception ex) {
            log.warn("JustWatch parsing failed for tmdbId={}: {}", tmdbId, ex.getMessage());
            return null;
        }
    }

    /** Subscription and free offers, one per service, preferring the service's own plain listing. */
    @SuppressWarnings("unchecked")
    private List<OttAvailability> extractOffers(Map<String, Object> node) {
        List<Map<String, Object>> offers =
                (List<Map<String, Object>>) node.getOrDefault("offers", Collections.emptyList());

        Map<String, OttAvailability> byService = new LinkedHashMap<>();
        offers.stream()
                .filter(o -> INCLUDED_OFFERS.contains(String.valueOf(o.get("monetizationType"))))
                .sorted(Comparator
                        .comparing((Map<String, Object> o) -> isVariant(packageName(o)))
                        .thenComparing(o -> !"FLATRATE".equals(o.get("monetizationType"))))
                .forEach(o -> {
                    String name = packageName(o);
                    String base = VARIANT_SUFFIX.matcher(name).replaceAll("");
                    String key = base.toLowerCase().replace("+", "plus").replaceAll("[^a-z0-9]", "");
                    key = KEY_ALIASES.getOrDefault(key, key);
                    String display = DISPLAY_NAMES.getOrDefault(key, name);
                    Object icon = ((Map<String, Object>) o.get("package")).get("icon");
                    byService.putIfAbsent(key, new OttAvailability(
                            key,
                            display,
                            icon != null ? JUSTWATCH_IMAGE_URL + icon : null,
                            (String) o.get("standardWebURL"),
                            null));
                });
        return List.copyOf(byService.values());
    }

    @SuppressWarnings("unchecked")
    private static String packageName(Map<String, Object> offer) {
        return String.valueOf(((Map<String, Object>) offer.get("package")).get("clearName"));
    }

    private static boolean isVariant(String name) {
        return VARIANT_SUFFIX.matcher(name).find();
    }

    private void cache(String key, Object value) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), AVAILABILITY_TTL);
        } catch (Exception ex) {
            log.warn("Redis cache write failed for key={}: {}", key, ex.getMessage());
        }
    }

    private List<OttAvailability> deserializeList(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            log.warn("Redis cache deserialization failed: {}", ex.getMessage());
            return Collections.emptyList();
        }
    }
}
