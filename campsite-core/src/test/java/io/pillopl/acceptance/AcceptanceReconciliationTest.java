package io.pillopl.acceptance;

import io.pillopl.acceptance.AcceptanceLever.Model;
import io.pillopl.acceptance.AcceptanceReconciliation.Outcome;
import io.pillopl.acceptance.AcceptanceReconciliation.Question;
import io.pillopl.acceptance.AcceptanceReconciliation.Summary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AcceptanceReconciliationTest {

    static final Instant NOW = Instant.parse("2026-10-24T18:00:00Z");

    static final Question CARD_AT_PEDESTAL = new Question("isCardAcceptedAt",
            Map.of("card", "77000001", "pedestal", "SEED-BAY-1"));

    static final Question ISSUERS_AT_PEDESTAL = new Question("issuersAcceptedAt", Map.of("pedestal", "SEED-BAY-1"));

    @TempDir
    Path directory;

    AcceptanceReconciliation reconciliation;

    @BeforeEach
    void freshReconciliation() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        reconciliation = new AcceptanceReconciliation(new ReconciliationLog(directory, clock), clock);
    }

    @Test
    void the_same_answer_is_only_counted() {
        //when
        reconciliation.compare(CARD_AT_PEDESTAL, Model.LEGACY, Outcome.answered(true), Outcome.answered(true));
        //then
        assertThat(reconciliation.summary()).isEqualTo(new Summary(1, 0, 0));
        assertThat(Files.exists(directory.resolve("acceptance-differences-2026-10-24.jsonl"))).isFalse();
    }

    @Test
    void sets_in_another_order_are_the_same_answer() {
        //when
        reconciliation.compare(ISSUERS_AT_PEDESTAL, Model.PARTY,
                Outcome.answered(Set.of(IssuerName.of("SEED ADAC"), IssuerName.of("SEED ANWB"))),
                Outcome.answered(Set.of(IssuerName.of("SEED ANWB"), IssuerName.of("SEED ADAC"))));
        //then
        assertThat(reconciliation.summary()).isEqualTo(new Summary(1, 0, 0));
    }

    @Test
    void a_different_answer_is_written_with_the_question_and_both_answers() {
        //when
        reconciliation.compare(CARD_AT_PEDESTAL, Model.PARTY, Outcome.answered(true), Outcome.answered(false));
        //then
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 1, 0));
        List<String> lines = reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 10);
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0))
                .contains("\"at\":\"2026-10-24T18:00:00Z\"")
                .contains("\"question\":\"isCardAcceptedAt\"")
                .contains("\"card\":\"77000001\"")
                .contains("\"answering\":\"party\"")
                .contains("\"legacy\":true")
                .contains("\"party\":false")
                .contains("\"diff\":\"true → false\"");
    }

    @Test
    void a_difference_of_sets_names_what_is_only_on_each_side() {
        //when
        reconciliation.compare(ISSUERS_AT_PEDESTAL, Model.LEGACY,
                Outcome.answered(Set.of(IssuerName.of("SEED ADAC"), IssuerName.of("SEED ANWB"))),
                Outcome.answered(Set.of(IssuerName.of("SEED ADAC"), IssuerName.of("SEED NOMADS"))));
        //then
        assertThat(reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 10).get(0))
                .contains("\"diff\":\"only in legacy: [SEED ANWB], only in party: [SEED NOMADS]\"")
                .contains("\"legacy\":[\"SEED ADAC\",\"SEED ANWB\"]");
    }

    @Test
    void a_failure_on_one_side_is_a_difference() {
        //when
        reconciliation.compare(CARD_AT_PEDESTAL, Model.PARTY,
                Outcome.failed(new IllegalStateException("broken tree")), Outcome.answered(true));
        //then
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 1, 0));
        assertThat(reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 10).get(0))
                .contains("\"legacy\":{\"failure\":\"IllegalStateException: broken tree\"}")
                .contains("\"diff\":\"IllegalStateException: broken tree → true\"");
    }

    @Test
    void unknown_to_the_new_model_is_counted_apart_and_is_not_a_difference() {
        //when
        reconciliation.unknownToNewModel(CARD_AT_PEDESTAL, Model.PARTY, "The Party model does not know card 1");
        //then
        assertThat(reconciliation.summary()).isEqualTo(new Summary(0, 0, 1));
        assertThat(reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 10)).isEmpty();
        assertThat(reconciliation.recent(AcceptanceReconciliation.UNKNOWN, 10).get(0))
                .contains("\"party\":\"unknown\"")
                .contains("\"reason\":\"The Party model does not know card 1\"");
    }

    @Test
    void recent_differences_are_the_last_ones_newest_last() {
        // given
        reconciliation.compare(CARD_AT_PEDESTAL, Model.LEGACY, Outcome.answered(true), Outcome.answered(false));
        reconciliation.compare(CARD_AT_PEDESTAL, Model.LEGACY, Outcome.answered(false), Outcome.answered(true));
        reconciliation.compare(CARD_AT_PEDESTAL, Model.LEGACY, Outcome.answered(true), Outcome.answered(false));
        //when
        List<String> recent = reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, 2);
        //then
        assertThat(recent).hasSize(2);
        assertThat(recent.get(0)).contains("\"diff\":\"false → true\"");
        assertThat(recent.get(1)).contains("\"diff\":\"true → false\"");
    }
}
