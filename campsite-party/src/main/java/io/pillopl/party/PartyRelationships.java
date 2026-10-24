package io.pillopl.party;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The relationships between parties, kept in memory. Questions see only the relationships holding now.
 */
public class PartyRelationships {

    private final List<PartyRelationship> relationships = new ArrayList<>();
    private final Clock clock;

    public PartyRelationships(Clock clock) {
        this.clock = clock;
    }

    public synchronized PartyRelationship assign(PartyId from, PartyId to, RelationshipName name) {
        PartyRelationship relationship = new PartyRelationship(UUID.randomUUID(), from, to, name,
                Validity.from(clock.instant()));
        relationships.add(relationship);
        return relationship;
    }

    /**
     * Ends now every relationship of the name to the party; the history stays.
     */
    public synchronized void endAllTo(PartyId to, RelationshipName name) {
        relationships.replaceAll(relationship -> relationship.to().equals(to) && relationship.name() == name
                && relationship.holdsAt(clock.instant()) ? relationship.endedAt(clock.instant()) : relationship);
    }

    public synchronized List<PartyRelationship> from(PartyId from, RelationshipName name) {
        return holdingNow().stream()
                .filter(relationship -> relationship.from().equals(from) && relationship.name() == name)
                .toList();
    }

    public synchronized List<PartyRelationship> to(PartyId to, RelationshipName name) {
        return holdingNow().stream()
                .filter(relationship -> relationship.to().equals(to) && relationship.name() == name)
                .toList();
    }

    /**
     * Every relationship of the party, either side, with the ended ones (history), the oldest first.
     */
    public synchronized List<PartyRelationship> ofParty(PartyId party) {
        return relationships.stream()
                .filter(relationship -> relationship.from().equals(party) || relationship.to().equals(party))
                .toList();
    }

    /**
     * How many relationships hold now.
     */
    public synchronized int countHoldingNow() {
        return holdingNow().size();
    }

    /**
     * An independent copy with the same relationships and clock; changes to one do not reach the other.
     */
    synchronized PartyRelationships copy() {
        PartyRelationships copy = new PartyRelationships(clock);
        copy.relationships.addAll(relationships);
        return copy;
    }

    private List<PartyRelationship> holdingNow() {
        return relationships.stream().filter(relationship -> relationship.holdsAt(clock.instant())).toList();
    }
}
