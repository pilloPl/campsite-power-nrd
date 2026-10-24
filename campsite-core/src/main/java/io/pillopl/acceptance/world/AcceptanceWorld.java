package io.pillopl.acceptance.world;

import io.pillopl.value.HouseCardId;

/**
 * Commands that build a situation the way the business tells it: regions, campsites with pedestals, card issuers
 * and their units, acceptance agreements, guest cards, network cards and staff cards.
 * Used only by tests and the seeder, never by production code. One implementation per model.
 */
public interface AcceptanceWorld {

    void region(String name);

    /**
     * A campsite directly in the market, outside any region.
     */
    void campsite(String name);

    void campsiteIn(String name, String region);

    void pedestal(String code, String campsite);

    void issuer(String name);

    /**
     * A unit of an issuer organization (e.g. the junior section of a club); without own agreements it takes over
     * the agreements of the organization.
     */
    void issuerWithin(String name, String organization);

    /**
     * A unit of the network as a card issuer.
     */
    void issuerWithinTheNetwork(String name);

    void agreementWithCampsite(String issuer, String campsite);

    void agreementWithRegion(String issuer, String region);

    /**
     * A card the issuer gave to one of its guests.
     */
    void guestCard(String uid, String issuer);

    /**
     * A card the network itself gave to a guest.
     */
    void networkCard(String uid);

    /**
     * A card the network knows, not given to anybody yet.
     */
    void cardWithoutHolder(String uid);

    HouseCardId staffCardAtCampsite(String uid, String campsite);

    HouseCardId staffCardInRegion(String uid, String region);

    void staffCardSwitchedOff(HouseCardId staffCard);
}
