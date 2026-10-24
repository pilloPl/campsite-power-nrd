package io.pillopl.party;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The parties of the network, kept in memory (hypothesis: no persistence yet).
 */
public class Parties {

    private final Map<PartyId, Party> parties = new ConcurrentHashMap<>();

    public Party registerCompany(String name, Role... roles) {
        return register(PartyType.COMPANY, name, Set.of(roles), Set.of());
    }

    public Party registerOrganizationUnit(String name, Role... roles) {
        return register(PartyType.ORGANIZATION_UNIT, name, Set.of(roles), Set.of());
    }

    public Party registerPerson(String name, Set<Role> roles, Set<RegisteredIdentifier> identifiers) {
        return register(PartyType.PERSON, name, roles, identifiers);
    }

    private Party register(PartyType type, String name, Set<Role> roles, Set<RegisteredIdentifier> identifiers) {
        Party party = new Party(PartyId.random(), type, name, roles, identifiers);
        parties.put(party.id(), party);
        return party;
    }

    public Optional<Party> findBy(PartyId id) {
        return Optional.ofNullable(parties.get(id));
    }

    /**
     * The party known by the identifier; identifiers are unique, the first one found is returned.
     */
    public Optional<Party> findOneBy(RegisteredIdentifier identifier) {
        return parties.values().stream().filter(party -> party.isKnownBy(identifier)).findFirst();
    }

    public List<Party> playing(Role role) {
        return parties.values().stream().filter(party -> party.plays(role)).toList();
    }

    /**
     * Every party known now, in no order (for views and counts).
     */
    public List<Party> all() {
        return List.copyOf(parties.values());
    }

    /**
     * An independent copy: the same parties with the same ids; changes to one do not reach the other.
     */
    Parties copy() {
        Parties copy = new Parties();
        copy.parties.putAll(parties);
        return copy;
    }

}
