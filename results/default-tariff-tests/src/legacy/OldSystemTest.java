package io.pillopl.webservice.console.characterization.defaulttariffspec.legacy;

import io.pillopl.group.GroupManager;
import io.pillopl.infrastructure.InfrastructureFixture;
import io.pillopl.webservice.console.WebServiceIntegrationTest;
import io.pillopl.webservice.console.characterization.defaulttariffspec.CampsitePricing;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The one place that chooses which system the campsite pricing scenarios run against: the old console, through
 * its HTTP endpoints, inside the rolled-back test transaction.
 */
public abstract class OldSystemTest extends WebServiceIntegrationTest {

    @Autowired
    GroupManager groupManager;

    @Autowired
    InfrastructureFixture infrastructure;

    protected CampsitePricing system() {
        return new LegacyCampsitePricing(mockMvc, objectMapper, console, groupManager, infrastructure);
    }
}
