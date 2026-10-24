package io.pillopl.acceptance;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.pillopl.acceptance.AcceptanceLever.Model;
import io.pillopl.acceptance.AcceptanceReconciliation.Summary;
import io.pillopl.acceptance.world.AcceptanceWorld;
import io.pillopl.acceptance.world.LegacyAcceptanceWorld;
import io.pillopl.acceptance.world.PartyAcceptanceWorld;
import io.pillopl.card.HouseCardService;
import io.pillopl.group.GroupManager;
import io.pillopl.group.GroupService;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.GuestDao;
import io.pillopl.persistence.dao.HouseCardDao;
import io.pillopl.persistence.dao.LocationDao;
import io.pillopl.persistence.dao.PedestalDao;
import io.pillopl.persistence.dao.PedestalTypeDao;
import io.pillopl.test.IntegrationTest;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link CardAcceptanceRouter} on two real models that deliberately disagree: in the old model the issuer of the
 * card has an agreement with the campsite (card accepted), in the Party model it has none (card not accepted), so
 * the answer tells who answered. A second card is known to the old model only. The lever is held by the test; a model
 * that breaks is a small fake of the port.
 */
class CardAcceptanceRouterTest extends IntegrationTest {

    static final CardRfid CARD = CardRfid.of("5001");
    static final CardRfid CARD_ONLY_IN_OLD_MODEL = CardRfid.of("5002");
    static final PedestalCode PEDESTAL = PedestalCode.of("ROUTER-BAY-1");

    @Autowired GroupService groupService;
    @Autowired GroupManager groupManager;
    @Autowired GuestDao guestDao;
    @Autowired CampingCardDao campingCardDao;
    @Autowired HouseCardDao houseCardDao;
    @Autowired PedestalDao pedestalDao;
    @Autowired PedestalTypeDao pedestalTypeDao;
    @Autowired LocationDao locationDao;
    @Autowired HouseCardService houseCardService;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;

    @TempDir
    Path reconciliationFiles;

    TransactionStatus test;
    CardAcceptance legacy;
    CardAcceptance party;
    InMemoryAcceptanceLever lever;
    AcceptanceReconciliation reconciliation;

    @BeforeEach
    void twoModelsThatDisagree() {
        test = transactionManager.getTransaction(new DefaultTransactionDefinition());
        AcceptanceWorld oldWorld = new LegacyAcceptanceWorld(groupService, groupManager, guestDao, campingCardDao,
                houseCardDao, pedestalDao, pedestalTypeDao, locationDao);
        cardOfClubAtBay(oldWorld);
        oldWorld.agreementWithCampsite("ROUTER CLUB", "ROUTER BAY");
        oldWorld.guestCard(CARD_ONLY_IN_OLD_MODEL.value(), "ROUTER CLUB");
        entityManager.flush();
        entityManager.clear();
        legacy = new LegacyCardAcceptance(groupService, pedestalDao, campingCardDao, houseCardService);

        PartyConfiguration partyModel = PartyConfiguration.inMemory();
        cardOfClubAtBay(new PartyAcceptanceWorld(partyModel));
        party = new PartyCardAcceptance(partyModel.acceptancePermissions());

        lever = new InMemoryAcceptanceLever();
        Clock clock = Clock.systemUTC();
        reconciliation = new AcceptanceReconciliation(new ReconciliationLog(reconciliationFiles, clock), clock);
    }

    private static void cardOfClubAtBay(AcceptanceWorld world) {
        world.campsite("ROUTER BAY");
        world.pedestal(PEDESTAL.value(), "ROUTER BAY");
        world.issuer("ROUTER CLUB");
        world.guestCard(CARD.value(), "ROUTER CLUB");
    }

    @AfterEach
    void rollBack() {
        transactionManager.rollback(test);
    }

