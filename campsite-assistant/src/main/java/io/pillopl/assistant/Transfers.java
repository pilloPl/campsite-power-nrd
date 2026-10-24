package io.pillopl.assistant;

import io.pillopl.party.PartyConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Transfers of legacy rows into the running Party model (the same {@link PartyConfiguration} the router's Party
 * adapter answers from). A plan is first checked against the migration folder (every command names a usable
 * decision) and tried on a copy of the model: what would be added, skipped, refused, and the answers of the
 * re-wired places before and after next to legacy. Applying runs the same commands on the live model, only when a
 * fresh try on a copy is still clean.
 */
public class Transfers {

    static final int MAX_PEDESTALS = 8;
    static final int MAX_CARDS = 6;
    static final int MAX_PAIRS = 24;
    static final int MAX_COMMANDS = 60;

    private final PartyConfiguration live;
    private final PartyMigration migration;
    private final AcceptancePlaces places;
    private final MigrationKnowledge knowledge;

    public Transfers(PartyConfiguration live, PartyMigration migration, AcceptancePlaces places,
                     MigrationKnowledge knowledge) {
        this.live = live;
        this.migration = migration;
        this.places = places;
        this.knowledge = knowledge;
    }

    /**
     * @param cards     UIDs to show in the preview (M1 with each pedestal, M4)
     * @param pedestals pedestal codes to show in the preview (M1, M2, M3)
     */
    public record Plan(String title, String summary, List<TransferCommand> commands, List<String> cards,
                       List<String> pedestals) {
    }

    public record Preview(boolean ready, List<String> decisionProblems, PartyMigration.Outcome outcome,
                          List<Map<String, Object>> answers, Map<String, Object> shown) {
    }

    public Preview preview(Plan plan) {
        List<TransferCommand> commands = plan.commands() == null ? List.of() : plan.commands();
        if (commands.size() > MAX_COMMANDS) {
            throw new IllegalArgumentException("Za dużo poleceń w jednej propozycji (" + commands.size() + ", najwyżej "
                    + MAX_COMMANDS + "): podziel plan na mniejsze propozycje, karty pokaż jako próbkę");
        }
        List<String> decisionProblems = decisionProblems(commands);
        PartyConfiguration before;
        PartyConfiguration after;
        PartyMigration.Outcome outcome;
        synchronized (live) {
            before = live.copy();
            after = live.copy();
            outcome = migration.apply(after, commands);
        }
        List<AcceptancePlaces.Input> inputs = inputs(plan, commands, after);
        List<Map<String, Object>> answers = places.beforeAfter(inputs, before, after);
        boolean ready = !commands.isEmpty() && decisionProblems.isEmpty() && outcome.clean()
                && !outcome.applied().isEmpty();
        Map<String, Object> shown = new LinkedHashMap<>();
        shown.put("gotowa", ready);
        if (commands.isEmpty()) {
            shown.put("uwaga", "Brak poleceń");
        } else if (outcome.applied().isEmpty() && outcome.clean() && decisionProblems.isEmpty()) {
            shown.put("uwaga", "Nowy model zna już wszystko z tego planu - nie ma czego wgrywać");
        }
        shown.put("problemyDecyzji", decisionProblems);
        shown.put("doWgrania", outcome.applied());
        shown.put("juzJest", outcome.skipped());
        shown.put("problemy", outcome.problems());
        shown.put("podmioty", outcome.touched());
        shown.put("polecenia", commands.stream().map(c -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("polecenie", c.shown());
            row.put("decyzja", c.decision());
            row.put("zrodlo", c.source());
            return row;
        }).toList());
        shown.put("skutek", answers);
        return new Preview(ready, decisionProblems, outcome, answers, shown);
    }

    /**
     * Runs the commands on the live model.
     *
     * @throws AssistantRefused when the model changed since the proposal so that a command would now be refused
     */
    public PartyMigration.Outcome apply(List<TransferCommand> commands) {
        synchronized (live) {
            PartyMigration.Outcome dry = migration.apply(live.copy(), commands);
            if (!dry.clean()) {
                throw new AssistantRefused("Nowy model zmienił się od propozycji i nie wszystko da się już wgrać: "
                        + String.join("; ", dry.problems()) + ". Poproś asystenta o nową propozycję.");
            }
            return migration.apply(live, commands);
        }
    }

    List<String> decisionProblems(List<TransferCommand> commands) {
        List<String> problems = new ArrayList<>();
        for (TransferCommand command : commands) {
            if (command.decision() == null || command.decision().isBlank()) {
                problems.add(command.shown() + ": brak id decyzji");
                continue;
            }
            var entry = knowledge.entry(command.decision());
            if (entry.isEmpty()) {
                problems.add(command.shown() + ": nie ma decyzji " + command.decision() + " w folderze migracji");
            } else if (!entry.get().usableDecision()) {
                problems.add(command.shown() + ": " + command.decision() + " nie jest przyjętą decyzją ("
                        + entry.get().kind() + ", status " + entry.get().status() + ")");
            }
            if (command.source() == null || command.source().isBlank()) {
                problems.add(command.shown() + ": brak źródła (tabela i id wiersza legacy)");
            }
        }
        return problems;
    }

    private static List<AcceptancePlaces.Input> inputs(Plan plan, List<TransferCommand> commands,
                                                       PartyConfiguration after) {
        Set<String> pedestals = new LinkedHashSet<>(plan.pedestals() == null ? List.of() : plan.pedestals());
        Set<String> cards = new LinkedHashSet<>(plan.cards() == null ? List.of() : plan.cards());
        for (TransferCommand c : commands) {
            if ("pedestal".equals(c.op()) && c.code() != null) {
                pedestals.add(c.code());
            }
            if (("guestCard".equals(c.op()) || "networkCard".equals(c.op())) && c.uid() != null) {
                cards.add(c.uid());
            }
        }
        for (TransferCommand c : commands) {
            String campsite = List.of("campsite", "campsiteIn", "campsiteAndRegion", "memberOfRegion", "staffCard")
                    .contains(c.op()) ? c.name() : c.campsite();
            if (campsite != null) {
                try {
                    PartyMigration.place(after, campsite)
                            .ifPresent(p -> after.pedestals().at(p.id()).stream().sorted().forEach(pedestals::add));
                } catch (RuntimeException ambiguous) {
                    // shown as a problem of the command already
                }
            }
        }
        List<String> somePedestals = pedestals.stream().limit(MAX_PEDESTALS).toList();
        List<String> someCards = cards.stream().limit(MAX_CARDS).toList();
        List<AcceptancePlaces.Input> inputs = new ArrayList<>();
        for (String card : someCards) {
            for (String pedestal : somePedestals) {
                if (inputs.size() < MAX_PAIRS) {
                    inputs.add(new AcceptancePlaces.Input("M1", card, pedestal));
                }
            }
        }
        for (String pedestal : somePedestals) {
            inputs.add(new AcceptancePlaces.Input("M2", null, pedestal));
            inputs.add(new AcceptancePlaces.Input("M3", null, pedestal));
        }
        for (String card : someCards) {
            inputs.add(new AcceptancePlaces.Input("M4", card, null));
        }
        return inputs;
    }
}
