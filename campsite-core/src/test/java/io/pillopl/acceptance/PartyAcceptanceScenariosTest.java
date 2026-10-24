package io.pillopl.acceptance;

import io.pillopl.acceptance.world.PartyAcceptanceWorld;
import io.pillopl.party.PartyConfiguration;
import org.junit.jupiter.api.BeforeEach;

/**
 * The same scenarios on the Party model, in memory: a fresh model for every scenario, no Spring, no database.
 */
class PartyAcceptanceScenariosTest implements AcceptanceScenarios {

    AcceptanceDsl dsl;

    @BeforeEach
    void freshModel() {
        PartyConfiguration party = PartyConfiguration.inMemory();
        dsl = new AcceptancePartyDriver(new PartyAcceptanceWorld(party),
                new PartyCardAcceptance(party.acceptancePermissions()));
    }

    @Override
    public AcceptanceDsl dsl() {
        return dsl;
    }
}
