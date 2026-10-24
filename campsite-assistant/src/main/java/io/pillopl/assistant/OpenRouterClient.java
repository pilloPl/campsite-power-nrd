package io.pillopl.assistant;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * OpenRouter: one API (OpenAI chat completions with tool calling) to many models. The key is passed per call and
 * never logged or put into an error message.
 */
public class OpenRouterClient implements ChatEngine {

    private static final String BASE = "https://openrouter.ai/api/v1";

    private final RestClient http;
    private volatile List<ModelInfo> cachedModels;
    private volatile Instant cachedAt;

    public OpenRouterClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(15));
        factory.setReadTimeout(Duration.ofMinutes(5));
        this.http = RestClient.builder().baseUrl(BASE).requestFactory(factory)
                .defaultHeader("X-Title", "campsite-power - asystent migracji")
                .build();
    }

    /**
     * @param created           when the model appeared on OpenRouter (epoch seconds), to pick the newest
     * @param promptPrice       USD per prompt token
     * @param completionPrice   USD per completion token
     */
    public record ModelInfo(String id, long created, boolean tools, double promptPrice, double completionPrice) {
    }

    @Override
    public String name() {
        return "openrouter";
    }

    @Override
    public boolean needsKey() {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<ModelInfo> models() {
        if (cachedModels != null && cachedAt.isAfter(Instant.now().minus(Duration.ofHours(1)))) {
            return cachedModels;
        }
        Map<String, Object> response = http.get().uri("/models").retrieve().body(Map.class);
        List<ModelInfo> result = new ArrayList<>();
        for (Map<String, Object> m : (List<Map<String, Object>>) response.getOrDefault("data", List.of())) {
            List<String> params = (List<String>) m.getOrDefault("supported_parameters", List.of());
            Map<String, Object> pricing = (Map<String, Object>) m.getOrDefault("pricing", Map.of());
            Number created = (Number) m.get("created");
            result.add(new ModelInfo((String) m.get("id"), created == null ? 0 : created.longValue(),
                    params != null && params.contains("tools"), price(pricing.get("prompt")),
                    price(pricing.get("completion"))));
        }
        cachedModels = result;
        cachedAt = Instant.now();
        return result;
    }

    private static double price(Object value) {
        try {
            return value == null ? 0 : Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Too many requests a minute; {@code retryAfterMillis} from the reset time OpenRouter reports, 0 when unknown.
     */
    public static class RateLimited extends RuntimeException {

        private final long retryAfterMillis;

        RateLimited(long retryAfterMillis) {
            super("OpenRouter 429");
            this.retryAfterMillis = retryAfterMillis;
        }

        public long retryAfterMillis() {
            return retryAfterMillis;
        }
    }

    static long retryAfter(RestClientResponseException e, String answer) {
        String header = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        try {
            if (header != null) {
                return Long.parseLong(header.trim()) * 1000;
            }
        } catch (NumberFormatException ignored) {
            // fall through to the body
        }
        var reset = java.util.regex.Pattern.compile("\"X-RateLimit-Reset\":\"(\\d+)\"").matcher(answer);
        if (reset.find()) {
            return Math.max(0, Long.parseLong(reset.group(1)) - System.currentTimeMillis()) + 1000;
        }
        return 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> chat(String apiKey, Map<String, Object> body) {
        try {
            return http.post().uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
        } catch (RestClientResponseException e) {
            String answer = e.getResponseBodyAsString();
            if (e.getStatusCode().value() == 429) {
                throw new RateLimited(retryAfter(e, answer));
            }
            if (e.getStatusCode().value() == 402 || answer.contains("budget") || answer.contains("credits")) {
                throw new AssistantRefused("Klucz OpenRouter wyczerpał swój budżet albo kredyty (odpowiedź " + e.getStatusCode().value()
                        + "). Asystent nie ruszy, dopóki właściciel klucza go nie doładuje; dane i propozycje zostają.");
            }
            throw new IllegalStateException("OpenRouter " + e.getStatusCode().value() + ": "
                    + (answer.length() > 500 ? answer.substring(0, 500) + "…" : answer));
        }
    }
}
