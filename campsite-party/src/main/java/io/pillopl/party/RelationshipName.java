package io.pillopl.party;

/**
 * The relationships between parties the questions of acceptance need. Every relationship goes from → to.
 */
public enum RelationshipName {
    /** issuer → campsite or region where the cards of the issuer are accepted */
    ACCEPTANCE_AGREEMENT,
    /** issuer unit → issuer organization it belongs to */
    ISSUER_MEMBERSHIP,
    /** issuer → person holding the card the issuer gave (the person is known by the CARD_UID) */
    CARD_ISSUANCE,
    /** campsite or region → person working there with a staff card */
    STAFF_ASSIGNMENT,
    /** campsite → region it is in */
    REGION_MEMBERSHIP
}
