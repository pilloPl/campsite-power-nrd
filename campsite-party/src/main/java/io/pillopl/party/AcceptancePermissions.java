package io.pillopl.party;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Permissions derived from relationships at the moment of the question (nothing is copied when a relationship
 * changes): CARDS_ACCEPTED (an issuer's cards at a campsite), CHARGE_AS_STAFF (a staff card at a campsite) and
 * whether a card was given by the network. Pedestals come in as a projection on their campsite.
 */
public class AcceptancePermissions {

    private final Parties parties;
    private final PartyRelationships relationships;
    private final Pedestals pedestals;
    private final CardsWithoutHolder cardsWithoutHolder;
    private final PartyId network;
    private final AgreementsOfIssuer agreementsOfIssuer;
    private final StaffAssignmentReach staffAssignmentReach;

    AcceptancePermissions(Parties parties, PartyRelationships relationships, Pedestals pedestals,
                          CardsWithoutHolder cardsWithoutHolder, PartyId network,
                          AgreementsOfIssuer agreementsOfIssuer, StaffAssignmentReach staffAssignmentReach) {
        this.parties = parties;
        this.relationships = relationships;
        this.pedestals = pedestals;
        this.cardsWithoutHolder = cardsWithoutHolder;
        this.network = network;
        this.agreementsOfIssuer = agreementsOfIssuer;
        this.staffAssignmentReach = staffAssignmentReach;
    }

    /**
     * CARDS_ACCEPTED: the issuer of the card has an agreement covering the campsite of the pedestal (the campsite
     * itself or its region). A card nobody holds is not accepted.
     */
    public Answer<Boolean> isCardAcceptedAt(String cardUid, String pedestalCode) {
        Optional<PartyId> campsite = pedestals.campsiteOf(pedestalCode);
        if (campsite.isEmpty()) {
            return Answer.notKnown("pedestal " + pedestalCode);
        }
        return issuerOfCard(cardUid).map(issuer -> issuer
                .map(found -> covers(agreementsOfIssuer.agreementsOf(found), campsite.get()))
                .orElse(false));
    }

    /**
     * Reverse of CARDS_ACCEPTED: the names of the issuers whose agreements cover the campsite of the pedestal.
     */
    public Answer<Set<String>> issuersAcceptedAt(String pedestalCode) {
        Optional<PartyId> campsite = pedestals.campsiteOf(pedestalCode);
        if (campsite.isEmpty()) {
            return Answer.notKnown("pedestal " + pedestalCode);
        }
        Set<String> issuers = parties.playing(Role.ISSUER).stream()
                .filter(issuer -> covers(agreementsOfIssuer.agreementsOf(issuer.id()), campsite.get()))
                .map(Party::name)
                .collect(Collectors.toSet());
        return Answer.known(issuers);
    }

    /**
     * CHARGE_AS_STAFF: the numbers of the staff cards of the people assigned (now) to the campsite of the pedestal.
     */
    public Answer<Set<Long>> houseCardNumbersAt(String pedestalCode) {
        Optional<PartyId> campsite = pedestals.campsiteOf(pedestalCode);
        if (campsite.isEmpty()) {
            return Answer.notKnown("pedestal " + pedestalCode);
        }
        Set<Long> numbers = new HashSet<>();
        for (PartyId assigning : staffAssignmentReach.assigningParties(campsite.get())) {
            for (PartyRelationship assignment : relationships.from(assigning, RelationshipName.STAFF_ASSIGNMENT)) {
                parties.findBy(assignment.to())
                        .flatMap(person -> person.identifier(RegisteredIdentifier.HOUSE_CARD_NUMBER))
                        .ifPresent(number -> numbers.add(Long.parseLong(number.value())));
            }
        }
        return Answer.known(numbers);
    }

    /**
     * The card was given by the network itself or by a unit belonging to the network. A card nobody holds is not.
     */
    public Answer<Boolean> isNetworkCard(String cardUid) {
        return issuerOfCard(cardUid).map(issuer -> issuer.map(this::belongsToNetwork).orElse(false));
    }

    /**
     * Known card with its issuer, known card nobody holds (empty), or a card the model does not know.
     */
    private Answer<Optional<PartyId>> issuerOfCard(String cardUid) {
        Optional<Party> holder = parties.findOneBy(RegisteredIdentifier.cardUid(cardUid));
        if (holder.isEmpty()) {
            return cardsWithoutHolder.contains(cardUid)
                    ? Answer.known(Optional.empty())
                    : Answer.notKnown("card " + cardUid);
        }
        return Answer.known(relationships.to(holder.get().id(), RelationshipName.CARD_ISSUANCE).stream()
                .map(PartyRelationship::from)
                .findFirst());
    }

    private boolean covers(List<PartyRelationship> agreements, PartyId campsite) {
        Set<PartyId> coveringParties = new HashSet<>();
        coveringParties.add(campsite);
        relationships.from(campsite, RelationshipName.REGION_MEMBERSHIP)
                .forEach(membership -> coveringParties.add(membership.to()));
        return agreements.stream().anyMatch(agreement -> coveringParties.contains(agreement.to()));
    }

    private boolean belongsToNetwork(PartyId issuer) {
        PartyId current = issuer;
        for (int step = 0; step < 64; step++) {
            if (current.equals(network)) {
                return true;
            }
            List<PartyRelationship> membership = relationships.from(current, RelationshipName.ISSUER_MEMBERSHIP);
            if (membership.isEmpty()) {
                return false;
            }
            current = membership.getFirst().to();
        }
        return false;
    }
}
