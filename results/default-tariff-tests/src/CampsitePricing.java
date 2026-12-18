package io.pillopl.webservice.console.characterization.defaulttariffspec;

import java.math.BigDecimal;

/**
 * What a campsite manager and the reception can do and see about the price of electricity on the sockets.
 * Campsites, sections, pedestals, tariffs and people are named by the test; the port speaks only in those names.
 */
public interface CampsitePricing {

    void openCampsite(String campsite);

    void openSection(String campsite, String section);

    /**
     * A pedestal with one socket at a campsite or at a section of it.
     */
    void installPedestal(String pedestalCode, String campsiteOrSection);

    void hireManager(String person, String campsite);

    void hireReception(String person, String campsite);

    /**
     * A tariff with one price per kWh, nothing else.
     */
    Decision publishTariff(String tariff, BigDecimal pricePerKwh);

    /**
     * The tariff the whole market uses when nothing more specific is set.
     */
    Decision makeMarketStandard(String tariff);

    /**
     * The pedestal gets a tariff of its own, valid from yesterday.
     */
    Decision pricePedestalWith(String person, String pedestalCode, String tariff);

    Decision setCampsiteDefault(String person, String campsiteOrSection, String tariff);

    /**
     * Which tariff prices a supply on the socket of the pedestal now, and why.
     */
    SocketPrice priceOfSocket(String person, String pedestalCode);

    /**
     * What a supply of the given energy on the socket of the pedestal costs now.
     */
    BigDecimal costOfSupply(String person, String pedestalCode, BigDecimal kwh);
}
