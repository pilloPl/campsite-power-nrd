package io.pillopl.assistant;

import io.pillopl.acceptance.CardAcceptance;
import io.pillopl.party.AcceptancePermissions;
import io.pillopl.party.Answer;
import io.pillopl.party.PartyConfiguration;
import io.pillopl.value.CardRfid;
import io.pillopl.value.HouseCardId;
import io.pillopl.value.PedestalCode;
import org.springframework.transaction.support.TransactionOperations;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * The four re-wired places (M1–M4 of {@code specyfikacje/drzewo-grup/miejsca.md}) asked on both models for given
 * inputs: the legacy adapter (in a read-only transaction) and the Party model's permissions directly, so that "the
 * Party model does not know the card or the pedestal" shows as such and never as "no".
 */
public class AcceptancePlaces {

    static final String NOT_KNOWN = "nie znam";

    private static final int SHOWN = 15;

    private final CardAcceptance legacy;
    private final TransactionOperations readOnly;

    public AcceptancePlaces(CardAcceptance legacy, TransactionOperations readOnly) {
        this.legacy = legacy;
        this.readOnly = readOnly;
    }

    /**
     * @param place M1 (card, pedestal) | M2 (pedestal) | M3 (pedestal) | M4 (card)
     */
    public record Input(String place, String card, String pedestal) implements java.io.Serializable {

        String shown() {
            return switch (place) {
                case "M1" -> "M1 karta " + card + " na słupku " + pedestal;
                case "M2" -> "M2 wydawcy przyjmowani na słupku " + pedestal;
                case "M3" -> "M3 karty obsługi na słupku " + pedestal;
                case "M4" -> "M4 czy " + card + " to karta sieci";
                default -> place;
            };
        }
    }

    /**
     * Legacy against the Party model now.
     */
    public List<Map<String, Object>> compare(List<Input> inputs, PartyConfiguration party) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Input input : inputs) {
            Object fromLegacy = legacy(input);
            Object fromParty = party(input, party.acceptancePermissions());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("pytanie", input.shown());
            row.put("legacy", shown(fromLegacy));
            row.put("party", shown(fromParty));
            row.put("wynik", verdict(fromLegacy, fromParty));
            difference(fromLegacy, fromParty).ifPresent(d -> row.put("roznica", d));
            rows.add(row);
        }
        return rows;
    }

    /**
     * Legacy, the Party model before a transfer and the copy of the Party model after it.
     */
    public List<Map<String, Object>> beforeAfter(List<Input> inputs, PartyConfiguration before, PartyConfiguration after) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Input input : inputs) {
            Object fromLegacy = legacy(input);
            Object partyBefore = party(input, before.acceptancePermissions());
            Object partyAfter = party(input, after.acceptancePermissions());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("pytanie", input.shown());
            row.put("legacy", shown(fromLegacy));
            row.put("partyPrzed", shown(partyBefore));
            row.put("partyPo", shown(partyAfter));
            row.put("przed", verdict(fromLegacy, partyBefore));
            row.put("po", verdict(fromLegacy, partyAfter));
            difference(fromLegacy, partyAfter).ifPresent(d -> row.put("roznicaPo", d));
            rows.add(row);
        }
        return rows;
    }

    Object legacy(Input input) {
        try {
            return readOnly.execute(status -> (Object) switch (input.place()) {
                case "M1" -> legacy.isCardAcceptedAt(CardRfid.of(card(input)), PedestalCode.of(pedestal(input)));
                case "M2" -> texts(legacy.issuersAcceptedAt(PedestalCode.of(pedestal(input))).stream()
                        .map(Object::toString).toList());
                case "M3" -> texts(legacy.staffCardsAt(PedestalCode.of(pedestal(input))).stream()
                        .map(HouseCardId::value).toList());
                case "M4" -> legacy.isNetworkCard(CardRfid.of(card(input)));
                default -> throw new IllegalArgumentException("miejsce M1, M2, M3 albo M4");
            });
        } catch (RuntimeException e) {
            return new Failure(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    static Object party(Input input, AcceptancePermissions permissions) {
        try {
            Answer<?> answer = switch (input.place()) {
                case "M1" -> permissions.isCardAcceptedAt(card(input), pedestal(input));
                case "M2" -> permissions.issuersAcceptedAt(pedestal(input)).map(names -> texts(names));
                case "M3" -> permissions.houseCardNumbersAt(pedestal(input)).map(numbers -> texts(numbers));
                case "M4" -> permissions.isNetworkCard(card(input));
                default -> throw new IllegalArgumentException("miejsce M1, M2, M3 albo M4");
            };
            return switch (answer) {
                case Answer.Known<?> known -> known.value();
                case Answer.NotKnown<?> notKnown -> new NotKnown(notKnown.what());
            };
        } catch (RuntimeException e) {
            return new Failure(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    record NotKnown(String what) {
    }

    record Failure(String message) {
    }

    static String verdict(Object legacy, Object party) {
        if (party instanceof NotKnown) {
            return "NIE ZNAM";
        }
        return Objects.equals(legacy, party) ? "ZGODNE" : "RÓŻNE";
    }

    static Object shown(Object answer) {
        if (answer instanceof NotKnown notKnown) {
            return NOT_KNOWN + " (" + notKnown.what() + ")";
        }
        if (answer instanceof Failure failure) {
            return "błąd: " + failure.message();
        }
        if (answer instanceof Collection<?> values) {
            if (values.size() <= SHOWN) {
                return values;
            }
            return Map.of("liczba", values.size(), "pierwsze", values.stream().limit(SHOWN).toList());
        }
        return answer;
    }

    private static java.util.Optional<Map<String, Object>> difference(Object legacy, Object party) {
        if (legacy instanceof Collection<?> old && party instanceof Collection<?> fresh && !old.equals(fresh)) {
            List<?> onlyLegacy = old.stream().filter(v -> !fresh.contains(v)).toList();
            List<?> onlyParty = fresh.stream().filter(v -> !old.contains(v)).toList();
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("tylkoLegacy", onlyLegacy.size() <= SHOWN ? onlyLegacy
                    : Map.of("liczba", onlyLegacy.size(), "pierwsze", onlyLegacy.subList(0, SHOWN)));
            d.put("tylkoParty", onlyParty.size() <= SHOWN ? onlyParty
                    : Map.of("liczba", onlyParty.size(), "pierwsze", onlyParty.subList(0, SHOWN)));
            return java.util.Optional.of(d);
        }
        return java.util.Optional.empty();
    }

    private static TreeSet<String> texts(Collection<?> values) {
        TreeSet<String> texts = new TreeSet<>();
        values.forEach(value -> texts.add(String.valueOf(value)));
        return texts;
    }

    private static String card(Input input) {
        if (input.card() == null || input.card().isBlank()) {
            throw new IllegalArgumentException("brak karty (UID)");
        }
        return input.card();
    }

    private static String pedestal(Input input) {
        if (input.pedestal() == null || input.pedestal().isBlank()) {
            throw new IllegalArgumentException("brak kodu słupka");
        }
        return input.pedestal();
    }
}
