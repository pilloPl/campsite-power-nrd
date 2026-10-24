package io.pillopl.acceptance;

import io.pillopl.acceptance.world.AcceptanceWorld;
import io.pillopl.acceptance.world.PartyAcceptanceWorld;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;
import jakarta.persistence.EntityManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The DSL over {@link CardAcceptanceRouter}: every command builds the same situation in both models (the old one
 * at once, the Party one told again from the start before the next question, numbering its staff cards from the
 * first staff card of the old model), questions go to the router, which answers as the lever says.
 * {@link #everyAnswer()} asks every question of the port about every card and pedestal the situation knows.
 */
class AcceptanceRouterDriver implements AcceptanceDsl {

    private final AcceptanceWorld legacyWorld;
    private final CardAcceptance legacy;
    private final AcceptanceLever lever;
    private final AcceptanceReconciliation reconciliation;
    private final EntityManager entityManager;

    private final List<Consumer<AcceptanceWorld>> told = new ArrayList<>();
    private final Set<String> cards = new TreeSet<>();
    private final Set<String> pedestals = new TreeSet<>();
    private Long firstStaffCard;
    private CardAcceptance router;

    AcceptanceRouterDriver(AcceptanceWorld legacyWorld, CardAcceptance legacy, AcceptanceLever lever,
                           AcceptanceReconciliation reconciliation, EntityManager entityManager) {
        this.legacyWorld = legacyWorld;
        this.legacy = legacy;
        this.lever = lever;
        this.reconciliation = reconciliation;
        this.entityManager = entityManager;
    }

    /**
     * @return every question of the port about the cards and pedestals of the situation, with the answer the
     * callers get (or the failure they get), keyed by the question
     */
    Map<String, Object> everyAnswer() {
        Map<String, Object> answers = new LinkedHashMap<>();
        for (String card : cards) {
            for (String pedestal : pedestals) {
                answers.put("isCardAcceptedAt(" + card + ", " + pedestal + ")",
                        answerOf(() -> router().isCardAcceptedAt(CardRfid.of(card), PedestalCode.of(pedestal))));
            }
            answers.put("isNetworkCard(" + card + ")", answerOf(() -> router().isNetworkCard(CardRfid.of(card))));
        }
        for (String pedestal : pedestals) {
            answers.put("issuersAcceptedAt(" + pedestal + ")",
                    answerOf(() -> router().issuersAcceptedAt(PedestalCode.of(pedestal))));
            answers.put("staffCardsAt(" + pedestal + ")",
                    answerOf(() -> router().staffCardsAt(PedestalCode.of(pedestal))));
        }
        return answers;
    }

    private static Object answerOf(Supplier<Object> question) {
        try {
            return question.get();
        } catch (RuntimeException e) {
            return "failed: " + e.getClass().getSimpleName();
        }
    }

    @Override
    public boolean isCardAcceptedAt(String uid, String pedestal) {
        return router().isCardAcceptedAt(CardRfid.of(uid), PedestalCode.of(pedestal));
    }

    @Override
    public Set<String> issuersAcceptedAt(String pedestal) {
        return router().issuersAcceptedAt(PedestalCode.of(pedestal)).stream()
                .map(IssuerName::value)
                .collect(Collectors.toSet());
    }

    @Override
    public Set<HouseCardId> staffCardsAt(String pedestal) {
        return router().staffCardsAt(PedestalCode.of(pedestal));
    }

    @Override
    public boolean isNetworkCard(String uid) {
        return router().isNetworkCard(CardRfid.of(uid));
    }

    private CardAcceptance router() {
        if (router == null) {
            entityManager.flush();
            entityManager.clear();
            PartyConfiguration party = PartyConfiguration.inMemory();
            long firstNumber = firstStaffCard == null ? 1 : firstStaffCard;
            PartyAcceptanceWorld partyWorld = new PartyAcceptanceWorld(party, firstNumber);
            told.forEach(command -> command.accept(partyWorld));
            router = new CardAcceptanceRouter(legacy, new PartyCardAcceptance(party.acceptancePermissions()), lever,
                    reconciliation);
        }
        return router;
    }

    private void tell(Consumer<AcceptanceWorld> command) {
        command.accept(legacyWorld);
        told.add(command);
        router = null;
    }

    private HouseCardId tellStaffCard(String uid, Function<AcceptanceWorld, HouseCardId> command) {
        HouseCardId inLegacy = command.apply(legacyWorld);
        if (firstStaffCard == null) {
            firstStaffCard = inLegacy.value();
        }
        told.add(world -> {
            HouseCardId inParty = command.apply(world);
            if (!inParty.equals(inLegacy)) {
                throw new WorldsDoNotMatch("staff card " + uid + " is " + inLegacy + " in the old model, "
                        + inParty + " in the Party model");
            }
        });
        cards.add(uid);
        router = null;
        return inLegacy;
    }

    @Override
    public void region(String name) {
        tell(world -> world.region(name));
    }

    @Override
    public void campsite(String name) {
        tell(world -> world.campsite(name));
    }

    @Override
    public void campsiteIn(String name, String region) {
        tell(world -> world.campsiteIn(name, region));
    }

    @Override
    public void pedestal(String code, String campsite) {
        tell(world -> world.pedestal(code, campsite));
        pedestals.add(code);
    }

    @Override
    public void issuer(String name) {
        tell(world -> world.issuer(name));
    }

    @Override
    public void issuerWithin(String name, String organization) {
        tell(world -> world.issuerWithin(name, organization));
    }

    @Override
    public void issuerWithinTheNetwork(String name) {
        tell(world -> world.issuerWithinTheNetwork(name));
    }

    @Override
    public void agreementWithCampsite(String issuer, String campsite) {
        tell(world -> world.agreementWithCampsite(issuer, campsite));
    }

    @Override
    public void agreementWithRegion(String issuer, String region) {
        tell(world -> world.agreementWithRegion(issuer, region));
    }

    @Override
    public void guestCard(String uid, String issuer) {
        tell(world -> world.guestCard(uid, issuer));
        cards.add(uid);
    }

    @Override
    public void networkCard(String uid) {
        tell(world -> world.networkCard(uid));
        cards.add(uid);
    }

    @Override
    public void cardWithoutHolder(String uid) {
        tell(world -> world.cardWithoutHolder(uid));
        cards.add(uid);
    }

    @Override
    public HouseCardId staffCardAtCampsite(String uid, String campsite) {
        return tellStaffCard(uid, world -> world.staffCardAtCampsite(uid, campsite));
    }

    @Override
    public HouseCardId staffCardInRegion(String uid, String region) {
        return tellStaffCard(uid, world -> world.staffCardInRegion(uid, region));
    }

    @Override
    public void staffCardSwitchedOff(HouseCardId staffCard) {
        tell(world -> world.staffCardSwitchedOff(staffCard));
    }

    /**
     * The same commands gave the two models different staff card numbers, so they would not describe the same
     * situation.
     */
    static class WorldsDoNotMatch extends RuntimeException {

        WorldsDoNotMatch(String message) {
            super(message);
        }
    }
}
