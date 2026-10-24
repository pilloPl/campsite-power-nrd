package io.pillopl.assistant;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who may use the assistant and how much a day. Teams come from {@code ASSISTANT_TEAMS} ({@code code:Name,code:Name});
 * each team has the same daily budget in USD ({@code ASSISTANT_DAILY_BUDGET_USD}), counted from the cost OpenRouter
 * reports for every call. Without teams the assistant runs in local mode: one team, no code needed, the same budget.
 * Costs live in memory (a restart starts the day again).
 */
public class TeamBudget {

    public static final String LOCAL = "local";

    public record Team(String code, String name) {
    }

    public record Spending(String team, double spentUsd, double budgetUsd) {

        public double remainingUsd() {
            return Math.max(0, budgetUsd - spentUsd);
        }
    }

    private final Map<String, Team> teams = new LinkedHashMap<>();
    private final double dailyBudgetUsd;
    private final Clock clock;
    private final Map<String, Double> spent = new ConcurrentHashMap<>();

    public TeamBudget(String teamsSpec, double dailyBudgetUsd, Clock clock) {
        this.dailyBudgetUsd = dailyBudgetUsd;
        this.clock = clock;
        if (teamsSpec != null) {
            for (String entry : teamsSpec.split(",")) {
                String trimmed = entry.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                int colon = trimmed.indexOf(':');
                String code = (colon < 0 ? trimmed : trimmed.substring(0, colon)).trim();
                String name = colon < 0 ? code : trimmed.substring(colon + 1).trim();
                if (!code.isEmpty()) {
                    teams.put(code, new Team(code, name.isEmpty() ? code : name));
                }
            }
        }
    }

    public boolean localMode() {
        return teams.isEmpty();
    }

    public double dailyBudgetUsd() {
        return dailyBudgetUsd;
    }

    /**
     * The team of the code, allowed to call the model now.
     *
     * @throws AssistantRefused unknown code (in team mode) or the budget of the day spent
     */
    public Team admit(String code) {
        Team team = team(code);
        if (spentToday(team) >= dailyBudgetUsd) {
            throw new AssistantRefused(String.format(Locale.ROOT,
                    "Zespół „%s” wykorzystał dzienny budżet asystenta (%.3f $ z %.2f $). Asystent ruszy jutro; "
                            + "jeśli trzeba wcześniej, poproś prowadzącego o zwiększenie budżetu.",
                    team.name(), spentToday(team), dailyBudgetUsd));
        }
        return team;
    }

    /**
     * The team of the code without checking the budget (reading sessions, applying proposals: no model call).
     *
     * @throws AssistantRefused unknown code in team mode
     */
    public Team team(String code) {
        if (localMode()) {
            return new Team(LOCAL, "lokalnie");
        }
        Team team = code == null ? null : teams.get(code.trim());
        if (team == null) {
            throw new AssistantRefused("Nieznany kod zespołu. Asystent migracji działa tylko z kodem zespołu z linku "
                    + "od prowadzącego (pole „Kod zespołu”).");
        }
        return team;
    }

    public void record(Team team, double costUsd) {
        if (costUsd > 0) {
            spent.merge(key(team), costUsd, Double::sum);
        }
    }

    public double spentToday(Team team) {
        return spent.getOrDefault(key(team), 0.0);
    }

    public boolean overBudget(Team team) {
        return spentToday(team) >= dailyBudgetUsd;
    }

    public Spending spending(Team team) {
        return new Spending(team.name(), spentToday(team), dailyBudgetUsd);
    }

    private String key(Team team) {
        return team.code() + "|" + LocalDate.now(clock);
    }
}
