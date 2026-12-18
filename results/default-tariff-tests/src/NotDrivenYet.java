package io.pillopl.webservice.console.characterization.defaulttariffspec;

import java.math.BigDecimal;

/**
 * Stub of the port before a driver exists: each scenario is red, never silently green.
 */
public class NotDrivenYet implements CampsitePricing {

    private static UnsupportedOperationException noDriver() {
        return new UnsupportedOperationException("no driver for the campsite pricing yet");
    }

    @Override public void openCampsite(String campsite) { throw noDriver(); }
    @Override public void openSection(String campsite, String section) { throw noDriver(); }
    @Override public void installPedestal(String pedestalCode, String campsiteOrSection) { throw noDriver(); }
    @Override public void hireManager(String person, String campsite) { throw noDriver(); }
    @Override public void hireReception(String person, String campsite) { throw noDriver(); }
    @Override public Decision publishTariff(String tariff, BigDecimal pricePerKwh) { throw noDriver(); }
    @Override public Decision makeMarketStandard(String tariff) { throw noDriver(); }
    @Override public Decision pricePedestalWith(String person, String pedestalCode, String tariff) { throw noDriver(); }
    @Override public Decision setCampsiteDefault(String person, String campsiteOrSection, String tariff) { throw noDriver(); }
    @Override public SocketPrice priceOfSocket(String person, String pedestalCode) { throw noDriver(); }
    @Override public BigDecimal costOfSupply(String person, String pedestalCode, BigDecimal kwh) { throw noDriver(); }
}
