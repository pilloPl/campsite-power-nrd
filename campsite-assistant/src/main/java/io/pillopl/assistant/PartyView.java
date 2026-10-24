package io.pillopl.assistant;

import io.pillopl.party.Party;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.party.PartyId;
import io.pillopl.party.PartyRelationship;
import io.pillopl.party.Role;
import io.pillopl.party.Validity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * "Widok Party": what the new model knows about a party (roles, identifiers, relationships with validity, the
 * pedestals standing at a campsite) and how much it knows altogether.
 */
public class PartyView {

    private static final int MAX_RELATIONSHIPS = 80;

    private final PartyConfiguration model;

    public PartyView(PartyConfiguration model) {
        this.model = model;
    }

    public Map<String, Object> counts() {
        List<Party> parties = model.parties().all();
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("podmioty", parties.size());
        Map<String, Long> byRole = new LinkedHashMap<>();
        for (Role role : List.of(Role.ISSUER, Role.ACCEPTOR, Role.REGION, Role.CARDHOLDER, Role.STAFF_MEMBER)) {
            byRole.put(role.name(), parties.stream().filter(p -> p.plays(role)).count());
        }
        counts.put("wedlugRol", byRole);
        counts.put("relacjeObowiazujace", model.relationships().countHoldingNow());
        counts.put("slupki", model.pedestals().count());
        counts.put("kartyBezPosiadacza", model.cardsWithoutHolder().count());
        return counts;
    }

    public List<Map<String, Object>> search(String text, String role, int limit) {
        String needle = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        return model.parties().all().stream()
                .filter(p -> role == null || role.isBlank() || p.plays(new Role(role.trim().toUpperCase(Locale.ROOT))))
                .filter(p -> needle.isEmpty() || p.name().toLowerCase(Locale.ROOT).contains(needle)
                        || p.id().value().toString().equals(needle)
                        || p.identifiers().stream().anyMatch(i -> i.value().toLowerCase(Locale.ROOT).equals(needle)))
                .sorted(Comparator.comparing(Party::name))
                .limit(Math.max(1, Math.min(limit, 50)))
                .map(this::summary)
                .toList();
    }

    /**
     * The parties of the id (a UUID) or of the exact name.
     */
    public List<Map<String, Object>> cards(String idOrName) {
        if (idOrName == null || idOrName.isBlank()) {
            throw new IllegalArgumentException("Podaj id albo nazwę podmiotu");
        }
        String value = idOrName.trim();
        List<Party> found;
        try {
            found = model.parties().findBy(new PartyId(UUID.fromString(value))).stream().toList();
        } catch (IllegalArgumentException notUuid) {
            found = model.parties().all().stream().filter(p -> p.name().equals(value)).toList();
        }
        return found.stream().map(this::card).toList();
    }

    Map<String, Object> summary(Party party) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("id", party.id().value().toString());
        summary.put("nazwa", party.name());
        summary.put("typ", party.type().name());
        summary.put("role", party.roles().stream().map(Role::name).sorted().toList());
        return summary;
    }

    public Map<String, Object> card(Party party) {
        Map<String, Object> card = summary(party);
        card.put("identyfikatory", party.identifiers().stream()
                .map(i -> Map.of("typ", i.type(), "wartosc", i.value())).toList());
        List<Map<String, Object>> relationships = new ArrayList<>();
        List<PartyRelationship> all = model.relationships().ofParty(party.id());
        Instant now = Instant.now();
        for (PartyRelationship r : all.stream().limit(MAX_RELATIONSHIPS).toList()) {
            boolean outgoing = r.from().equals(party.id());
            PartyId otherId = outgoing ? r.to() : r.from();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", r.id().toString());
            row.put("relacja", r.name().name());
            row.put("kierunek", outgoing ? "do" : "od");
            row.put("drugaStrona", model.parties().findBy(otherId).map(this::summary)
                    .orElse(Map.of("id", otherId.value().toString())));
            row.put("od", shown(r.validity().validFrom()));
            row.put("do", r.validity().validTo().equals(Validity.ALWAYS.validTo()) ? null : shown(r.validity().validTo()));
            row.put("obowiazuje", r.holdsAt(now));
            relationships.add(row);
        }
        card.put("relacje", relationships);
        card.put("relacjiRazem", all.size());
        if (party.plays(Role.ACCEPTOR)) {
            card.put("slupki", model.pedestals().at(party.id()).stream().sorted().toList());
        }
        return card;
    }

    private static String shown(Instant instant) {
        return instant.equals(Instant.EPOCH) ? "zawsze" : instant.toString();
    }
}
