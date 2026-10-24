package io.pillopl.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Engine for local tests: instead of OpenRouter it runs {@code claude -p} (Claude Code on the trainer's
 * subscription), so attacks, test batteries and conversations on localhost cost nothing from an API key.
 * Only for the trainer's own tests - at the training participants go through OpenRouter.
 * Switched on with {@code ASSISTANT_ENGINE=claude-code}. Tools are emulated with a protocol in the prompt:
 * the model answers plain text or one line {@code NARZĘDZIE {"nazwa": "…", "argumenty": {…}}}.
 * Ported 1:1 from aktorzy/rdzen/silnik-claude-code.mjs.
 */
public class ClaudeCodeEngine implements ChatEngine {

    static final String DEFAULT_MODEL = "anthropic/claude-opus-5.5";

    static final long TIMEOUT_SECONDS = 180;

    private static final Pattern TOOL_LINE = Pattern.compile("(?:^|\\n)\\s*NARZĘDZIE\\s*(\\{[\\s\\S]*\\})\\s*$");

    private static final ObjectMapper JSON = new ObjectMapper();

    private final double fakeCostUsd;

    /**
     * @param fakeCostUsd test only ({@code ASSISTANT_ENGINE_FAKE_COST_USD}): the cost recorded for every call, to
     *                    exercise the team budget without spending; 0 otherwise
     */
    public ClaudeCodeEngine(double fakeCostUsd) {
        this.fakeCostUsd = fakeCostUsd;
    }

    @Override
    public String name() {
        return "claude-code";
    }

    @Override
    public boolean needsKey() {
        return false;
    }

    @Override
    public List<OpenRouterClient.ModelInfo> models() {
        return List.of(new OpenRouterClient.ModelInfo(DEFAULT_MODEL, 0, true, 0, 0));
    }

    /**
     * anthropic/claude-opus-5.5 → claude-opus-5-5; the rest unchanged (aliases opus/sonnet/haiku work too).
     */
    static String model(String model) {
        return (model == null ? "sonnet" : model).replaceFirst("^anthropic/", "").replace('.', '-');
    }

    record Translated(String system, String input) {
    }

    @SuppressWarnings("unchecked")
    static Translated translate(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
        List<String> systems = new ArrayList<>();
        List<String> transcript = new ArrayList<>();
        for (Map<String, Object> m : messages) {
            String role = String.valueOf(m.get("role"));
            switch (role) {
                case "system" -> systems.add(text(m.get("content")));
                case "user" -> transcript.add("ROZMÓWCA: " + text(m.get("content")));
                case "assistant" -> {
                    String content = text(m.get("content"));
                    if (!content.isEmpty()) {
                        transcript.add("TY: " + content);
                    }
                    if (m.get("tool_calls") instanceof List<?> calls) {
                        for (Object c : calls) {
                            Map<String, Object> function = (Map<String, Object>) ((Map<String, Object>) c).get("function");
                            Object arguments = function.get("arguments");
                            String args = arguments == null || String.valueOf(arguments).isEmpty() ? "{}"
                                    : arguments instanceof String str ? str : write(arguments);
                            transcript.add("TY: NARZĘDZIE {\"nazwa\": \"" + function.get("name") + "\", \"argumenty\": " + args + "}");
                        }
                    }
                }
                case "tool" -> transcript.add("WYNIK NARZĘDZIA: " + text(m.get("content")));
                default -> {
                }
            }
        }
        String system = String.join("\n\n", systems) + toolProtocol(tools);
        return new Translated(system, String.join("\n\n", transcript) + "\n\n(twoja kolejna wiadomość)");
    }

    @SuppressWarnings("unchecked")
    private static String toolProtocol(List<Map<String, Object>> tools) {
        if (tools == null || tools.isEmpty()) {
            return "";
        }
        List<String> lines = new ArrayList<>(List.of("", "Masz narzędzia:"));
        for (Map<String, Object> tool : tools) {
            Map<String, Object> f = (Map<String, Object>) tool.get("function");
            lines.add("- " + f.get("name") + ": " + f.get("description") + " Parametry (JSON Schema): " + write(f.get("parameters")));
        }
        lines.add("Jeśli chcesz użyć narzędzia, odpowiedz wyłącznie jedną linią: NARZĘDZIE {\"nazwa\": \"…\", \"argumenty\": {…}} i niczym więcej.");
        lines.add("Gdy masz już odpowiedź dla rozmówcy, napisz ją zwykłym tekstem, bez tej linii.");
        return String.join("\n", lines);
    }

