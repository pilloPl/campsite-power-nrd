package io.pillopl.assistant;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pillopl.party.PartyConfiguration;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The tools of the migration assistant: read legacy (sql), read the new model (party_search, party_card), ask the
 * re-wired places on both models (ask_places), read the migration folder (decisions), propose a transfer
 * (propose_transfer, applied by a human) and say explicitly what cannot be mapped (cannot_map).
 */
class AssistantTools {

    private static final int MAX_RESULT = 14_000;
    private static final int MAX_QUESTIONS = 30;

    private final ObjectMapper json = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final ReadOnlySql sql;
    private final PartyView partyView;
    private final AcceptancePlaces places;
    private final PartyConfiguration live;
    private final MigrationKnowledge knowledge;
    private final Transfers transfers;

    AssistantTools(ReadOnlySql sql, PartyView partyView, AcceptancePlaces places, PartyConfiguration live,
                   MigrationKnowledge knowledge, Transfers transfers) {
        this.sql = sql;
        this.partyView = partyView;
        this.places = places;
        this.live = live;
        this.knowledge = knowledge;
        this.transfers = transfers;
    }

    List<Map<String, Object>> definitions() {
        List<Map<String, Object>> tools = new ArrayList<>();
        tools.add(tool("sql", "Jedno zapytanie SELECT (albo WITH … SELECT) na tabelach legacy, tylko odczyt, najwyżej "
                        + ReadOnlySql.MAX_ROWS + " wierszy, limit czasu " + ReadOnlySql.TIMEOUT_SECONDS
                        + " s. Bez komentarzy i średników. Do liczenia używaj count(*).",
                props("query", str("Zapytanie SELECT")), List.of("query")));
        tools.add(tool("party_search", "Szukaj podmiotów w nowym modelu Party (w działającej aplikacji): po fragmencie "
                        + "nazwy, id albo wartości identyfikatora (UID karty, numer karty obsługi). Bez q - pierwsze podmioty.",
                props("q", str("tekst"), "role", str("ISSUER | ACCEPTOR | REGION | CARDHOLDER | STAFF_MEMBER | NETWORK_OPERATOR"),
                        "limit", Map.of("type", "integer")), List.of()));
        tools.add(tool("party_card", "Co nowy model wie o podmiocie: role, identyfikatory, relacje (z kim, jaka, kierunek, "
                        + "od kiedy do kiedy, czy obowiązuje), słupki kempingu. Po id albo dokładnej nazwie.",
                props("id", str("PartyId (UUID) albo dokładna nazwa")), List.of("id")));
        tools.add(tool("ask_places", "Zapytaj przepięte miejsca na OBU modelach (legacy i Party teraz) o podane wejścia: "
                        + "M1 czy karta działa na słupku (card, pedestal), M2 wydawcy przyjmowani na słupku (pedestal), "
                        + "M3 numery kart obsługi na słupku (pedestal), M4 czy karta jest kartą sieci (card). "
                        + "„nie znam” = nowy model nie zna karty albo słupka (to nie jest „nie”).",
                props("questions", Map.of("type", "array", "description", "Najwyżej " + MAX_QUESTIONS + " pytań",
                        "items", Map.of("type", "object", "properties", props(
                                "place", str("M1 | M2 | M3 | M4"), "card", str("UID karty (card_rfid)"),
                                "pedestal", str("kod słupka (pedestal.code)")), "required", List.of("place")))),
                List.of("questions")));
        tools.add(tool("decisions", "Szukaj w folderze migracji (decyzje, problemy): po id (np. D04, P01) albo słowach "
                        + "(wszystkie muszą wystąpić). Bez q - wszystkie wpisy.",
                props("q", str("id albo słowa")), List.of()));
        Map<String, Object> command = Map.of("type", "object", "properties", props(
                "op", str(String.join(" | ", TransferCommand.OPS)), "name", str("nazwa (region, campsite, campsiteIn, campsiteAndRegion, memberOfRegion: członek, staffCard: miejsce, issuer, issuerWithin, issuerWithinTheNetwork)"),
                "region", str("region"), "campsite", str("kemping"), "organization", str("wydawca nad jednostką (issuerWithin)"),
                "issuer", str("wydawca (umowy, guestCard)"), "code", str("kod słupka"), "uid", str("UID karty"),
                "houseCardNumber", Map.of("type", "integer", "description", "staffCard: numer karty obsługi = housecard.id (miejsce w name)"),
                "decision", str("id decyzji z folderu migracji, która pokrywa wiersze"),
                "source", str("wiersze legacy: tabela i id, np. tbl_group 600000244")), "required", List.of("op", "decision", "source"));
        tools.add(tool("propose_transfer", "Zaproponuj przeniesienie wierszy legacy do nowego modelu jako polecenia świata "
                        + "(kolejność ma znaczenie: najpierw region/kemping/wydawca, potem słupki, umowy, karty). Każde polecenie "
                        + "z id przyjętej decyzji i źródłem. Liczymy podgląd na kopii modelu: co wejdzie, co już jest, problemy "
                        + "i odpowiedzi M1–M4 przed/po obok legacy. Propozycja powstaje tylko, gdy nie ma problemów; "
                        + "wgrywa człowiek przyciskiem.",
                props("title", str("Krótki tytuł"), "summary", str("Co przenosisz i na mocy których decyzji"),
                        "commands", Map.of("type", "array", "items", command),
                        "cards", Map.of("type", "array", "items", str("UID"), "description", "Karty do podglądu (M1, M4)"),
                        "pedestals", Map.of("type", "array", "items", str("kod"), "description", "Słupki do podglądu (M1–M3)")),
                List.of("title", "commands")));
        tools.add(tool("skip_by_decision", "Przyjęta decyzja mówi, że tych wierszy NIE przenosimy (np. poza zakresem, skasowane, "
                        + "starszy duplikat). Odpowiedź „zgodnie z decyzją nie przenosimy” - inna niż cannot_map (tam decyzji brak). "
                        + "Podaj id przyjętej decyzji; pokazywane człowiekowi jako karta.",
                props("title", str("Krótki tytuł"), "decision", str("id przyjętej decyzji, np. D13"),
                        "source", str("Wiersze legacy: tabela i id"), "reason", str("Co mówi decyzja i co z tego wynika dla M1–M4")),
                List.of("title", "decision", "reason")));
        tools.add(tool("cannot_map", "Jawne „nie umiem zmapować”: fakt z legacy, którego nowy model nie wyrazi albo dla "
                        + "którego brakuje decyzji (lub problem w folderze jest otwarty). Pokazywane człowiekowi jako karta.",
                props("title", str("Krótki tytuł"), "fact", str("Jaki fakt z legacy (CO), np. „umowa wydawcy X tylko z sekcją A kempingu Y”"),
                        "source", str("Wiersze legacy: tabela i id"), "missing", str("Której decyzji brakuje / który problem jest otwarty / czego nowy model nie wyrazi"),
                        "toDecide", str("Co trzeba rozstrzygnąć (opcje i ich skutek dla M1–M4)")),
                List.of("title", "fact", "missing", "toDecide")));
        return tools;
    }

