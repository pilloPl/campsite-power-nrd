package io.pillopl.webservice.console.characterization.defaulttariffspec;

/**
 * Answer of the system to a request: accepted, or refused with a reason.
 */
public record Decision(Refusal refusal) {

    public enum Refusal {
        NOT_ALLOWED, NOT_FOUND, NOT_A_CAMPSITE, WRONG_REQUEST, CONFLICT, OTHER
    }

    public static Decision accepted() {
        return new Decision(null);
    }

    public static Decision refused(Refusal reason) {
        return new Decision(reason);
    }

    public boolean isAccepted() {
        return refusal == null;
    }
}
