package io.pillopl.acceptance;

import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;

import java.util.Set;

/**
 * Who may draw power on a campsite: the questions the callers ask, in the language of the problem.
 * Answered today by the old model; a new model can answer the same questions behind this port.
 */
public interface CardAcceptance {

    /**
     * A guest holds the card to a socket: has the issuer of the card an agreement covering the campsite of the
     * pedestal?
     */
    boolean isCardAcceptedAt(CardRfid card, PedestalCode pedestal);

    /**
     * The pedestal gets a list of cards to let in without asking the network: the issuers whose cards the campsite
     * of the pedestal accepts. No order.
     */
    Set<IssuerName> issuersAcceptedAt(PedestalCode pedestal);

    /**
     * The pedestal gets a list of cards to let in without asking the network: the staff cards that belong on it.
     * No order.
     */
    Set<HouseCardId> staffCardsAt(PedestalCode pedestal);

    /**
     * A partner sends a change of a card we know: is it a card of the network?
     */
    boolean isNetworkCard(CardRfid card);
}
