package com.ottfinder.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ottfinder.repository.MovieAvailabilityRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OTTAvailabilityServiceTest {

    private static Map<String, Object> offer(String type, String name) {
        return Map.of("monetizationType", type, "standardWebURL", "https://example.test/" + name,
                "package", Map.of("clearName", name, "icon", "/icon.png"));
    }

    private static Map<String, Object> node(String objectType, List<Map<String, Object>> offers) {
        return Map.of("node", Map.of("objectType", objectType,
                "content", Map.of("externalIds", Map.of("tmdbId", "7")), "offers", offers));
    }

    @Test
    @SuppressWarnings("unchecked")
    void matchesTheRightTypeAndListsEachServiceOnce() {
        RestTemplate rest = mock(RestTemplate.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenReturn(mock(ValueOperations.class));
        var movie = node("MOVIE", List.of(offer("FLATRATE", "Stan")));
        var show = node("SHOW", List.of(
                offer("FLATRATE", "Netflix Standard with Ads"), offer("FLATRATE", "Netflix"),
                offer("RENT", "Apple TV Store"), offer("FLATRATE", "Amazon Prime Video"),
                offer("FREE", "ABC iview"), offer("FLATRATE", "Paramount Plus Apple TV channel"),
                offer("FLATRATE", "Paramount Plus Basic with Ads"), offer("FLATRATE", "Paramount Plus Premium")));
        when(rest.postForObject(anyString(), any(), eq(Map.class)))
                .thenReturn(Map.of("data", Map.of("popularTitles", Map.of("edges", List.of(movie, show)))));
        var service = new OTTAvailabilityService(rest, redis, mock(MovieAvailabilityRepository.class), new ObjectMapper());

        var found = service.findAvailability(7, "tv", "Title");

        assertThat(found).extracting(o -> o.platformName())
                .containsExactlyInAnyOrder("netflix", "primevideo", "abciview", "paramountplus");
        assertThat(found).filteredOn(o -> o.platformName().equals("netflix"))
                .extracting(o -> o.deepLink()).containsExactly("https://example.test/Netflix");
    }
}
