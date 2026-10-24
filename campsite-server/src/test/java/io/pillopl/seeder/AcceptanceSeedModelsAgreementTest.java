package io.pillopl.seeder;

import io.pillopl.acceptance.AcceptanceReconciliation;
import io.pillopl.acceptance.AcceptanceReconciliation.Summary;
import io.pillopl.acceptance.CardAcceptance;
import io.pillopl.config.SystemPropertyKey;
import io.pillopl.config.SystemPropertyService;
import io.pillopl.test.IntegrationTest;
import io.pillopl.value.CardRfid;
import io.pillopl.value.PedestalCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Both models say the same about the seed, in the application as it runs locally (profile {@code acceptance-seed}:
 * the seeder fills both models at start-up): every question of the port about every seeded card (guest, network and
 * staff cards) and pedestal is asked through the application's router with the lever on the old model, then the lever
 * is moved in SYSTEM_PROPERTY to the Party model with comparing on and the same questions are asked again. The
 * answers must be equal, none unknown to the Party model, no difference in the reconciliation. What the answers are
 * is not checked here. The situations of the scenarios — {@code AcceptanceModelsAgreementTest} in campsite-core.
 */
@ActiveProfiles({"integration-test", "acceptance-seed"})
@TestPropertySource(properties = "acceptance.reconciliation.directory=target/acceptance-seed-agreement")
class AcceptanceSeedModelsAgreementTest extends IntegrationTest {

    @Autowired CardAcceptance cardAcceptance;
    @Autowired AcceptanceReconciliation reconciliation;
    @Autowired SystemPropertyService systemProperties;
    @Autowired PlatformTransactionManager transactionManager;

    @AfterEach
    void leverBackToStartUp() {
        systemProperties.setProperty(SystemPropertyKey.AcceptanceAnswer, "", null);
        systemProperties.setProperty(SystemPropertyKey.AcceptanceCompare, "", null);
    }

    @Test
    void both_models_say_the_same_about_the_seed() {
        // given
        systemProperties.setProperty(SystemPropertyKey.AcceptanceAnswer, "legacy", null);
        systemProperties.setProperty(SystemPropertyKey.AcceptanceCompare, "false", null);
        Map<String, Object> fromLegacy = everyAnswer();
        Summary before = reconciliation.summary();
        //when
        systemProperties.setProperty(SystemPropertyKey.AcceptanceAnswer, "party", null);
        systemProperties.setProperty(SystemPropertyKey.AcceptanceCompare, "true", null);
        Map<String, Object> fromParty = everyAnswer();
        //then
        Summary after = reconciliation.summary();
        assertThat(fromParty).isEqualTo(fromLegacy);
        assertThat(after.unknown() - before.unknown()).as("unknown to the Party model").isZero();
        assertThat(after.different() - before.different()).as("differences found by the reconciliation").isZero();
        assertThat(after.agreed() - before.agreed()).as("questions compared").isEqualTo(fromParty.size());
    }

    private Map<String, Object> everyAnswer() {
        List<String> cards = new ArrayList<>(AcceptanceSeed.CARDS);
        cards.addAll(AcceptanceSeed.STAFF_CARDS);
        Map<String, Object> answers = new LinkedHashMap<>();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (String card : cards) {
                for (String pedestal : AcceptanceSeed.PEDESTALS) {
                    answers.put("isCardAcceptedAt(" + card + ", " + pedestal + ")", answerOf(() ->
                            cardAcceptance.isCardAcceptedAt(CardRfid.of(card), PedestalCode.of(pedestal))));
                }
                answers.put("isNetworkCard(" + card + ")",
                        answerOf(() -> cardAcceptance.isNetworkCard(CardRfid.of(card))));
            }
            for (String pedestal : AcceptanceSeed.PEDESTALS) {
                answers.put("issuersAcceptedAt(" + pedestal + ")",
                        answerOf(() -> cardAcceptance.issuersAcceptedAt(PedestalCode.of(pedestal))));
                answers.put("staffCardsAt(" + pedestal + ")",
                        answerOf(() -> cardAcceptance.staffCardsAt(PedestalCode.of(pedestal))));
            }
        });
        return answers;
    }

    private static Object answerOf(Supplier<Object> question) {
        try {
            return question.get();
        } catch (RuntimeException e) {
            return "failed: " + e.getClass().getSimpleName();
        }
    }
}
