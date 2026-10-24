package io.pillopl.acceptance;

import java.util.Locale;
import java.util.Optional;

/**
 * Where the lever of {@link CardAcceptance} stands right now: which model answers the callers and whether the other
 * model is asked too, to compare. Read at every question, so a move takes effect without a restart.
 */
public interface AcceptanceLever {

    Position position();

    /**
     * The model that answers the callers.
     */
    enum Model {
        LEGACY("legacy"),
        PARTY("party");

        private final String value;

        Model(String value) {
            this.value = value;
        }

        public String value() {
            return value;
        }

        /**
         * @return the model named by the text (case and surrounding spaces ignored), empty for anything else
         */
        public static Optional<Model> named(String text) {
            if (text == null) {
                return Optional.empty();
            }
            String wanted = text.trim().toLowerCase(Locale.ROOT);
            for (Model model : values()) {
                if (model.value.equals(wanted)) {
                    return Optional.of(model);
                }
            }
            return Optional.empty();
        }
    }

    /**
     * One position of the lever: who answers, and whether both models are asked and compared.
     */
    record Position(Model answering, boolean comparing) {

        @Override
        public String toString() {
            return answering.value() + (comparing ? " (comparing)" : "");
        }
    }
}
