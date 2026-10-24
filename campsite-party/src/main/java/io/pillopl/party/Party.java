package io.pillopl.party;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A party with the roles it plays and the identifiers it is known by outside the model.
 */
public record Party(PartyId id, PartyType type, String name, Set<Role> roles, Set<RegisteredIdentifier> identifiers) {

    public Party {
        Objects.requireNonNull(id, "PartyId cannot be null");
        Objects.requireNonNull(type, "Party type cannot be null");
        Objects.requireNonNull(name, "Party name cannot be null");
        roles = Set.copyOf(roles);
        identifiers = Set.copyOf(identifiers);
    }

    public boolean plays(Role role) {
        return roles.contains(role);
    }

    public boolean isKnownBy(RegisteredIdentifier identifier) {
        return identifiers.contains(identifier);
    }

    public Optional<RegisteredIdentifier> identifier(String type) {
        return identifiers.stream().filter(identifier -> identifier.type().equals(type)).findFirst();
    }
}
