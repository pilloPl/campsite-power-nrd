package io.pillopl.acceptance;

import io.pillopl.acceptance.world.AcceptanceWorld;
import io.pillopl.value.HouseCardId;

import java.util.Set;

/**
 * The language of the scenarios: the commands of the world plus the questions of {@link CardAcceptance}.
 * No logic, no assertions; one driver per model implements it.
 */
interface AcceptanceDsl extends AcceptanceWorld {

    boolean isCardAcceptedAt(String uid, String pedestal);

    Set<String> issuersAcceptedAt(String pedestal);

    Set<HouseCardId> staffCardsAt(String pedestal);

    boolean isNetworkCard(String uid);
}
