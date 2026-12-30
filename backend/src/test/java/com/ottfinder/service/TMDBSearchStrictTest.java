package com.ottfinder.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ottfinder.exception.ExternalApiException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

class TMDBSearchStrictTest {

    @Test
    void encodesTheQueryOnceAndThrowsWhenTmdbFails() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        TMDBService service = new TMDBService(restTemplate, mock(StringRedisTemplate.class), new ObjectMapper());
        ReflectionTestUtils.setField(service, "baseUrl", "https://tmdb.test/3");
        ReflectionTestUtils.setField(service, "apiKey", "k");
        server.expect(requestTo("https://tmdb.test/3/search/multi?api_key=k&query=Law%20%26%20Order&language=en-US&page=1"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> service.searchStrict("Law & Order")).isInstanceOf(ExternalApiException.class);
        server.verify();
    }
}
