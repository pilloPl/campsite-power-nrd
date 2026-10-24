package io.pillopl.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class OpenRouterClientTest {

    @Test
    void waitsAsLongAsTheRateLimitSays() {
        HttpHeaders headers = new HttpHeaders();
        headers.add("Retry-After", "12");

        assertThat(OpenRouterClient.retryAfter(tooMany(headers, "{}"), "{}")).isEqualTo(12_000);
    }

    @Test
    void readsTheResetTimeFromTheBodyWithoutAHeader() {
        String body = "{\"error\":{\"metadata\":{\"headers\":{\"X-RateLimit-Reset\":\"" + (System.currentTimeMillis() + 20_000) + "\"}}}}";

        assertThat(OpenRouterClient.retryAfter(tooMany(new HttpHeaders(), body), body)).isBetween(19_000L, 21_500L);
    }

    private static HttpClientErrorException tooMany(HttpHeaders headers, String body) {
        return HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", headers,
                body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }
}
