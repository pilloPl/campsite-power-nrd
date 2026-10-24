package io.pillopl.acceptance;

import io.pillopl.value.HouseCardId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Today's answers of the four places of the specification (miejsca.md), told in the language of the problem.
 * M1 — a card at a socket, M2 — issuers on the local card list, M3 — staff cards on the local card list,
 * M4 — a network card in a partner's change. The driver is chosen once, by the test class.
 */
interface AcceptanceScenarios {

    AcceptanceDsl dsl();

    // M1 — a guest holds the card to a socket

    @Test
    default void card_of_issuer_with_agreement_works_at_pedestal_of_that_campsite() {
        // given
        dsl().campsite("BAY");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().issuer("CARAVAN CLUB");
        dsl().agreementWithCampsite("CARAVAN CLUB", "BAY");
        dsl().guestCard("2001", "CARAVAN CLUB");
        //then
        assertThat(dsl().isCardAcceptedAt("2001", "BAY-P001")).isTrue();
    }

    @Test
    default void card_does_not_work_at_campsite_outside_agreements_of_its_issuer() {
        // given
        dsl().campsite("BAY");
        dsl().campsite("LAKE");
        dsl().pedestal("LAKE-P001", "LAKE");
        dsl().issuer("CARAVAN CLUB");
        dsl().agreementWithCampsite("CARAVAN CLUB", "BAY");
        dsl().guestCard("2002", "CARAVAN CLUB");
        //then
        assertThat(dsl().isCardAcceptedAt("2002", "LAKE-P001")).isFalse();
    }

    @Test
    default void agreement_with_region_covers_campsites_of_the_region_only() {
        // given
        dsl().region("ISTRIA");
        dsl().campsiteIn("BAY", "ISTRIA");
        dsl().campsite("LAKE");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().pedestal("LAKE-P001", "LAKE");
        dsl().issuer("CARAVAN CLUB");
        dsl().agreementWithRegion("CARAVAN CLUB", "ISTRIA");
        dsl().guestCard("2003", "CARAVAN CLUB");
        //then
        assertThat(dsl().isCardAcceptedAt("2003", "BAY-P001")).isTrue();
        assertThat(dsl().isCardAcceptedAt("2003", "LAKE-P001")).isFalse();
    }

    @Test
    default void card_of_issuer_unit_without_own_agreements_works_where_its_organization_has_agreement() {
        // given
        dsl().campsite("BAY");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().issuer("CARAVAN CLUB");
        dsl().issuerWithin("CARAVAN CLUB JUNIOR", "CARAVAN CLUB");
        dsl().agreementWithCampsite("CARAVAN CLUB", "BAY");
        dsl().guestCard("2004", "CARAVAN CLUB JUNIOR");
        //then
        assertThat(dsl().isCardAcceptedAt("2004", "BAY-P001")).isTrue();
    }

    @Test
    default void own_agreements_of_issuer_unit_replace_agreements_of_its_organization() {
        // given
        dsl().campsite("BAY");
        dsl().campsite("LAKE");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().pedestal("LAKE-P001", "LAKE");
        dsl().issuer("CARAVAN CLUB");
        dsl().issuerWithin("CARAVAN CLUB JUNIOR", "CARAVAN CLUB");
        dsl().agreementWithCampsite("CARAVAN CLUB", "BAY");
        dsl().agreementWithCampsite("CARAVAN CLUB JUNIOR", "LAKE");
        dsl().guestCard("2005", "CARAVAN CLUB JUNIOR");
        //then
        assertThat(dsl().isCardAcceptedAt("2005", "LAKE-P001")).isTrue();
        assertThat(dsl().isCardAcceptedAt("2005", "BAY-P001")).isFalse();
    }

    @Test
    default void card_without_holder_does_not_work() {
        // given
        dsl().campsite("BAY");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().cardWithoutHolder("2006");
        //then
        assertThat(dsl().isCardAcceptedAt("2006", "BAY-P001")).isFalse();
    }

    @Test
    default void card_of_issuer_without_agreements_does_not_work() {
        // given
        dsl().campsite("BAY");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().issuer("CARAVAN CLUB");
        dsl().guestCard("2007", "CARAVAN CLUB");
        //then
        assertThat(dsl().isCardAcceptedAt("2007", "BAY-P001")).isFalse();
    }

    // M2 — issuers whose cards go on the local card list of the pedestal

    @Test
    default void campsite_accepts_issuers_with_agreement_with_the_campsite_or_its_region() {
        // given
        dsl().region("ISTRIA");
        dsl().campsiteIn("BAY", "ISTRIA");
        dsl().campsite("LAKE");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().issuer("CARAVAN CLUB");
        dsl().issuer("ADAC");
        dsl().issuer("ANWB");
        dsl().agreementWithCampsite("CARAVAN CLUB", "BAY");
        dsl().agreementWithRegion("ADAC", "ISTRIA");
        dsl().agreementWithCampsite("ANWB", "LAKE");
        //then
        assertThat(dsl().issuersAcceptedAt("BAY-P001")).containsExactlyInAnyOrder("CARAVAN CLUB", "ADAC");
    }

