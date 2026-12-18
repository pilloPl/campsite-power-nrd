package io.pillopl.webservice.console.characterization.defaulttariffspec;

/**
 * The tariff that prices a socket and the reason it is that one.
 */
public record SocketPrice(String tariff, PricedBy pricedBy) {

    public enum PricedBy {
        SEASONAL_CONTRACT, SOCKET, PEDESTAL, CAMPSITE_DEFAULT, MARKET_DEFAULT, NO_TARIFF
    }
}