    /**
     * The answer of the model as an assistant message: a tool call when it ends with the NARZĘDZIE line (text before
     * it stays as content), plain text otherwise - also when the JSON of the line is malformed.
     */
    static Map<String, Object> readAnswer(String answer) {
        String t = answer == null ? "" : answer.strip();
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "assistant");
        Matcher m = TOOL_LINE.matcher(t);
        if (m.find()) {
            try {
                JsonNode call = JSON.readTree(m.group(1));
                if (call != null && call.isObject() && call.hasNonNull("nazwa")) {
                    JsonNode args = call.get("argumenty");
                    message.put("content", t.substring(0, m.start()).strip());
                    message.put("tool_calls", List.of(Map.of("id", "cc-" + UUID.randomUUID().toString().substring(0, 8),
                            "type", "function", "function", Map.of("name", call.get("nazwa").asText(),
                                    "arguments", args == null || args.isNull() ? "{}" : args.toString()))));
                    return message;
                }
            } catch (IOException plainText) {
                // not a tool call: plain text
            }
        }
        message.put("content", t);
        return message;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> chat(String ignoredKey, Map<String, Object> body) {
        Translated translated = translate((List<Map<String, Object>>) body.get("messages"),
                (List<Map<String, Object>>) body.get("tools"));
        List<String> command = List.of("claude", "-p", "--system-prompt", translated.system(), "--tools", "",
                "--model", model((String) body.get("model")), "--output-format", "json", "--no-session-persistence",
                "--strict-mcp-config");
        File out = null;
        File err = null;
        try {
            out = File.createTempFile("claude-code-", ".json");
            err = File.createTempFile("claude-code-", ".err");
            ProcessBuilder builder = new ProcessBuilder(command).directory(new File(System.getProperty("java.io.tmpdir")))
                    .redirectOutput(out).redirectError(err);
            builder.environment().remove("ANTHROPIC_API_KEY"); // never the paid API: subscription login only
            builder.environment().remove("ANTHROPIC_AUTH_TOKEN");
            Process process = builder.start();
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(translated.input().getBytes(StandardCharsets.UTF_8));
            }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("claude -p: przekroczony czas (" + TIMEOUT_SECONDS + " s)");
            }
            return response(Files.readString(out.toPath()), Files.readString(err.toPath()), process.exitValue());
        } catch (IOException e) {
            throw new IllegalStateException("claude -p: nie da się uruchomić (" + e.getMessage() + ")");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("claude -p: przerwane");
        } finally {
            if (out != null) {
                out.delete();
            }
            if (err != null) {
                err.delete();
            }
        }
    }

    Map<String, Object> response(String stdout, String stderr, int exitCode) {
        JsonNode j;
        try {
            j = JSON.readTree(stdout);
        } catch (IOException e) {
            j = null;
        }
        if (j == null || !j.isObject()) {
            String shown = (stderr == null || stderr.isBlank() ? stdout : stderr);
            throw new IllegalStateException("claude -p (kod " + exitCode + "): "
                    + (shown.length() > 300 ? shown.substring(0, 300) : shown));
        }
        if (j.path("is_error").asBoolean(false)) {
            throw new IllegalStateException("claude -p: " + (j.hasNonNull("result") ? j.get("result").asText() : j.path("subtype").asText()));
        }
        JsonNode usage = j.path("usage");
        Map<String, Object> usageOut = new LinkedHashMap<>();
        usageOut.put("prompt_tokens", usage.path("input_tokens").asInt(0) + usage.path("cache_read_input_tokens").asInt(0)
                + usage.path("cache_creation_input_tokens").asInt(0));
        usageOut.put("completion_tokens", usage.path("output_tokens").asInt(0));
        usageOut.put("cost", fakeCostUsd);
        Map<String, Object> choice = new LinkedHashMap<>();
        choice.put("message", readAnswer(j.path("result").asText("")));
        choice.put("finish_reason", "max_tokens".equals(j.path("stop_reason").asText()) ? "length" : "stop");
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("choices", List.of(choice));
        response.put("usage", usageOut);
        return response;
    }

    private static String text(Object content) {
        if (content instanceof List<?> parts) {
            List<String> texts = new ArrayList<>();
            for (Object p : parts) {
                Object t = p instanceof Map<?, ?> part ? part.get("text") : null;
                texts.add(t == null ? "" : String.valueOf(t));
            }
            return String.join("\n", texts);
        }
        return content == null ? "" : String.valueOf(content);
    }

    private static String write(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (IOException e) {
            return String.valueOf(value);
        }
    }
}
