package io.pillopl.acceptance;

import io.pillopl.acceptance.AcceptanceLever.Model;
import io.pillopl.acceptance.AcceptanceLever.Position;
import io.pillopl.acceptance.AcceptanceReconciliation.Summary;
import io.pillopl.card.HouseCardService;
import io.pillopl.config.SystemPropertyKey;
import io.pillopl.config.SystemPropertyService;
import io.pillopl.group.GroupService;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.PedestalDao;
import io.pillopl.test.IntegrationTest;
import io.pillopl.value.CardRfid;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.nio.file.Path;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The lever in the real mechanism: SYSTEM_PROPERTY through {@link SystemPropertyService}, as the application builds
 * it with the default start-up model ({@code legacy}; built here, so a run with {@code ACCEPTANCE_MODEL=party}
 * does not change it). Each test in its own transaction, rolled back; the settings cache is reloaded
 * before and after each test, so no test sees a value of another.
 */
class AcceptanceLeverTest extends IntegrationTest {

    @Autowired SystemPropertyService systemProperties;
    @Autowired GroupService groupService;
    @Autowired PedestalDao pedestalDao;
    @Autowired CampingCardDao campingCardDao;
    @Autowired HouseCardService houseCardService;
    @Autowired PlatformTransactionManager transactionManager;

    @TempDir
    Path reconciliationFiles;

    TransactionStatus test;
    AcceptanceLever lever;

    @BeforeEach
    void noSettingsOfOtherTests() {
        test = transactionManager.getTransaction(new DefaultTransactionDefinition());
        systemProperties.reloadSystemProperties();
        lever = new SystemPropertyAcceptanceLever(systemProperties, Model.LEGACY);
    }

    @AfterEach
    void forgetTheSettings() {
        transactionManager.rollback(test);
        systemProperties.reloadSystemProperties();
    }

    @Test
    void without_settings_the_old_model_answers_and_nothing_is_compared() {
        //then
        assertThat(lever.position()).isEqualTo(new Position(Model.LEGACY, false));
    }

    @Test
    void a_move_in_the_settings_is_seen_at_once() {
        //when
        set(SystemPropertyKey.AcceptanceAnswer, "party");
        //then
        assertThat(lever.position()).isEqualTo(new Position(Model.PARTY, false));
        //when
        set(SystemPropertyKey.AcceptanceCompare, "true");
        //then
        assertThat(lever.position()).isEqualTo(new Position(Model.PARTY, true));
        //when
        set(SystemPropertyKey.AcceptanceAnswer, "legacy");
        set(SystemPropertyKey.AcceptanceCompare, "false");
        //then
        assertThat(lever.position()).isEqualTo(new Position(Model.LEGACY, false));
    }

    @Test
    void an_empty_value_means_the_model_chosen_at_start_up() {
        // given
        AcceptanceLever startedOnParty = new SystemPropertyAcceptanceLever(systemProperties, Model.PARTY);
        //when
        set(SystemPropertyKey.AcceptanceAnswer, "");
        //then
        assertThat(startedOnParty.position().answering()).isEqualTo(Model.PARTY);
        assertThat(lever.position().answering()).isEqualTo(Model.LEGACY);
    }

    @Test
    void a_value_naming_no_model_leaves_the_old_model_answering() {
        //when
        set(SystemPropertyKey.AcceptanceAnswer, "newest");
        //then
        assertThat(lever.position().answering()).isEqualTo(Model.LEGACY);
    }

    /**
     * The Party model of this test is empty, so a question it was asked shows up as unknown.
     */
    @Test
    void the_router_follows_a_move_in_the_settings_at_the_next_question() {
        // given
        Clock clock = Clock.systemUTC();
        AcceptanceReconciliation reconciliation =
                new AcceptanceReconciliation(new ReconciliationLog(reconciliationFiles, clock), clock);
        CardAcceptance router = new CardAcceptanceRouter(
                new LegacyCardAcceptance(groupService, pedestalDao, campingCardDao, houseCardService),
                new PartyCardAcceptance(PartyConfiguration.inMemory().acceptancePermissions()),
                lever, reconciliation);
        router.isNetworkCard(CardRfid.of("6001"));
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 0));
        //when
        set(SystemPropertyKey.AcceptanceAnswer, "party");
        router.isNetworkCard(CardRfid.of("6001"));
        //then
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 1));
    }

    private void set(SystemPropertyKey key, String value) {
        systemProperties.setProperty(key, value, null);
    }
}
