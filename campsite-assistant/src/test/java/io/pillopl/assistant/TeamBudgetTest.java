package io.pillopl.assistant;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TeamBudgetTest {

    private static final Clock DAY_ONE = Clock.fixed(Instant.parse("2026-10-24T10:00:00Z"), ZoneOffset.UTC);
    private static final Clock DAY_TWO = Clock.fixed(Instant.parse("2026-10-25T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void admitsAKnownTeamWithinItsBudget() {
        TeamBudget budget = new TeamBudget("abc123:Zespół 1, def456:Zespół 2", 3, DAY_ONE);

        TeamBudget.Team team = budget.admit("def456");

        assertThat(team.name()).isEqualTo("Zespół 2");
        assertThat(budget.localMode()).isFalse();
    }

    @Test
    void refusesAnUnknownOrMissingCode() {
        TeamBudget budget = new TeamBudget("abc123:Zespół 1", 3, DAY_ONE);

        assertThatThrownBy(() -> budget.admit("zgadnij")).isInstanceOf(AssistantRefused.class)
                .hasMessageContaining("Nieznany kod zespołu");
        assertThatThrownBy(() -> budget.admit(null)).isInstanceOf(AssistantRefused.class);
    }

    @Test
    void refusesATeamThatSpentItsDailyBudget() {
        TeamBudget budget = new TeamBudget("abc123:Zespół 1,def456:Zespół 2", 0.5, DAY_ONE);
        TeamBudget.Team first = budget.admit("abc123");

        budget.record(first, 0.3);
        budget.record(first, 0.25);

        assertThatThrownBy(() -> budget.admit("abc123")).isInstanceOf(AssistantRefused.class)
                .hasMessageContaining("Zespół 1").hasMessageContaining("dzienny budżet");
        assertThat(budget.admit("def456").name()).isEqualTo("Zespół 2");
    }

    @Test
    void countsEveryDayAnew() {
        TeamBudget yesterday = new TeamBudget("abc123:Zespół 1", 0.5, DAY_ONE);
        yesterday.record(yesterday.admit("abc123"), 1.0);

        TeamBudget today = new TeamBudget("abc123:Zespół 1", 0.5, DAY_TWO);

        assertThat(yesterday.overBudget(yesterday.team("abc123"))).isTrue();
        assertThat(today.spentToday(today.team("abc123"))).isZero();
    }

    @Test
    void runsLocallyWithoutTeamsButStillWithinTheBudget() {
        TeamBudget budget = new TeamBudget("", 0.1, DAY_ONE);

        TeamBudget.Team local = budget.admit(null);
        budget.record(local, 0.2);

        assertThat(budget.localMode()).isTrue();
        assertThat(local.code()).isEqualTo(TeamBudget.LOCAL);
        assertThatThrownBy(() -> budget.admit("anything")).isInstanceOf(AssistantRefused.class)
                .hasMessageContaining("dzienny budżet");
    }
}
