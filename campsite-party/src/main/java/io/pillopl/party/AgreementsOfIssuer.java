package io.pillopl.party;

import java.util.List;

/**
 * Which acceptance agreements count for an issuer that belongs to issuer organizations (ISSUER_MEMBERSHIP).
 * Injected into {@link AcceptancePermissions}; the source of the hypothesis says the agreements along the
 * membership add up, today's behaviour is {@link #ownReplaceInherited(PartyRelationships)}.
 */
@FunctionalInterface
public interface AgreementsOfIssuer {

    List<PartyRelationship> agreementsOf(PartyId issuer);

    /**
     * Today's behaviour: an issuer with own agreements has only those; an issuer without them takes over the
     * agreements of the first organization above it that has some.
     */
    static AgreementsOfIssuer ownReplaceInherited(PartyRelationships relationships) {
        return issuer -> {
            PartyId current = issuer;
            for (int step = 0; step < 64; step++) {
                List<PartyRelationship> own = relationships.from(current, RelationshipName.ACCEPTANCE_AGREEMENT);
                if (!own.isEmpty()) {
                    return own;
                }
                List<PartyRelationship> membership = relationships.from(current, RelationshipName.ISSUER_MEMBERSHIP);
                if (membership.isEmpty()) {
                    return List.of();
                }
                current = membership.getFirst().to();
            }
            throw new MembershipCycle(issuer);
        };
    }

    class MembershipCycle extends RuntimeException {

        MembershipCycle(PartyId issuer) {
            super("Issuer membership does not end in an organization: " + issuer);
        }
    }
}
