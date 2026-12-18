package io.pillopl.webservice.console.characterization.defaulttariffspec;

import io.pillopl.webservice.console.characterization.defaulttariffspec.CampsitePricingDsl.Manager;
import io.pillopl.webservice.console.characterization.defaulttariffspec.CampsitePricingDsl.Reception;
import io.pillopl.webservice.console.characterization.defaulttariffspec.SocketPrice.PricedBy;
import io.pillopl.webservice.console.characterization.defaulttariffspec.legacy.OldSystemTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The manager sets a default tariff for a campsite; the reception sees which tariff prices the sockets.
 */
class CampsiteDefaultTariffScenarioTest extends OldSystemTest {

    CampsitePricingDsl campsites;

    @BeforeEach
    void world() {
        campsites = new CampsitePricingDsl(system());
        campsites.tariffWasPublished("WF MARKET STANDARD", "0.25");
        campsites.marketStandardTariffWas("WF MARKET STANDARD");
        campsites.tariffWasPublished("WF BAY EVENINGS", "0.40");
        campsites.tariffWasPublished("WF BAY POWER", "0.60");
        campsites.campsiteWasOpened("WF BAY");
        campsites.sectionWasOpened("WF BAY NORTH", "WF BAY");
        campsites.campsiteWasOpened("WF COVE");
        campsites.pedestalWasInstalled("HR-WFB-P001", "WF BAY");
        campsites.pedestalWasInstalled("HR-WFB-P002", "WF BAY NORTH");
        campsites.pedestalWasInstalled("HR-WFB-P003", "WF BAY");
        campsites.pedestalWasInstalled("HR-WFC-P001", "WF COVE");
    }

    @Test
    void campsiteDefaultPricesTheSocketsOfTheCampsiteAndOfItsSections() {
        Manager manager = campsites.managerOf("WF BAY");
        Reception reception = campsites.receptionOf("WF BAY");
        assertThat(reception.seesSocketOf("HR-WFB-P001"))
                .isEqualTo(new SocketPrice("WF MARKET STANDARD", PricedBy.MARKET_DEFAULT));

        Decision decision = manager.setsCampsiteDefault("WF BAY", "WF BAY EVENINGS");

        assertThat(decision.isAccepted()).isTrue();
        assertThat(reception.seesSocketOf("HR-WFB-P001"))
                .isEqualTo(new SocketPrice("WF BAY EVENINGS", PricedBy.CAMPSITE_DEFAULT));
        assertThat(reception.seesSocketOf("HR-WFB-P002"))
                .as("socket at a section of the campsite")
                .isEqualTo(new SocketPrice("WF BAY EVENINGS", PricedBy.CAMPSITE_DEFAULT));
        assertThat(reception.chargesForSupplyOn("HR-WFB-P001", "10"))
                .isEqualByComparingTo(campsites.costWith("WF BAY EVENINGS", "10"));
    }

    @Test
    void pedestalWithATariffOfItsOwnKeepsItWhenTheCampsiteGetsADefault() {
        Manager manager = campsites.managerOf("WF BAY");
        Reception reception = campsites.receptionOf("WF BAY");
        manager.pricedPedestalWith("HR-WFB-P003", "WF BAY POWER");

        manager.setsCampsiteDefault("WF BAY", "WF BAY EVENINGS");

        assertThat(reception.seesSocketOf("HR-WFB-P003"))
                .isEqualTo(new SocketPrice("WF BAY POWER", PricedBy.PEDESTAL));
        assertThat(reception.chargesForSupplyOn("HR-WFB-P003", "10"))
                .isEqualByComparingTo(campsites.costWith("WF BAY POWER", "10"));
        assertThat(reception.seesSocketOf("HR-WFB-P001"))
                .as("the pedestal next to it, without a tariff of its own")
                .isEqualTo(new SocketPrice("WF BAY EVENINGS", PricedBy.CAMPSITE_DEFAULT));
    }

    @Test
    void managerIsRefusedTheDefaultOfAnotherCampsiteAndItsSocketsKeepTheirPrice() {
        Manager bayManager = campsites.managerOf("WF BAY");
        Reception coveReception = campsites.receptionOf("WF COVE");
        assertThat(coveReception.seesSocketOf("HR-WFC-P001"))
                .isEqualTo(new SocketPrice("WF MARKET STANDARD", PricedBy.MARKET_DEFAULT));

        Decision decision = bayManager.setsCampsiteDefault("WF COVE", "WF BAY EVENINGS");

        assertThat(decision.refusal()).isEqualTo(Decision.Refusal.NOT_ALLOWED);
        assertThat(coveReception.seesSocketOf("HR-WFC-P001"))
                .as("cove socket after the refused request")
                .isEqualTo(new SocketPrice("WF MARKET STANDARD", PricedBy.MARKET_DEFAULT));
        assertThat(coveReception.chargesForSupplyOn("HR-WFC-P001", "10"))
                .isEqualByComparingTo(campsites.costWith("WF MARKET STANDARD", "10"));
    }

    @Test
    void theSameRequestOnTheManagersOwnCampsiteIsAccepted() {
        Manager bayManager = campsites.managerOf("WF BAY");
        Reception bayReception = campsites.receptionOf("WF BAY");

        Decision decision = bayManager.setsCampsiteDefault("WF BAY", "WF BAY EVENINGS");

        assertThat(decision.refusal()).as("own campsite").isNull();
        assertThat(bayReception.seesSocketOf("HR-WFB-P001"))
                .as("bay socket after the accepted request")
                .isEqualTo(new SocketPrice("WF BAY EVENINGS", PricedBy.CAMPSITE_DEFAULT));
    }

    @Test
    void sectionWithADefaultOfItsOwnKeepsItAndTheRestOfTheCampsiteKeepsTheCampsiteDefault() {
        Manager manager = campsites.managerOf("WF BAY");
        Reception reception = campsites.receptionOf("WF BAY");
        manager.setsCampsiteDefault("WF BAY", "WF BAY EVENINGS");

        Decision decision = manager.setsCampsiteDefault("WF BAY NORTH", "WF BAY POWER");

        assertThat(decision.isAccepted()).as("default of a section").isTrue();
        assertThat(reception.seesSocketOf("HR-WFB-P002"))
                .as("socket at the section")
                .isEqualTo(new SocketPrice("WF BAY POWER", PricedBy.CAMPSITE_DEFAULT));
        assertThat(reception.seesSocketOf("HR-WFB-P001"))
                .as("socket elsewhere on the campsite")
                .isEqualTo(new SocketPrice("WF BAY EVENINGS", PricedBy.CAMPSITE_DEFAULT));
        assertThat(reception.chargesForSupplyOn("HR-WFB-P002", "10"))
                .isEqualByComparingTo(campsites.costWith("WF BAY POWER", "10"));
    }
}