    @Test
    void lever_on_the_old_model_without_comparing_answers_from_the_old_model_and_compares_nothing() {
        // given
        lever.moveTo(Model.LEGACY, false);
        //when
        boolean accepted = router(legacy, party).isCardAcceptedAt(CARD, PEDESTAL);
        //then
        assertThat(accepted).isTrue();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 0));
    }

    @Test
    void lever_on_the_old_model_with_comparing_answers_from_the_old_model_and_writes_the_difference() {
        // given
        lever.moveTo(Model.LEGACY, true);
        //when
        boolean accepted = router(legacy, party).isCardAcceptedAt(CARD, PEDESTAL);
        //then
        assertThat(accepted).isTrue();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 1, 0));
        assertThat(onlyDifference())
                .contains("\"question\":\"isCardAcceptedAt\"")
                .contains("\"answering\":\"legacy\"")
                .contains("\"legacy\":true")
                .contains("\"party\":false");
    }

    @Test
    void lever_on_the_party_model_without_comparing_answers_from_the_party_model_and_compares_nothing() {
        // given
        lever.moveTo(Model.PARTY, false);
        //when
        boolean accepted = router(legacy, party).isCardAcceptedAt(CARD, PEDESTAL);
        //then
        assertThat(accepted).isFalse();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 0));
    }

    @Test
    void lever_on_the_party_model_with_comparing_answers_from_the_party_model_and_writes_the_difference() {
        // given
        lever.moveTo(Model.PARTY, true);
        //when
        boolean accepted = router(legacy, party).isCardAcceptedAt(CARD, PEDESTAL);
        //then
        assertThat(accepted).isFalse();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 1, 0));
        assertThat(onlyDifference())
                .contains("\"answering\":\"party\"")
                .contains("\"legacy\":true")
                .contains("\"party\":false");
    }

    @Test
    void the_same_answer_of_both_models_is_only_counted() {
        // given
        lever.moveTo(Model.PARTY, true);
        //when
        boolean networkCard = router(legacy, party).isNetworkCard(CARD);
        //then
        assertThat(networkCard).isFalse();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(1, 0, 0));
        assertThat(reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 10)).isEmpty();
    }

    @Test
    void lever_moved_between_questions_takes_effect_at_the_next_question() {
        // given
        CardAcceptance router = router(legacy, party);
        lever.moveTo(Model.LEGACY, false);
        assertThat(router.isCardAcceptedAt(CARD, PEDESTAL)).isTrue();
        //when
        lever.moveTo(Model.PARTY, false);
        //then
        assertThat(router.isCardAcceptedAt(CARD, PEDESTAL)).isFalse();
        //when
        lever.moveTo(Model.LEGACY, false);
        //then
        assertThat(router.isCardAcceptedAt(CARD, PEDESTAL)).isTrue();
    }

    @Test
    void card_unknown_to_the_party_model_is_answered_by_the_old_model_and_counted_as_unknown() {
        // given
        lever.moveTo(Model.PARTY, true);
        //when
        boolean accepted = router(legacy, party).isCardAcceptedAt(CARD_ONLY_IN_OLD_MODEL, PEDESTAL);
        //then
        assertThat(accepted).isTrue();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 1));
        assertThat(reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 10)).isEmpty();
        assertThat(reconciliation.recent(AcceptanceReconciliation.UNKNOWN, 10))
                .singleElement()
                .asString()
                .contains("\"card\":\"5002\"")
                .contains("\"answering\":\"party\"")
                .contains("\"party\":\"unknown\"");
    }

    @Test
    void pedestal_unknown_to_the_party_model_is_answered_by_the_old_model_and_counted_as_unknown() {
        // given
        lever.moveTo(Model.PARTY, false);
        //when
        Set<IssuerName> issuers = router(legacy, party).issuersAcceptedAt(PedestalCode.of("ONLY-IN-OLD-MODEL"));
        Set<HouseCardId> staffCards = router(legacy, party).staffCardsAt(PedestalCode.of("ONLY-IN-OLD-MODEL"));
        //then
        assertThat(issuers).isEqualTo(legacy.issuersAcceptedAt(PedestalCode.of("ONLY-IN-OLD-MODEL")));
        assertThat(staffCards).isEqualTo(legacy.staffCardsAt(PedestalCode.of("ONLY-IN-OLD-MODEL")));
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 2));
    }

    @Test
    void card_unknown_to_the_party_model_while_comparing_on_the_old_model_is_unknown_not_a_difference() {
        // given
        lever.moveTo(Model.LEGACY, true);
        //when
        boolean accepted = router(legacy, party).isCardAcceptedAt(CARD_ONLY_IN_OLD_MODEL, PEDESTAL);
        //then
        assertThat(accepted).isTrue();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 1));
    }

    @Test
    void failure_of_the_party_model_while_the_old_model_answers_does_not_reach_the_caller() {
        // given
        lever.moveTo(Model.LEGACY, true);
        //when
        boolean accepted = router(legacy, new BrokenModel()).isCardAcceptedAt(CARD, PEDESTAL);
        //then
        assertThat(accepted).isTrue();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 1, 0));
        assertThat(onlyDifference()).contains("\"party\":{\"failure\":\"ModelBroken: broken on purpose\"}");
    }

    @Test
    void failure_of_the_old_model_while_the_party_model_answers_does_not_reach_the_caller() {
        // given
        lever.moveTo(Model.PARTY, true);
        //when
        boolean accepted = router(new BrokenModel(), party).isCardAcceptedAt(CARD, PEDESTAL);
        //then
        assertThat(accepted).isFalse();
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 1, 0));
        assertThat(onlyDifference()).contains("\"legacy\":{\"failure\":\"ModelBroken: broken on purpose\"}");
    }

    @Test
    void failure_of_the_answering_model_reaches_the_caller_unchanged() {
        // given
        lever.moveTo(Model.LEGACY, true);
        //then
        assertThatThrownBy(() -> router(new BrokenModel(), party).isCardAcceptedAt(CARD, PEDESTAL))
                .isInstanceOf(ModelBroken.class);
        //when
        lever.moveTo(Model.PARTY, true);
        //then
        assertThatThrownBy(() -> router(legacy, new BrokenModel()).isCardAcceptedAt(CARD, PEDESTAL))
                .isInstanceOf(ModelBroken.class);
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 0));
    }

    @Test
    void every_move_of_the_lever_is_logged_once_at_the_next_question() {
        // given
        Logger routerLog = (Logger) LoggerFactory.getLogger(CardAcceptanceRouter.class);
        ListAppender<ILoggingEvent> logged = new ListAppender<>();
        logged.start();
        routerLog.addAppender(logged);
        CardAcceptance router = router(legacy, party);
        try {
            //when
            lever.moveTo(Model.LEGACY, false);
            router.isNetworkCard(CARD);
            router.isNetworkCard(CARD);
            lever.moveTo(Model.PARTY, true);
            router.isNetworkCard(CARD);
            lever.moveTo(Model.LEGACY, false);
            router.isNetworkCard(CARD);
            //then
            assertThat(logged.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
                    "Card acceptance lever: start → legacy",
                    "Card acceptance lever: legacy → party (comparing)",
                    "Card acceptance lever: party (comparing) → legacy");
        } finally {
            routerLog.detachAppender(logged);
        }
    }

    private CardAcceptance router(CardAcceptance oldModel, CardAcceptance partyModel) {
        return new CardAcceptanceRouter(oldModel, partyModel, lever, reconciliation);
    }

    private String onlyDifference() {
        return reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 10).stream().reduce((a, b) -> {
            throw new AssertionError("more than one difference: " + a + ", " + b);
        }).orElseThrow(() -> new AssertionError("no difference written"));
    }

    /**
     * A model that breaks at every question.
     */
    static class BrokenModel implements CardAcceptance {

        @Override
        public boolean isCardAcceptedAt(CardRfid card, PedestalCode pedestal) {
            throw new ModelBroken();
        }

        @Override
        public Set<IssuerName> issuersAcceptedAt(PedestalCode pedestal) {
            throw new ModelBroken();
        }

        @Override
        public Set<HouseCardId> staffCardsAt(PedestalCode pedestal) {
            throw new ModelBroken();
        }

        @Override
        public boolean isNetworkCard(CardRfid card) {
            throw new ModelBroken();
        }
    }

    static class ModelBroken extends RuntimeException {

        ModelBroken() {
            super("broken on purpose");
        }
    }
}
