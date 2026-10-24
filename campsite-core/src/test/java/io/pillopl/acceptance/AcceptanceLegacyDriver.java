package io.pillopl.acceptance;

import io.pillopl.acceptance.world.AcceptanceWorld;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;
import jakarta.persistence.EntityManager;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * The DSL over the old model: commands go to the legacy world, questions to {@link LegacyCardAcceptance}.
 * Before every question the persistence context is flushed and cleared, so the old model reads what is stored,
 * as it does in production.
 */
class AcceptanceLegacyDriver implements AcceptanceDsl {

    private final AcceptanceWorld world;
    private final CardAcceptance acceptance;
    private final EntityManager entityManager;

    AcceptanceLegacyDriver(AcceptanceWorld world, CardAcceptance acceptance, EntityManager entityManager) {
        this.world = world;
        this.acceptance = acceptance;
        this.entityManager = entityManager;
    }

    @Override
    public boolean isCardAcceptedAt(String uid, String pedestal) {
        storeTheWorld();
        return acceptance.isCardAcceptedAt(CardRfid.of(uid), PedestalCode.of(pedestal));
    }

    @Override
    public Set<String> issuersAcceptedAt(String pedestal) {
        storeTheWorld();
        return acceptance.issuersAcceptedAt(PedestalCode.of(pedestal)).stream()
                .map(IssuerName::value)
                .collect(Collectors.toSet());
    }

    @Override
    public Set<HouseCardId> staffCardsAt(String pedestal) {
        storeTheWorld();
        return acceptance.staffCardsAt(PedestalCode.of(pedestal));
    }

    @Override
    public boolean isNetworkCard(String uid) {
        storeTheWorld();
        return acceptance.isNetworkCard(CardRfid.of(uid));
    }

    private void storeTheWorld() {
        entityManager.flush();
        entityManager.clear();
    }

    @Override
    public void region(String name) {
        world.region(name);
    }

    @Override
    public void campsite(String name) {
        world.campsite(name);
    }

    @Override
    public void campsiteIn(String name, String region) {
        world.campsiteIn(name, region);
    }

    @Override
    public void pedestal(String code, String campsite) {
        world.pedestal(code, campsite);
    }

    @Override
    public void issuer(String name) {
        world.issuer(name);
    }

    @Override
    public void issuerWithin(String name, String organization) {
        world.issuerWithin(name, organization);
    }

    @Override
    public void issuerWithinTheNetwork(String name) {
        world.issuerWithinTheNetwork(name);
    }

    @Override
    public void agreementWithCampsite(String issuer, String campsite) {
        world.agreementWithCampsite(issuer, campsite);
    }

    @Override
    public void agreementWithRegion(String issuer, String region) {
        world.agreementWithRegion(issuer, region);
    }

    @Override
    public void guestCard(String uid, String issuer) {
        world.guestCard(uid, issuer);
    }

    @Override
    public void networkCard(String uid) {
        world.networkCard(uid);
    }

    @Override
    public void cardWithoutHolder(String uid) {
        world.cardWithoutHolder(uid);
    }

    @Override
    public HouseCardId staffCardAtCampsite(String uid, String campsite) {
        return world.staffCardAtCampsite(uid, campsite);
    }

    @Override
    public HouseCardId staffCardInRegion(String uid, String region) {
        return world.staffCardInRegion(uid, region);
    }

    @Override
    public void staffCardSwitchedOff(HouseCardId staffCard) {
        world.staffCardSwitchedOff(staffCard);
    }
}
