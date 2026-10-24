package io.pillopl.party;

import java.util.Objects;

/**
 * A role a party plays in the network of campsites.
 */
public record Role(String name) {

    /** gives cards to guests */
    public static final Role ISSUER = new Role("ISSUER");
    /** a campsite: lets cards draw power at its pedestals */
    public static final Role ACCEPTOR = new Role("ACCEPTOR");
    /** a region the campsites are in */
    public static final Role REGION = new Role("REGION");
    /** holds a card given by an issuer */
    public static final Role CARDHOLDER = new Role("CARDHOLDER");
    /** works on a campsite with a staff card */
    public static final Role STAFF_MEMBER = new Role("STAFF_MEMBER");
    /** runs the network itself */
    public static final Role NETWORK_OPERATOR = new Role("NETWORK_OPERATOR");

    public Role {
        Objects.requireNonNull(name, "Role name cannot be null");
    }
}