    String execute(AssistantSession session, String name, Map<String, Object> args) {
        try {
            Object result = switch (name) {
                case "sql" -> ReadOnlySql.asMap(sql.query(string(args, "query")));
                case "party_search" -> partyView.search(string(args, "q"), string(args, "role"),
                        args.get("limit") instanceof Number n ? n.intValue() : 20);
                case "party_card" -> {
                    List<Map<String, Object>> cards = partyView.cards(string(args, "id"));
                    yield cards.isEmpty() ? Map.of("wynik", "Nowy model nie zna takiego podmiotu") : cards;
                }
                case "ask_places" -> places.compare(questions(args), live);
                case "decisions" -> knowledge.search(string(args, "q")).stream()
                        .map(e -> Map.of("id", e.id(), "rodzaj", e.kind(), "plik", e.file(),
                                "wolnoPowolac", e.usableDecision(), "tresc", e.content().deepCopy()
                                        instanceof com.fasterxml.jackson.databind.node.ObjectNode o ? o.without(List.of("historia")) : e.content()))
                        .toList();
                case "propose_transfer" -> propose(session, args);
                case "cannot_map" -> cannotMap(session, args);
                case "skip_by_decision" -> skip(session, args);
                default -> throw new IllegalArgumentException("Nieznane narzędzie " + name);
            };
            String text = result instanceof String s ? s : json.writeValueAsString(result);
            return text.length() <= MAX_RESULT ? text : text.substring(0, MAX_RESULT) + "\n…[ucięte]";
        } catch (Exception e) {
            try {
                return "{\"error\": " + json.writeValueAsString(e.getMessage() == null ? e.getClass().getSimpleName()
                        : e.getMessage()) + "}";
            } catch (Exception ignored) {
                return "{\"error\": \"błąd narzędzia\"}";
            }
        }
    }

