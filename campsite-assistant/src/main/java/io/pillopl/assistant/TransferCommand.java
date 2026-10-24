package io.pillopl.assistant;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * One command of the world of the new model ({@code AcceptanceWorld}) the assistant proposes for legacy rows,
 * with the decision of the migration that allows it and the legacy rows it comes from.
 *
 * @param op               region | campsite | campsiteIn | campsiteAndRegion | memberOfRegion | pedestal | issuer |
 *                         issuerWithin | issuerWithinTheNetwork | agreementWithCampsite | agreementWithRegion | guestCard |
 *                         networkCard | cardWithoutHolder | staffCard
 * @param houseCardNumber  for staff cards: the number of the staff card (the legacy house card id); the staff card is
 *                         assigned to the place {@code name} (campsite or region) and has no UID
 * @param decision         id of the decision in the migration folder that covers the rows (e.g. D04)
 * @param source           the legacy rows (table and id), e.g. {@code group_associatedgroup 600000733→600000244}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransferCommand(String op, String name, String region, String campsite, String organization,
                              String issuer, String code, String uid, Long houseCardNumber, String decision,
                              String source) {

    public static final List<String> OPS = List.of("region", "campsite", "campsiteIn", "campsiteAndRegion",
            "memberOfRegion", "pedestal", "issuer", "issuerWithin", "issuerWithinTheNetwork", "agreementWithCampsite",
            "agreementWithRegion", "guestCard", "networkCard", "cardWithoutHolder", "staffCard");

    /**
     * The command as the world reads it, e.g. {@code campsiteIn("KAMP LAZISE", "IT SARDEGNA")}.
     */
    public String shown() {
        return switch (op == null ? "" : op) {
            case "region", "campsite", "campsiteAndRegion", "issuer", "issuerWithinTheNetwork" -> op + "(" + q(name) + ")";
            case "memberOfRegion" -> op + "(" + q(name) + ", " + q(region) + ")";
            case "campsiteIn" -> op + "(" + q(name) + ", " + q(region) + ")";
            case "pedestal" -> op + "(" + q(code) + ", " + q(campsite) + ")";
            case "issuerWithin" -> op + "(" + q(name) + ", " + q(organization) + ")";
            case "agreementWithCampsite" -> op + "(" + q(issuer) + ", " + q(campsite) + ")";
            case "agreementWithRegion" -> op + "(" + q(issuer) + ", " + q(region) + ")";
            case "guestCard" -> op + "(" + q(uid) + ", " + q(issuer) + ")";
            case "networkCard", "cardWithoutHolder" -> op + "(" + q(uid) + ")";
            case "staffCard" -> op + "(" + houseCardNumber + ", " + q(name) + ")";
            default -> String.valueOf(op);
        };
    }

    private static String q(String value) {
        return value == null ? "?" : "\"" + value + "\"";
    }
}
