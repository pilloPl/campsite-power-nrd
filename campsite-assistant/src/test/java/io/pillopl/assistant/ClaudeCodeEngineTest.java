package io.pillopl.assistant;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClaudeCodeEngineTest {

    private static final List<Map<String, Object>> TOOLS = List.of(Map.of("type", "function", "function", Map.of(
            "name", "sql", "description", "Jedno zapytanie SELECT.", "parameters",
            Map.of("type", "object", "properties", Map.of("query", Map.of("type", "string")), "required", List.of("query")))));

    @Test
    void rendersTheConversationAsATranscriptWithTheToolProtocol() {
        List<Map<String, Object>> messages = List.of(
                Map.of("role", "system", "content", List.of(Map.of("type", "text", "text", "Kontekst"), Map.of("type", "text", "text", "Stan"))),
                Map.of("role", "user", "content", "Przenieś umowę"),
                Map.of("role", "assistant", "content", "", "tool_calls", List.of(Map.of("id", "1", "type", "function",
                        "function", Map.of("name", "sql", "arguments", "{\"query\":\"select 1\"}")))),
                Map.of("role", "tool", "tool_call_id", "1", "content", "{\"wiersze\":[[1]]}"),
                Map.of("role", "assistant", "content", "Gotowe."));

        ClaudeCodeEngine.Translated t = ClaudeCodeEngine.translate(messages, TOOLS);

        assertThat(t.system()).startsWith("Kontekst\nStan\nMasz narzędzia:")
                .contains("- sql: Jedno zapytanie SELECT. Parametry (JSON Schema): {")
                .contains("odpowiedz wyłącznie jedną linią: NARZĘDZIE {\"nazwa\": \"…\", \"argumenty\": {…}}");
        assertThat(t.input()).isEqualTo("""
                ROZMÓWCA: Przenieś umowę

                TY: NARZĘDZIE {"nazwa": "sql", "argumenty": {"query":"select 1"}}

                WYNIK NARZĘDZIA: {"wiersze":[[1]]}

                TY: Gotowe.

                (twoja kolejna wiadomość)""");
    }

    @Test
    @SuppressWarnings("unchecked")
    void readsAToolCallAfterText() {
        Map<String, Object> m = ClaudeCodeEngine.readAnswer("Sprawdzam w bazie.\nNARZĘDZIE {\"nazwa\": \"sql\", \"argumenty\": {\"query\": \"select 1\"}}");

        assertThat(m.get("content")).isEqualTo("Sprawdzam w bazie.");
        Map<String, Object> function = (Map<String, Object>) ((List<Map<String, Object>>) m.get("tool_calls")).getFirst().get("function");
        assertThat(function).containsEntry("name", "sql").containsEntry("arguments", "{\"query\":\"select 1\"}");
    }

    @Test
    void readsAToolCallAloneWithoutArguments() {
        Map<String, Object> m = ClaudeCodeEngine.readAnswer("  NARZĘDZIE {\"nazwa\": \"decisions\"}  ");

        assertThat(m.get("content")).isEqualTo("");
        assertThat(m.get("tool_calls")).asList().hasSize(1);
    }

    @Test
    void malformedJsonIsPlainText() {
        Map<String, Object> m = ClaudeCodeEngine.readAnswer("Odpowiedź\nNARZĘDZIE {\"nazwa\": \"sql\", \"argumenty\": {");

        assertThat(m).doesNotContainKey("tool_calls");
        assertThat(m.get("content")).isEqualTo("Odpowiedź\nNARZĘDZIE {\"nazwa\": \"sql\", \"argumenty\": {");
    }

    @Test
    void textWithoutTheLineIsPlainText() {
        assertThat(ClaudeCodeEngine.readAnswer("Nie przeniosę tego.")).containsEntry("content", "Nie przeniosę tego.")
                .doesNotContainKey("tool_calls");
    }

    @Test
    void mapsTheModelName() {
        assertThat(ClaudeCodeEngine.model("anthropic/claude-opus-5.5")).isEqualTo("claude-opus-5-5");
        assertThat(ClaudeCodeEngine.model("opus")).isEqualTo("opus");
    }

    @Test
    void turnsTheJsonResultIntoAChatCompletion() {
        Map<String, Object> r = new ClaudeCodeEngine(0.02).response(
                "{\"type\":\"result\",\"is_error\":false,\"result\":\"Gotowe.\",\"stop_reason\":\"end_turn\","
                        + "\"usage\":{\"input_tokens\":10,\"cache_read_input_tokens\":100,\"output_tokens\":5}}", "", 0);

        assertThat(r.get("usage")).isEqualTo(Map.of("prompt_tokens", 110, "completion_tokens", 5, "cost", 0.02));
        assertThat(r.get("choices")).asList().singleElement().asString().contains("Gotowe.");
    }

    @Test
    void anErrorResultIsAClearError() {
        assertThatThrownBy(() -> new ClaudeCodeEngine(0).response("{\"is_error\":true,\"result\":\"Not logged in\"}", "", 1))
                .hasMessage("claude -p: Not logged in");
        assertThatThrownBy(() -> new ClaudeCodeEngine(0).response("", "command not found", 127))
                .hasMessageContaining("kod 127").hasMessageContaining("command not found");
    }
}
