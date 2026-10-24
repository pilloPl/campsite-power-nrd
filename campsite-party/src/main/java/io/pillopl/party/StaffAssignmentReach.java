package io.pillopl.party;

import java.util.HashSet;
import java.util.Set;

/**
 * Which assignments make a staff member a staff member of a campsite. Injected into {@link AcceptancePermissions};
 * the source of the hypothesis says only assignments to the campsite itself, today's behaviour is
 * {@link #campsiteAndItsRegion(PartyRelationships)}.
 */
@FunctionalInterface
public interface StaffAssignmentReach {

    /**
     * The parties (the campsite and possibly more) whose STAFF_ASSIGNMENT counts on the campsite.
     */
    Set<PartyId> assigningParties(PartyId campsite);

    /**
     * Today's behaviour: staff assigned to the region work on every campsite of the region.
     */
    static StaffAssignmentReach campsiteAndItsRegion(PartyRelationships relationships) {
        return campsite -> {
            Set<PartyId> assigning = new HashSet<>();
            assigning.add(campsite);
            relationships.from(campsite, RelationshipName.REGION_MEMBERSHIP)
                    .forEach(membership -> assigning.add(membership.to()));
            return assigning;
        };
    }
}