    @Test
    default void campsite_accepts_issuer_units_without_own_agreements_together_with_their_organization() {
        // given
        dsl().campsite("BAY");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().issuer("CARAVAN CLUB");
        dsl().issuerWithin("CARAVAN CLUB JUNIOR", "CARAVAN CLUB");
        dsl().agreementWithCampsite("CARAVAN CLUB", "BAY");
        //then
        assertThat(dsl().issuersAcceptedAt("BAY-P001"))
                .containsExactlyInAnyOrder("CARAVAN CLUB", "CARAVAN CLUB JUNIOR");
    }

    @Test
    default void issuer_unit_with_own_agreements_is_accepted_only_where_its_own_agreements_are() {
        // given
        dsl().campsite("BAY");
        dsl().campsite("LAKE");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().pedestal("LAKE-P001", "LAKE");
        dsl().issuer("CARAVAN CLUB");
        dsl().issuerWithin("CARAVAN CLUB JUNIOR", "CARAVAN CLUB");
        dsl().agreementWithCampsite("CARAVAN CLUB", "BAY");
        dsl().agreementWithCampsite("CARAVAN CLUB JUNIOR", "LAKE");
        //then
        assertThat(dsl().issuersAcceptedAt("BAY-P001")).containsExactlyInAnyOrder("CARAVAN CLUB");
        assertThat(dsl().issuersAcceptedAt("LAKE-P001")).containsExactlyInAnyOrder("CARAVAN CLUB JUNIOR");
    }

    @Test
    default void campsite_without_agreements_accepts_no_issuer() {
        // given
        dsl().campsite("BAY");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().issuer("CARAVAN CLUB");
        //then
        assertThat(dsl().issuersAcceptedAt("BAY-P001")).isEmpty();
    }

    // M3 — staff cards on the local card list of the pedestal

    @Test
    default void staff_cards_of_the_campsite_are_on_its_pedestal_list_and_not_elsewhere() {
        // given
        dsl().campsite("BAY");
        dsl().campsite("LAKE");
        dsl().pedestal("BAY-P001", "BAY");
        HouseCardId anna = dsl().staffCardAtCampsite("3001", "BAY");
        HouseCardId marko = dsl().staffCardAtCampsite("3002", "LAKE");
        //then
        assertThat(dsl().staffCardsAt("BAY-P001")).containsExactlyInAnyOrder(anna).doesNotContain(marko);
    }

    @Test
    default void staff_card_of_the_region_is_on_the_lists_of_all_campsites_of_the_region() {
        // given
        dsl().region("ISTRIA");
        dsl().campsiteIn("BAY", "ISTRIA");
        dsl().campsiteIn("COVE", "ISTRIA");
        dsl().campsite("LAKE");
        dsl().pedestal("BAY-P001", "BAY");
        dsl().pedestal("COVE-P001", "COVE");
        dsl().pedestal("LAKE-P001", "LAKE");
        HouseCardId anna = dsl().staffCardAtCampsite("3003", "BAY");
        HouseCardId regional = dsl().staffCardInRegion("3004", "ISTRIA");
        //then
        assertThat(dsl().staffCardsAt("BAY-P001")).containsExactlyInAnyOrder(anna, regional);
        assertThat(dsl().staffCardsAt("COVE-P001")).containsExactlyInAnyOrder(regional);
        assertThat(dsl().staffCardsAt("LAKE-P001")).isEmpty();
    }

    @Test
    default void switched_off_staff_card_is_not_on_the_list() {
        // given
        dsl().campsite("BAY");
        dsl().pedestal("BAY-P001", "BAY");
        HouseCardId anna = dsl().staffCardAtCampsite("3005", "BAY");
        HouseCardId marko = dsl().staffCardAtCampsite("3006", "BAY");
        //and
        dsl().staffCardSwitchedOff(marko);
        //then
        assertThat(dsl().staffCardsAt("BAY-P001")).containsExactlyInAnyOrder(anna);
    }

    // M4 — a partner sends a change of a card we know

    @Test
    default void card_given_by_the_network_is_a_network_card() {
        // given
        dsl().networkCard("4001");
        //then
        assertThat(dsl().isNetworkCard("4001")).isTrue();
    }

    @Test
    default void card_given_by_a_unit_of_the_network_is_a_network_card() {
        // given
        dsl().issuerWithinTheNetwork("NETWORK KIDS");
        dsl().guestCard("4002", "NETWORK KIDS");
        //then
        assertThat(dsl().isNetworkCard("4002")).isTrue();
    }

    @Test
    default void card_of_another_issuer_is_not_a_network_card() {
        // given
        dsl().issuer("CARAVAN CLUB");
        dsl().guestCard("4003", "CARAVAN CLUB");
        //then
        assertThat(dsl().isNetworkCard("4003")).isFalse();
    }

    @Test
    default void card_without_holder_is_not_a_network_card() {
        // given
        dsl().cardWithoutHolder("4004");
        //then
        assertThat(dsl().isNetworkCard("4004")).isFalse();
    }
}
