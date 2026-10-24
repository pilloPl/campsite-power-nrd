package io.pillopl.assistant;

import io.pillopl.api.exception.ConflictException;

/**
 * The assistant does not run for this call: an unknown team code, the daily budget of the team spent, no key. The
 * message is shown to the person as it is (Polish).
 */
public class AssistantRefused extends ConflictException {

    public AssistantRefused(String message) {
        super(message);
    }
}
