package io.pillopl.acceptance;

import io.pillopl.acceptance.AcceptanceLever.Model;
import io.pillopl.card.HouseCardService;
import io.pillopl.config.SystemPropertyService;
import io.pillopl.group.GroupService;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.persistence.dao.CampingCardDao;
import io.pillopl.persistence.dao.PedestalDao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;
import java.time.Clock;

/**
 * {@link CardAcceptance} behind {@link CardAcceptanceRouter}: both models, the lever in SYSTEM_PROPERTY
 * ({@code AcceptanceAnswer}, {@code AcceptanceCompare}) and the reconciliation files.
 * <p>
 * The start-up switch {@code acceptance.model=legacy} (default) or {@code party} (environment:
 * {@code ACCEPTANCE_MODEL}) is the position of the lever until someone sets {@code AcceptanceAnswer}. The
 * reconciliation files go to {@code acceptance.reconciliation.directory} (environment:
 * {@code ACCEPTANCE_RECONCILIATION_DIRECTORY}, default {@code <java.io.tmpdir>/campsite-acceptance}). The Party
 * model lives in memory and is filled by the seeder.
 */
@Configuration
public class AcceptanceConfiguration {

    public static final String LEGACY = "legacy";

    public static final String PARTY = "party";

    private static final Logger LOG = LoggerFactory.getLogger(AcceptanceConfiguration.class);

    @Bean
    public PartyConfiguration partyConfiguration() {
        return PartyConfiguration.inMemory();
    }

    @Bean
    public AcceptanceLever acceptanceLever(@Value("${acceptance.model:" + LEGACY + "}") String model,
                                           SystemPropertyService systemPropertyService) {
        Model startUpModel = Model.named(model).orElseThrow(() -> new UnknownAcceptanceModel(model));
        LOG.info("Card acceptance answered by the {} model", startUpModel.value());
        return new SystemPropertyAcceptanceLever(systemPropertyService, startUpModel);
    }

    @Bean
    public AcceptanceReconciliation acceptanceReconciliation(
            @Value("${acceptance.reconciliation.directory:${java.io.tmpdir}/campsite-acceptance}") String directory) {
        Clock clock = Clock.systemUTC();
        LOG.info("Card acceptance reconciliation files in {}", directory);
        return new AcceptanceReconciliation(new ReconciliationLog(Path.of(directory), clock), clock);
    }

    @Bean
    public CardAcceptance cardAcceptance(AcceptanceLever acceptanceLever, AcceptanceReconciliation reconciliation,
                                         PartyConfiguration partyConfiguration, GroupService groupService,
                                         PedestalDao pedestalDao, CampingCardDao campingCardDao,
                                         HouseCardService houseCardService) {
        return new CardAcceptanceRouter(
                new LegacyCardAcceptance(groupService, pedestalDao, campingCardDao, houseCardService),
                new PartyCardAcceptance(partyConfiguration.acceptancePermissions()),
                acceptanceLever, reconciliation);
    }

    /**
     * {@code acceptance.model} names no model.
     */
    public static class UnknownAcceptanceModel extends RuntimeException {

        UnknownAcceptanceModel(String model) {
            super("Unknown acceptance.model '" + model + "', expected " + LEGACY + " or " + PARTY);
        }
    }
}
