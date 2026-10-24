package io.pillopl.party;

import java.util.Objects;
import java.util.UUID;

/**
 * One identity for every kind of party: a person, a company, an organization unit.
 */
public record PartyId(UUID value) {

    public PartyId {
        Objects.requireNonNull(value, "PartyId value cannot be null");
    }

    public static PartyId random() {
        return new PartyId(UUID.randomUUID());
    }
}
