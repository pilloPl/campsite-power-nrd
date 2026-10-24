package io.pillopl.seeder;

import io.pillopl.acceptance.world.AcceptanceWorld;
import io.pillopl.value.HouseCardId;

import java.util.List;

/**
 * The situation a local run starts with, told with the commands of the world, the same for both models: a region
 * with two campsites, two campsites outside it, issuers with and without agreements (a club with a unit taking over
 * its agreements and a unit with its own), a unit of the network, guest cards of each, a network card, a card
 * nobody holds yet and staff cards (one switched off). Names and UIDs start with SEED / 770000, apart from the demo.
 */
public final class AcceptanceSeed {

    public static final String REGION = "SEED ISTRIA";

    public static final List<String> PEDESTALS = List.of("SEED-BAY-1", "SEED-COVE-1", "SEED-LAKE-1", "SEED-HILL-1");

    public static final List<String> CAMPSITES = List.of("SEED BAY", "SEED COVE", "SEED LAKE", "SEED HILL");

    public static final List<String> CARDS = List.of("77000001", "77000002", "77000003", "77000004", "77000005",
            "77000006", "77000007", "77000008", "77000009");

    /**
     * UIDs of the staff cards in the order the seed gives them out.
     */
    public static final List<String> STAFF_CARDS = List.of("77000101", "77000102", "77000103", "77000104");

    private AcceptanceSeed() {
    }

    /**
     * @return the staff cards in the order of {@link #STAFF_CARDS}
     */
    public static List<HouseCardId> into(AcceptanceWorld world) {
        world.region(REGION);
        world.campsiteIn("SEED BAY", REGION);
        world.campsiteIn("SEED COVE", REGION);
        world.campsite("SEED LAKE");
        world.campsite("SEED HILL");
        world.pedestal("SEED-BAY-1", "SEED BAY");
        world.pedestal("SEED-COVE-1", "SEED COVE");
        world.pedestal("SEED-LAKE-1", "SEED LAKE");
        world.pedestal("SEED-HILL-1", "SEED HILL");

        world.issuer("SEED CARAVAN CLUB");
        world.issuerWithin("SEED CLUB FAMILY", "SEED CARAVAN CLUB");
        world.issuerWithin("SEED CLUB JUNIOR", "SEED CARAVAN CLUB");
        world.issuer("SEED ADAC");
        world.issuer("SEED ANWB");
        world.issuer("SEED NOMADS");
        world.issuerWithinTheNetwork("SEED NETWORK KIDS");

        world.agreementWithCampsite("SEED CARAVAN CLUB", "SEED BAY");
        world.agreementWithCampsite("SEED CLUB JUNIOR", "SEED LAKE");
        world.agreementWithRegion("SEED ADAC", REGION);
        world.agreementWithCampsite("SEED ANWB", "SEED LAKE");

        world.guestCard("77000001", "SEED CARAVAN CLUB");
        world.guestCard("77000002", "SEED CLUB FAMILY");
        world.guestCard("77000003", "SEED CLUB JUNIOR");
        world.guestCard("77000004", "SEED ADAC");
        world.guestCard("77000005", "SEED ANWB");
        world.guestCard("77000006", "SEED NOMADS");
        world.networkCard("77000007");
        world.guestCard("77000008", "SEED NETWORK KIDS");
        world.cardWithoutHolder("77000009");

        HouseCardId atBay = world.staffCardAtCampsite("77000101", "SEED BAY");
        HouseCardId atLake = world.staffCardAtCampsite("77000102", "SEED LAKE");
        HouseCardId inRegion = world.staffCardInRegion("77000103", REGION);
        HouseCardId atCoveSwitchedOff = world.staffCardAtCampsite("77000104", "SEED COVE");
        world.staffCardSwitchedOff(atCoveSwitchedOff);
        return List.of(atBay, atLake, inRegion, atCoveSwitchedOff);
    }
}
