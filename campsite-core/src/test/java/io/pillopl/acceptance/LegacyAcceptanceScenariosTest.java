package io.pillopl.acceptance;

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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

/**
 * The scenarios on the old model, on the project's integration infrastructure (Testcontainers PostgreSQL).
 * Each scenario runs in its own transaction, rolled back afterwards ({@code @Transactional} on the class does not
 * reach the default test methods of the scenario interface).
 */
class LegacyAcceptanceScenariosTest extends IntegrationTest implements AcceptanceScenarios {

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

    TransactionStatus scenario;
    AcceptanceDsl dsl;

    @BeforeEach
    void openScenario() {
        scenario = transactionManager.getTransaction(new DefaultTransactionDefinition());
        dsl = new AcceptanceLegacyDriver(
                new LegacyAcceptanceWorld(groupService, groupManager, guestDao, campingCardDao, houseCardDao,
                        pedestalDao, pedestalTypeDao, locationDao),
                new LegacyCardAcceptance(groupService, pedestalDao, campingCardDao, houseCardService),
                entityManager);
    }

    @AfterEach
    void rollBackScenario() {
        transactionManager.rollback(scenario);
    }

    @Override
    public AcceptanceDsl dsl() {
        return dsl;
    }
}
