package io.pillopl.party;

import java.time.Clock;

/**
 * Composition root of the model, in memory. The network itself is a party from the start (it issues network
 * cards). Policies of today's behaviour are wired here.
 */
public class PartyConfiguration {

    public static final String NETWORK_NAME = "THE NETWORK";

    private final Parties parties;
    private final PartyRelationships relationships;
    private final Pedestals pedestals;
    private final CardsWithoutHolder cardsWithoutHolder;
    private final PartyId network;
    private final AcceptancePermissions acceptancePermissions;

    private PartyConfiguration(Clock clock) {
        this.parties = new Parties();
        this.relationships = new PartyRelationships(clock);
        this.pedestals = new Pedestals();
        this.cardsWithoutHolder = new CardsWithoutHolder();
        this.network = parties.registerCompany(NETWORK_NAME, Role.NETWORK_OPERATOR, Role.ISSUER).id();
        this.acceptancePermissions = permissions();
    }

    private PartyConfiguration(PartyConfiguration original) {
        this.parties = original.parties.copy();
        this.relationships = original.relationships.copy();
        this.pedestals = original.pedestals.copy();
        this.cardsWithoutHolder = original.cardsWithoutHolder.copy();
        this.network = original.network;
        this.acceptancePermissions = permissions();
    }

    private AcceptancePermissions permissions() {
        return new AcceptancePermissions(parties, relationships, pedestals, cardsWithoutHolder,
                network, AgreementsOfIssuer.ownReplaceInherited(relationships),
                StaffAssignmentReach.campsiteAndItsRegion(relationships));
    }

    /**
     * An independent copy of everything the model knows now, with the same policies: to try changes and see
     * what they do to the answers before making them for real (what-if). Changes to the copy never reach this
     * model.
     */
    public PartyConfiguration copy() {
        return new PartyConfiguration(this);
    }

    public static PartyConfiguration inMemory() {
        return inMemory(Clock.systemUTC());
    }

    public static PartyConfiguration inMemory(Clock clock) {
        return new PartyConfiguration(clock);
    }

    public Parties parties() {
        return parties;
    }

    public PartyRelationships relationships() {
        return relationships;
    }

    public Pedestals pedestals() {
        return pedestals;
    }

    public CardsWithoutHolder cardsWithoutHolder() {
        return cardsWithoutHolder;
    }

    public PartyId network() {
        return network;
    }

    public AcceptancePermissions acceptancePermissions() {
        return acceptancePermissions;
    }
}
