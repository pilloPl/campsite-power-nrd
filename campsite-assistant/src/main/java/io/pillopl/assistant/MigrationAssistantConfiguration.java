package io.pillopl.assistant;

import io.pillopl.acceptance.AcceptanceLever;
import io.pillopl.acceptance.AcceptanceReconciliation;
import io.pillopl.acceptance.LegacyCardAcceptance;
import io.pillopl.card.HouseCardService;
import io.pillopl.group.GroupService;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.PedestalDao;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.time.Clock;

/**
 * The migration assistant over the running application: the legacy tables (read-only), the legacy adapter of the
 * port and the live Party model (the same {@link PartyConfiguration} bean the router's Party adapter answers from).
 * <p>
 * Environment: {@code ASSISTANT_ENGINE} ({@code openrouter} default, {@code claude-code} only for the trainer's local
 * tests, see {@link ClaudeCodeEngine}), {@code OPENROUTER_API_KEY} (no key: the assistant refuses to start a conversation),
 * {@code APP_ASSISTANT_MODEL} (default: the newest Claude Opus with tools on OpenRouter), {@code ASSISTANT_TEAMS}
 * ({@code code:Name,code:Name}; empty = local mode without team codes), {@code ASSISTANT_DAILY_BUDGET_USD}
 * (default 3, per team and day), {@code ASSISTANT_TURN_BUDGET_USD} (default 0.75: one answer stops there and asks
 * whether to go on).
 */
@Configuration
public class MigrationAssistantConfiguration {

    @Bean
    MigrationKnowledge migrationKnowledge() {
        return new MigrationKnowledge();
    }

    @Bean
    TeamBudget assistantTeamBudget(@Value("${ASSISTANT_TEAMS:}") String teams,
                                   @Value("${ASSISTANT_DAILY_BUDGET_USD:3}") double dailyBudgetUsd) {
        return new TeamBudget(teams, dailyBudgetUsd, Clock.systemDefaultZone());
    }

    @Bean
    AcceptancePlaces acceptancePlaces(GroupService groupService, PedestalDao pedestalDao, CampingCardDao campingCardDao,
                                      HouseCardService houseCardService, PlatformTransactionManager transactionManager) {
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        return new AcceptancePlaces(new LegacyCardAcceptance(groupService, pedestalDao, campingCardDao, houseCardService),
                readOnly);
    }

    @Bean
    Transfers assistantTransfers(PartyConfiguration partyConfiguration, AcceptancePlaces places,
                                 MigrationKnowledge knowledge) {
        return new Transfers(partyConfiguration, new PartyMigration(), places, knowledge);
    }

    @Bean
    MigrationAssistant migrationAssistant(PartyConfiguration partyConfiguration, DataSource dataSource,
                                          AcceptancePlaces places, MigrationKnowledge knowledge, TeamBudget budget,
                                          Transfers transfers, AcceptanceReconciliation reconciliation,
                                          AcceptanceLever lever,
                                          @Value("${OPENROUTER_API_KEY:}") String apiKey,
                                          @Value("${APP_ASSISTANT_MODEL:}") String model,
                                          @Value("${ASSISTANT_TURN_BUDGET_USD:0.75}") double turnBudgetUsd,
                                          @Value("${ASSISTANT_ENGINE:openrouter}") String engine,
                                          @Value("${ASSISTANT_ENGINE_FAKE_COST_USD:0}") double fakeCostUsd) {
        PartyView partyView = new PartyView(partyConfiguration);
        AssistantTools tools = new AssistantTools(new ReadOnlySql(dataSource), partyView, places, partyConfiguration,
                knowledge, transfers);
        ChatEngine chatEngine = switch (engine.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "openrouter", "" -> new OpenRouterClient();
            case "claude-code" -> new ClaudeCodeEngine(fakeCostUsd);
            default -> throw new IllegalArgumentException("ASSISTANT_ENGINE: openrouter albo claude-code, nie " + engine);
        };
        return new MigrationAssistant(chatEngine, tools, knowledge, budget, partyView, transfers,
                reconciliation, lever, places, partyConfiguration, apiKey, model, turnBudgetUsd);
    }
}
