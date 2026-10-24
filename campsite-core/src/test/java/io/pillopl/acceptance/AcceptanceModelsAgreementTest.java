package io.pillopl.acceptance;

import io.pillopl.acceptance.AcceptanceLever.Model;
import io.pillopl.acceptance.AcceptanceReconciliation.Summary;
import io.pillopl.acceptance.world.LegacyAcceptanceWorld;
import io.pillopl.card.HouseCardService;
import io.pillopl.group.GroupManager;
import io.pillopl.group.GroupService;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.GuestDao;
import io.pillopl.persistence.dao.HouseCardDao;
import io.pillopl.persistence.dao.LocationDao;
import io.pillopl.persistence.dao.PedestalDao;
import io.pillopl.persistence.dao.PedestalTypeDao;
import io.pillopl.test.IntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Both models say the same: every scenario builds its situation in both models through the router; afterwards every
 * question of the port about every card and pedestal of the situation is asked with the lever on the old model,
 * then, after moving the lever to the Party model (comparing on), once more — the answers must be equal, the Party
 * model must have answered each of them itself (none unknown to it) and the reconciliation must have found no
 * difference. What the answers are is checked by the scenarios, not here. The world of the seed — the same check in
 * {@code campsite-server} ({@code AcceptanceSeedModelsAgreementTest}).
 */
class AcceptanceModelsAgreementTest extends IntegrationTest implements AcceptanceScenarios {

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

    TransactionStatus scenario;
    InMemoryAcceptanceLever lever;
    AcceptanceReconciliation reconciliation;
    AcceptanceRouterDriver dsl;

    @BeforeEach
    void openScenario() {
        scenario = transactionManager.getTransaction(new DefaultTransactionDefinition());
        lever = new InMemoryAcceptanceLever();
        Clock clock = Clock.systemUTC();
        reconciliation = new AcceptanceReconciliation(new ReconciliationLog(reconciliationFiles, clock), clock);
        dsl = new AcceptanceRouterDriver(
                new LegacyAcceptanceWorld(groupService, groupManager, guestDao, campingCardDao, houseCardDao,
                        pedestalDao, pedestalTypeDao, locationDao),
                new LegacyCardAcceptance(groupService, pedestalDao, campingCardDao, houseCardService),
                lever, reconciliation, entityManager);
    }

    @AfterEach
    void both_models_say_the_same_about_the_situation_of_the_scenario() {
        try {
            // given
            lever.moveTo(Model.LEGACY, false);
            Map<String, Object> fromLegacy = dsl.everyAnswer();
            Summary before = reconciliation.summary();
            //when
            lever.moveTo(Model.PARTY, true);
            Map<String, Object> fromParty = dsl.everyAnswer();
            //then
            Summary after = reconciliation.summary();
            assertThat(fromParty).isEqualTo(fromLegacy);
            assertThat(after.unknown() - before.unknown()).as("unknown to the Party model").isZero();
            assertThat(after.different() - before.different()).as("differences found by the reconciliation").isZero();
            assertThat(after.agreed() - before.agreed()).as("questions compared").isEqualTo(fromParty.size());
        } finally {
            transactionManager.rollback(scenario);
        }
    }

    @Override
    public AcceptanceDsl dsl() {
        return dsl;
    }
}
