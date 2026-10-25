package io.pillopl.assistant;

import java.util.List;
import java.util.Map;

/**
 * Where the model of the assistant runs. Answers in the shape of OpenAI chat completions
 * ({@code choices[0].message} with {@code content} and {@code tool_calls}, {@code usage} with tokens and {@code cost}),
 * so the loop, the limiter and the proposals do not depend on the engine.
 */
public interface ChatEngine {

    /**
     * @param apiKey the OpenRouter key; engines that do not need one ignore it
     */
    Map<String, Object> chat(String apiKey, Map<String, Object> body);

    List<OpenRouterClient.ModelInfo> models();

    /**
     * {@code openrouter} | {@code claude-code}
     */
    String name();

    boolean needsKey();

    /**
     * What the engine says about the key, for the startup log (never the key itself); {@code null}: nothing to check.
     */
    default String checkKey(String apiKey) {
        return null;
    }
}
