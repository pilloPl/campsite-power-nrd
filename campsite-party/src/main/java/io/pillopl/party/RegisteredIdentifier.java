package io.pillopl.party;

import java.util.Objects;

/**
 * An identifier of a party known outside the model, e.g. the UID of the card a person holds.
 */
public record RegisteredIdentifier(String type, String value) {

    /** UID of a card as the readers of the pedestals send it; one holder at a time */
    public static final String CARD_UID = "CARD_UID";
    /** number of a staff card (house card) the network gave to a staff member */
    public static final String HOUSE_CARD_NUMBER = "HOUSE_CARD_NUMBER";

    public RegisteredIdentifier {
        Objects.requireNonNull(type, "Identifier type cannot be null");
        Objects.requireNonNull(value, "Identifier value cannot be null");
    }

    public static RegisteredIdentifier cardUid(String uid) {
        return new RegisteredIdentifier(CARD_UID, uid);
    }

    public static RegisteredIdentifier houseCardNumber(long number) {
        return new RegisteredIdentifier(HOUSE_CARD_NUMBER, String.valueOf(number));
    }
}
