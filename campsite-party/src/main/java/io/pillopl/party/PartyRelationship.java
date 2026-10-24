package io.pillopl.party;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A named, directed relationship from one party to another, holding for a period.
 */
public record PartyRelationship(UUID id, PartyId from, PartyId to, RelationshipName name, Validity validity) {

    public PartyRelationship {
        Objects.requireNonNull(id, "Relationship id cannot be null");
        Objects.requireNonNull(from, "from cannot be null");
        Objects.requireNonNull(to, "to cannot be null");
        Objects.requireNonNull(name, "Relationship name cannot be null");
        Objects.requireNonNull(validity, "Validity cannot be null");
    }

    public boolean holdsAt(Instant instant) {
        return validity.isValidAt(instant);
    }

    PartyRelationship endedAt(Instant instant) {
        return new PartyRelationship(id, from, to, name, validity.endedAt(instant));
    }
}
