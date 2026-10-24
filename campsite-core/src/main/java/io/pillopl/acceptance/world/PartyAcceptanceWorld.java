package io.pillopl.acceptance.world;

import io.pillopl.party.Party;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.party.PartyId;
import io.pillopl.party.RegisteredIdentifier;
import io.pillopl.party.RelationshipName;
import io.pillopl.party.Role;
import io.pillopl.value.HouseCardId;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The world in the Party model: regions and campsites are organization units (REGION, ACCEPTOR) with
 * REGION_MEMBERSHIP, issuers companies (ISSUER) and their units organization units with ISSUER_MEMBERSHIP,
 * agreements ACCEPTANCE_AGREEMENT, guest cards people (CARDHOLDER) known by the CARD_UID with CARD_ISSUANCE from the
 * issuer, staff cards people (STAFF_MEMBER) with a house card number and STAFF_ASSIGNMENT from the campsite or region.
 * Pedestals are a projection on their campsite. Used only by tests and the seeder.
 */
public class PartyAcceptanceWorld implements AcceptanceWorld {

    private final PartyConfiguration party;
    private final Map<String, PartyId> places = new HashMap<>();
    private final Map<String, PartyId> issuers = new HashMap<>();
    private final Map<HouseCardId, PartyId> staffMembers = new HashMap<>();
    private final AtomicLong houseCardNumbers;

    public PartyAcceptanceWorld(PartyConfiguration party) {
        this(party, 1);
    }

    /**
     * @param firstHouseCardNumber where the numbers of staff cards start (e.g. to stay apart from numbers already
     *                             used elsewhere)
     */
    public PartyAcceptanceWorld(PartyConfiguration party, long firstHouseCardNumber) {
        this.party = party;
        this.houseCardNumbers = new AtomicLong(firstHouseCardNumber);
    }

    /**
     * A world over a model that already knows parties (e.g. after the seed or an earlier migration step): places,
     * issuers and staff members known now can be named in the commands as if this world had made them.
     *
     * @param firstHouseCardNumber the number the next staff card gets
     */
    public static PartyAcceptanceWorld continuing(PartyConfiguration party, long firstHouseCardNumber) {
        PartyAcceptanceWorld world = new PartyAcceptanceWorld(party, firstHouseCardNumber);
        for (Party known : party.parties().all()) {
            if (known.plays(Role.REGION) || known.plays(Role.ACCEPTOR)) {
                world.places.putIfAbsent(known.name(), known.id());
            }
            if (known.plays(Role.ISSUER)) {
                world.issuers.putIfAbsent(known.name(), known.id());
            }
            known.identifier(RegisteredIdentifier.HOUSE_CARD_NUMBER).ifPresent(number ->
                    world.staffMembers.put(new HouseCardId(Long.parseLong(number.value())), known.id()));
        }
        return world;
    }

    @Override
    public void region(String name) {
        places.put(name, party.parties().registerOrganizationUnit(name, Role.REGION).id());
    }

    @Override
    public void campsite(String name) {
        places.put(name, party.parties().registerOrganizationUnit(name, Role.ACCEPTOR).id());
    }

    @Override
    public void campsiteIn(String name, String region) {
        campsite(name);
        party.relationships().assign(placeId(name), placeId(region), RelationshipName.REGION_MEMBERSHIP);
    }

    @Override
    public void pedestal(String code, String campsite) {
        party.pedestals().standsAt(code, placeId(campsite));
    }

    @Override
    public void issuer(String name) {
        issuers.put(name, party.parties().registerCompany(name, Role.ISSUER).id());
    }

    @Override
    public void issuerWithin(String name, String organization) {
        PartyId organizationId = issuerId(organization);
        issuers.put(name, party.parties().registerOrganizationUnit(name, Role.ISSUER).id());
        party.relationships().assign(issuerId(name), organizationId, RelationshipName.ISSUER_MEMBERSHIP);
    }

    @Override
    public void issuerWithinTheNetwork(String name) {
        issuers.put(name, party.parties().registerOrganizationUnit(name, Role.ISSUER).id());
        party.relationships().assign(issuerId(name), party.network(), RelationshipName.ISSUER_MEMBERSHIP);
    }

    @Override
    public void agreementWithCampsite(String issuer, String campsite) {
        party.relationships().assign(issuerId(issuer), placeId(campsite), RelationshipName.ACCEPTANCE_AGREEMENT);
    }

    @Override
    public void agreementWithRegion(String issuer, String region) {
        party.relationships().assign(issuerId(issuer), placeId(region), RelationshipName.ACCEPTANCE_AGREEMENT);
    }

    @Override
    public void guestCard(String uid, String issuer) {
        cardGivenBy(uid, issuerId(issuer));
    }

    @Override
    public void networkCard(String uid) {
        cardGivenBy(uid, party.network());
    }

    @Override
    public void cardWithoutHolder(String uid) {
        party.cardsWithoutHolder().know(uid);
    }

    @Override
    public HouseCardId staffCardAtCampsite(String uid, String campsite) {
        return staffCard(uid, placeId(campsite));
    }

    @Override
    public HouseCardId staffCardInRegion(String uid, String region) {
        return staffCard(uid, placeId(region));
    }

    @Override
    public void staffCardSwitchedOff(HouseCardId staffCard) {
        PartyId staffMember = staffMembers.get(staffCard);
        if (staffMember == null) {
            throw new UnknownInWorld("staff card", staffCard.toString());
        }
        party.relationships().endAllTo(staffMember, RelationshipName.STAFF_ASSIGNMENT);
    }

    private void cardGivenBy(String uid, PartyId issuer) {
        PartyId holder = party.parties().registerPerson("Guest " + uid, Set.of(Role.CARDHOLDER),
                Set.of(RegisteredIdentifier.cardUid(uid))).id();
        party.relationships().assign(issuer, holder, RelationshipName.CARD_ISSUANCE);
    }

    private HouseCardId staffCard(String uid, PartyId assigning) {
        HouseCardId houseCard = new HouseCardId(houseCardNumbers.getAndIncrement());
        PartyId staffMember = party.parties().registerPerson("Staff " + uid, Set.of(Role.STAFF_MEMBER),
                Set.of(RegisteredIdentifier.cardUid(uid), RegisteredIdentifier.houseCardNumber(houseCard.value())))
                .id();
        party.relationships().assign(assigning, staffMember, RelationshipName.STAFF_ASSIGNMENT);
        staffMembers.put(houseCard, staffMember);
        return houseCard;
    }

    private PartyId placeId(String name) {
        return known(places, name, "place");
    }

    private PartyId issuerId(String name) {
        return known(issuers, name, "issuer");
    }

    private static PartyId known(Map<String, PartyId> ids, String name, String what) {
        PartyId id = ids.get(name);
        if (id == null) {
            throw new UnknownInWorld(what, name);
        }
        return id;
    }

    /**
     * A command refers to a place, an issuer or a staff card the world was not told about.
     */
    public static class UnknownInWorld extends RuntimeException {

        UnknownInWorld(String what, String name) {
            super("Unknown " + what + " in the world: " + name);
        }
    }
}
