package io.pillopl.webservice.console.characterization.defaulttariffspec;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Steps of the campsite pricing scenarios in the words of a campsite manager. Steps in the past tense check that
 * they succeeded; expected costs come from the prices the test itself gave the tariffs.
 */
public class CampsitePricingDsl {

    private final CampsitePricing system;
    private final Map<String, BigDecimal> pricePerKwh = new HashMap<>();

    public CampsitePricingDsl(CampsitePricing system) {
        this.system = system;
    }

    public void campsiteWasOpened(String campsite) {
        system.openCampsite(campsite);
    }

    public void sectionWasOpened(String section, String campsite) {
        system.openSection(campsite, section);
    }

    public void pedestalWasInstalled(String pedestalCode, String campsiteOrSection) {
        system.installPedestal(pedestalCode, campsiteOrSection);
    }

    public void tariffWasPublished(String tariff, String pricePerKwh) {
        BigDecimal price = new BigDecimal(pricePerKwh);
        assertThat(system.publishTariff(tariff, price).isAccepted()).as("tariff %s published", tariff).isTrue();
        this.pricePerKwh.put(tariff, price);
    }

    public void marketStandardTariffWas(String tariff) {
        assertThat(system.makeMarketStandard(tariff).isAccepted()).as("%s is the market standard", tariff).isTrue();
    }

    public Manager managerOf(String campsite) {
        String person = "manager of " + campsite;
        system.hireManager(person, campsite);
        return new Manager(person);
    }

    public Reception receptionOf(String campsite) {
        String person = "reception of " + campsite;
        system.hireReception(person, campsite);
        return new Reception(person);
    }

    /**
     * Cost of a supply priced only by energy: kWh times the price per kWh of the tariff, in euro, two decimals.
     */
    public BigDecimal costWith(String tariff, String kwh) {
        return pricePerKwh.get(tariff).multiply(new BigDecimal(kwh)).setScale(2, RoundingMode.HALF_UP);
    }

    public class Manager {

        private final String person;

        Manager(String person) {
            this.person = person;
        }

        public void pricedPedestalWith(String pedestalCode, String tariff) {
            assertThat(system.pricePedestalWith(person, pedestalCode, tariff).isAccepted())
                    .as("pedestal %s priced with %s", pedestalCode, tariff).isTrue();
        }

        public Decision setsCampsiteDefault(String campsiteOrSection, String tariff) {
            return system.setCampsiteDefault(person, campsiteOrSection, tariff);
        }
    }

    public class Reception {

        private final String person;

        Reception(String person) {
            this.person = person;
        }

        public SocketPrice seesSocketOf(String pedestalCode) {
            return system.priceOfSocket(person, pedestalCode);
        }

        public BigDecimal chargesForSupplyOn(String pedestalCode, String kwh) {
            return system.costOfSupply(person, pedestalCode, new BigDecimal(kwh));
        }
    }
}