    private Object propose(AssistantSession session, Map<String, Object> args) {
        Transfers.Plan plan = json.convertValue(args, Transfers.Plan.class);
        Transfers.Preview preview = transfers.preview(plan);
        if (!preview.ready()) {
            Map<String, Object> refused = new LinkedHashMap<>();
            refused.put("propozycja", "NIE POWSTAŁA - popraw plan albo użyj cannot_map");
            refused.putAll(preview.shown());
            return refused;
        }
        String id = UUID.randomUUID().toString();
        String title = plan.title() == null || plan.title().isBlank() ? "Przeniesienie" : plan.title();
        synchronized (session) {
            session.proposals.add(new AssistantSession.Proposal(id, title, plan.summary(), plan.commands(),
                    preview.shown(), Instant.now(), "PROPOSED", null));
            session.event("proposal", title, Map.of("proposalId", id));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("proposalId", id);
        result.put("status", "Propozycja czeka na decyzję człowieka w konsoli (Wgraj / Odrzuć).");
        result.putAll(preview.shown());
        return result;
    }

    private Object cannotMap(AssistantSession session, Map<String, Object> args) {
        AssistantSession.CannotMap entry = new AssistantSession.CannotMap(UUID.randomUUID().toString(), Instant.now(),
                string(args, "title"), string(args, "fact"), string(args, "source"), string(args, "missing"),
                string(args, "toDecide"));
        synchronized (session) {
            session.cannotMap.add(entry);
            session.event("cannot_map", entry.title(), Map.of("cannotMapId", entry.id()));
        }
        return Map.of("zapisane", true, "status", "Człowiek widzi kartę „nie umiem zmapować”.");
    }

    private Object skip(AssistantSession session, Map<String, Object> args) {
        String decision = string(args, "decision");
        var entry = knowledge.entry(decision);
        if (entry.isEmpty() || !entry.get().usableDecision()) {
            throw new IllegalArgumentException(entry.isEmpty() ? "Nie ma decyzji " + decision + " w folderze migracji"
                    : decision + " nie jest przyjętą decyzją (status " + entry.get().status() + ") - nie wolno jej powołać");
        }
        AssistantSession.NoTransfer skip = new AssistantSession.NoTransfer(UUID.randomUUID().toString(), Instant.now(),
                string(args, "title"), entry.get().id(), string(args, "source"), string(args, "reason"));
        synchronized (session) {
            session.noTransfer.add(skip);
            session.event("skip", skip.title(), Map.of("noTransferId", skip.id(), "decision", skip.decision()));
        }
        return Map.of("zapisane", true, "status", "Człowiek widzi kartę „nie przenosimy (" + skip.decision() + ")”.");
    }

    @SuppressWarnings("unchecked")
    private List<AcceptancePlaces.Input> questions(Map<String, Object> args) {
        Object raw = args.get("questions");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalArgumentException("Podaj questions: [{place, card, pedestal}]");
        }
        if (list.size() > MAX_QUESTIONS) {
            throw new IllegalArgumentException("Najwyżej " + MAX_QUESTIONS + " pytań naraz");
        }
        return list.stream().map(q -> {
            Map<String, Object> m = (Map<String, Object>) q;
            return new AcceptancePlaces.Input(string(m, "place"), string(m, "card"), string(m, "pedestal"));
        }).toList();
    }

    private static Map<String, Object> tool(String name, String description, Map<String, Object> properties,
                                            List<String> required) {
        return Map.of("type", "function", "function", Map.of("name", name, "description", description,
                "parameters", Map.of("type", "object", "properties", properties, "required", required)));
    }

    private static Map<String, Object> props(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static Map<String, Object> str(String description) {
        return Map.of("type", "string", "description", description);
    }

    static String string(Map<String, Object> args, String key) {
        Object v = args.get(key);
        return v == null ? null : String.valueOf(v);
    }
}
