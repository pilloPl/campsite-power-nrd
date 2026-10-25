package io.pillopl.assistant;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Disabled("klucz usunięty z repo")
class MigrationAssistantKeyTest {

    private static final String KEY = "test-key-removed";

    @Test
    void takesTheKeyOutOfAValueCopiedWithTheTerminalPrompt() {
        assertThat(MigrationAssistant.cleanKey("❯ " + KEY + "\n")).isEqualTo(KEY);
        assertThat(MigrationAssistant.cleanKey("OPENROUTER_API_KEY=\"" + KEY + "\"")).isEqualTo(KEY);
        assertThat(MigrationAssistant.cleanKey("  " + KEY + " ")).isEqualTo(KEY);
    }

    @Test
    void noKeyWhenTheValueIsBlank() {
        assertThat(MigrationAssistant.cleanKey(null)).isNull();
        assertThat(MigrationAssistant.cleanKey(" \n")).isNull();
    }

    @Test
    void fingerprintShowsOnlyTheEndsAndFlagsOddCharacters() {
        assertThat(OpenRouterClient.fingerprint(KEY)).isEqualTo("test-key-removed...def (73 znaków)");
        assertThat(OpenRouterClient.fingerprint("❯ " + KEY)).contains("nietypowe znaki").doesNotContain("456789");
    }
}
