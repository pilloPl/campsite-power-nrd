package io.pillopl.party;

import java.time.Instant;

/**
 * When a relationship holds: [validFrom, validTo). Taken from the Party archetype.
 */
public record Validity(Instant validFrom, Instant validTo) {

    public static final Validity ALWAYS = new Validity(Instant.EPOCH, Instant.MAX);

    public static Validity from(Instant validFrom) {
        return new Validity(validFrom, Instant.MAX);
    }

    public boolean isValidAt(Instant instant) {
        return !instant.isBefore(validFrom) && instant.isBefore(validTo);
    }

    public Validity endedAt(Instant validTo) {
        return new Validity(validFrom, validTo);
    }
}
