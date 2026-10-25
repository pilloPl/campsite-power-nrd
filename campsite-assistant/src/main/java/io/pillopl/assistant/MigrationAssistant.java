package io.pillopl.assistant;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pillopl.acceptance.AcceptanceLever;
import io.pillopl.acceptance.AcceptanceReconciliation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The migration assistant: a conversation with a model through OpenRouter, run in the background as a tool-calling
 * loop. Every call gets the full context again (system prompt rebuilt with the live state). Sessions live in memory
 * and belong to a team; every call is counted against the daily budget of the team. The model proposes, a human
 * applies (or rejects) and the model learns about it with the next message.
 */
public class MigrationAssistant {

    private static final Logger LOG = LoggerFactory.getLogger(MigrationAssistant.class);
    static final int MAX_STEPS = 16;
    private static final int MAX_TOKENS = 8000;
    private static final int RATE_LIMIT_RETRIES = 6;
    private static final int RECENT_APPLIED = 5;

    private final ChatEngine engine;
    private final AssistantTools tools;
    private final MigrationKnowledge knowledge;
    private final TeamBudget budget;
    private final PartyView partyView;
    private final Transfers transfers;
    private final AcceptanceReconciliation reconciliation;
    private final AcceptanceLever lever;
    private final AcceptancePlaces places;
    private final io.pillopl.party.PartyConfiguration live;
    private final String apiKey;
    private final String configuredModel;
    private final double turnBudgetUsd;
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, AssistantSession> sessions = new ConcurrentHashMap<>();
    private final List<String> recentlyApplied = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private volatile String resolvedModel;

    MigrationAssistant(ChatEngine engine, AssistantTools tools, MigrationKnowledge knowledge, TeamBudget budget,
                       PartyView partyView, Transfers transfers, AcceptanceReconciliation reconciliation,
                       AcceptanceLever lever, AcceptancePlaces places, io.pillopl.party.PartyConfiguration live,
                       String apiKey, String configuredModel, double turnBudgetUsd) {
        this.turnBudgetUsd = turnBudgetUsd;
        this.places = places;
        this.live = live;
        this.engine = engine;
        this.tools = tools;
        this.knowledge = knowledge;
        this.budget = budget;
        this.partyView = partyView;
        this.transfers = transfers;
        this.reconciliation = reconciliation;
        this.lever = lever;
        this.apiKey = cleanKey(apiKey);
        this.configuredModel = configuredModel == null ? "" : configuredModel.trim();
        if (this.apiKey == null && engine.needsKey()) {
            LOG.warn("Migration assistant: brak OPENROUTER_API_KEY, asystent odmówi rozmowy");
        } else if (this.apiKey != null) {
            String key = this.apiKey;
            Thread.ofVirtual().start(() -> {
                String check = engine.checkKey(key);
                if (check != null) {
                    LOG.info("Migration assistant: OpenRouter {}", check);
                }
            });
        }
    }

    /**
     * Sam klucz z wklejonej wartości: przy kopiowaniu z terminala do panelu trafia znak zachęty i twarda spacja
     * ({@code ❯\u00a0sk-or-v1-…}), których {@code trim()} nie zdejmuje, a OpenRouter odpowiada wtedy 401.
     */
    static String cleanKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return null;
        }
        var key = java.util.regex.Pattern.compile("sk-or-[A-Za-z0-9-]+").matcher(apiKey);
        return key.find() ? key.group() : apiKey.strip();
    }

    // ------------------------------------------------------------------ configuration

    public Map<String, Object> config(String teamCode) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("engine", engine.name());
        config.put("hasKey", apiKey != null || !engine.needsKey());
        config.put("model", apiKey == null && engine.needsKey() ? configuredModel : model());
        config.put("teamMode", !budget.localMode());
        config.put("dailyBudgetUsd", budget.dailyBudgetUsd());
        config.put("migrationFolder", List.copyOf(knowledge.folder().keySet()));
        config.put("entries", knowledge.entries().size());
        if (teamCode != null && !teamCode.isBlank() || budget.localMode()) {
            try {
                TeamBudget.Team team = budget.team(teamCode);
                config.put("team", team.name());
                config.put("spentUsd", round(budget.spentToday(team)));
            } catch (AssistantRefused unknown) {
                config.put("teamError", unknown.getMessage());
            }
        }
        return config;
    }

    String model() {
        if (!configuredModel.isBlank()) {
            return configuredModel;
        }
        if (!engine.needsKey()) {
            return ClaudeCodeEngine.DEFAULT_MODEL;
        }
        if (resolvedModel == null) {
            resolvedModel = engine.models().stream()
                    .filter(m -> m.tools() && m.id().startsWith("anthropic/claude-opus") && !m.id().contains(":"))
                    .max(Comparator.comparingLong(OpenRouterClient.ModelInfo::created)
                            .thenComparing(OpenRouterClient.ModelInfo::id))
                    .map(OpenRouterClient.ModelInfo::id)
                    .orElseThrow(() -> new AssistantRefused("Nie znalazłem modelu Claude Opus z narzędziami na OpenRouter; "
                            + "ustaw APP_ASSISTANT_MODEL"));
        }
        return resolvedModel;
    }

    // ------------------------------------------------------------------ sessions

    public List<Map<String, Object>> sessions(String teamCode) {
        TeamBudget.Team team = budget.team(teamCode);
        return sessions.values().stream()
                .filter(s -> s.team.code().equals(team.code()))
                .sorted(Comparator.comparing((AssistantSession s) -> s.createdAt).reversed())
                .map(s -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", s.id);
                    row.put("title", s.title);
                    row.put("status", s.status.name());
                    row.put("createdAt", s.createdAt.toString());
                    row.put("proposals", s.proposals.size());
                    row.put("costUsd", round(s.costUsd));
                    return row;
                }).toList();
    }

    public Map<String, Object> start(String teamCode, String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Napisz, co przenosimy (np. wklej przypadek z legacy)");
        }
        TeamBudget.Team team = admit(teamCode);
        AssistantSession s = new AssistantSession(team, MigrationKnowledge.abbreviate(message.strip().replaceAll("\\s+", " "), 70),
                model());
        sessions.put(s.id, s);
        return message(teamCode, s.id, message);
    }

    public Map<String, Object> message(String teamCode, String id, String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Pusta wiadomość");
        }
        TeamBudget.Team team = admit(teamCode);
        AssistantSession s = get(team, id);
        synchronized (s) {
            if (s.status == AssistantSession.Status.RUNNING) {
                throw new AssistantRefused("Asystent jeszcze pracuje - poczekaj na odpowiedź");
            }
            s.messages.add(Map.of("role", "user", "content", text));
            s.event("user", text, null);
            s.status = AssistantSession.Status.RUNNING;
            s.error = null;
        }
        executor.submit(() -> loop(s));
        return view(s);
    }

    public Map<String, Object> session(String teamCode, String id) {
        return view(get(budget.team(teamCode), id));
    }

    public Map<String, Object> applyProposal(String teamCode, String id, String proposalId) {
        AssistantSession s = get(budget.team(teamCode), id);
        synchronized (s) {
            int index = proposalIndex(s, proposalId);
            AssistantSession.Proposal p = s.proposals.get(index);
            if (!"PROPOSED".equals(p.status())) {
                throw new AssistantRefused("Propozycja jest już rozpatrzona (" + p.status() + ")");
            }
            PartyMigration.Outcome outcome = transfers.apply(p.commands());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("wgrane", outcome.applied());
            result.put("juzBylo", outcome.skipped());
            result.put("podmioty", outcome.touched());
            s.proposals.set(index, p.with("APPLIED", result));
            s.event("applied", "Wgrano: " + p.title(), Map.of("proposalId", p.id(), "parties", List.copyOf(outcome.touched())));
            note(s, "[konsola] Człowiek wgrał propozycję „" + p.title() + "”: " + outcome.applied().size()
                    + " poleceń wykonanych, " + outcome.skipped().size() + " już było. Wgrane: "
                    + String.join("; ", outcome.applied()));
            recentlyApplied.add(0, Instant.now() + " " + s.team.name() + ": " + p.title() + " ("
                    + outcome.applied().size() + " poleceń)");
            while (recentlyApplied.size() > RECENT_APPLIED) {
                recentlyApplied.remove(recentlyApplied.size() - 1);
            }
        }
        return view(s);
    }

    public Map<String, Object> rejectProposal(String teamCode, String id, String proposalId, String reason) {
        AssistantSession s = get(budget.team(teamCode), id);
        synchronized (s) {
            int index = proposalIndex(s, proposalId);
            AssistantSession.Proposal p = s.proposals.get(index);
            if (!"PROPOSED".equals(p.status())) {
                throw new AssistantRefused("Propozycja jest już rozpatrzona (" + p.status() + ")");
            }
            s.proposals.set(index, p.with("REJECTED", reason));
            s.event("rejected", "Odrzucono: " + p.title() + (reason != null && !reason.isBlank() ? " - " + reason : ""),
                    Map.of("proposalId", p.id()));
            note(s, "[konsola] Człowiek odrzucił propozycję „" + p.title() + "”"
                    + (reason != null && !reason.isBlank() ? ": " + reason : ""));
        }
        return view(s);
    }

    /**
     * The re-wired places on both models for given inputs, without the model (for the console and checks after an apply).
     */
    public List<Map<String, Object>> askPlaces(List<AcceptancePlaces.Input> inputs) {
        if (inputs == null || inputs.isEmpty() || inputs.size() > 100) {
            throw new IllegalArgumentException("Podaj od 1 do 100 pytań");
        }
        return places.compare(inputs, live);
    }

    public List<Map<String, Object>> parties(String idOrName) {
        return partyView.cards(idOrName);
    }

    /**
     * A note for the model about what the human did; it follows the last finished answer so the order of tool
     * calls and their results is never broken.
     */
    private void note(AssistantSession s, String text) {
        if (s.status == AssistantSession.Status.RUNNING) {
            s.pendingNotes.add(text);
        } else {
            s.messages.add(Map.of("role", "user", "content", text));
        }
    }

    private TeamBudget.Team admit(String teamCode) {
        if (apiKey == null && engine.needsKey()) {
            throw new AssistantRefused("Brak klucza OpenRouter: uruchom aplikację ze zmienną OPENROUTER_API_KEY");
        }
        return budget.admit(teamCode);
    }

    // ------------------------------------------------------------------ the loop

    @SuppressWarnings("unchecked")
    private void loop(AssistantSession s) {
        double costAtStart = s.costUsd;
        try {
            for (int step = 0; step < MAX_STEPS; step++) {
                if (s.costUsd - costAtStart >= turnBudgetUsd) {
                    finish(s, "info", String.format(Locale.ROOT, "Ta odpowiedź kosztowała już %.2f $ (limit na jedną "
                            + "wiadomość %.2f $) - zatrzymane. Napisz „dalej”, żeby kontynuować, albo zawęź pytanie.",
                            s.costUsd - costAtStart, turnBudgetUsd));
                    return;
                }
                if (budget.overBudget(s.team)) {
                    finish(s, "budget", String.format(Locale.ROOT, "Zatrzymane: zespół „%s” wykorzystał dzienny budżet "
                            + "asystenta (%.2f $).", s.team.name(), budget.dailyBudgetUsd()));
                    return;
                }
                List<Map<String, Object>> messages = new ArrayList<>();
                messages.add(systemMessage());
                synchronized (s) {
                    messages.addAll(s.messages);
                }
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("model", s.model);
                body.put("messages", messages);
                body.put("tools", tools.definitions());
                body.put("tool_choice", "auto");
                body.put("max_tokens", MAX_TOKENS);
                body.put("usage", Map.of("include", true));
                Map<String, Object> response = chatWithRetry(s, body);
                if (response.get("error") != null) {
                    throw new IllegalStateException("OpenRouter: " + response.get("error"));
                }
                Map<String, Object> usage = (Map<String, Object>) response.getOrDefault("usage", Map.of());
                double cost = cost(usage, s.model);
                budget.record(s.team, cost);
                List<Map<String, Object>> choices = (List<Map<String, Object>>) response.getOrDefault("choices", List.of());
                if (choices.isEmpty()) {
                    throw new IllegalStateException("Pusta odpowiedź modelu");
                }
                Map<String, Object> message = (Map<String, Object>) choices.getFirst().get("message");
                boolean truncated = "length".equals(choices.getFirst().get("finish_reason"));
                List<Map<String, Object>> toolCalls = message.get("tool_calls") instanceof List<?> l
                        ? (List<Map<String, Object>>) l : List.of();
                String content = message.get("content") instanceof String c ? c : null;
                synchronized (s) {
                    s.modelCalls++;
                    s.promptTokens += usage.get("prompt_tokens") instanceof Number n ? n.intValue() : 0;
                    s.completionTokens += usage.get("completion_tokens") instanceof Number n ? n.intValue() : 0;
                    s.costUsd += cost;
                    Map<String, Object> assistant = new LinkedHashMap<>();
                    assistant.put("role", "assistant");
                    assistant.put("content", content != null ? content : "");
                    if (!toolCalls.isEmpty()) {
                        assistant.put("tool_calls", toolCalls);
                    }
                    s.messages.add(assistant);
                    if (content != null && !content.isBlank()) {
                        s.event("assistant", content, null);
                    }
                }
                if (toolCalls.isEmpty()) {
                    finish(s, null, null);
                    return;
                }
                for (Map<String, Object> call : toolCalls) {
                    String callId = String.valueOf(call.get("id"));
                    Map<String, Object> function = (Map<String, Object>) call.get("function");
                    String name = String.valueOf(function.get("name"));
                    Map<String, Object> args;
                    try {
                        Object raw = function.get("arguments");
                        args = raw instanceof String str && !str.isBlank()
                                ? json.readValue(str, new TypeReference<Map<String, Object>>() {
                                })
                                : raw instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
                    } catch (Exception e) {
                        String why = truncated
                                ? "Argumenty ucięte: odpowiedź przekroczyła limit długości. Podziel plan na mniejsze propozycje "
                                + "(najwyżej " + Transfers.MAX_COMMANDS + " poleceń, karty jako próbka) i wyślij je po kolei."
                                : "Niepoprawny JSON argumentów - wyślij poprawny.";
                        synchronized (s) {
                            s.messages.add(toolMessage(callId, "{\"error\": " + json.writeValueAsString(why) + "}"));
                            s.event("tool-error", name, Map.of("error", why));
                        }
                        continue;
                    }
                    synchronized (s) {
                        s.event("tool", name, Map.of("args", MigrationKnowledge.abbreviate(json.writeValueAsString(args), 1500)));
                    }
                    String result = tools.execute(s, name, args);
                    synchronized (s) {
                        s.messages.add(toolMessage(callId, result));
                        s.event("tool-result", name, Map.of("result", MigrationKnowledge.abbreviate(result, 3000)));
                    }
                }
            }
            finish(s, "info", "Asystent wykonał " + MAX_STEPS + " kroków - napisz, czy kontynuować");
        } catch (Exception e) {
            LOG.warn("Migration assistant session {}: {}", s.id, e.getMessage());
            synchronized (s) {
                s.status = AssistantSession.Status.ERROR;
                s.error = e.getMessage();
                s.event("error", e.getMessage(), null);
                flushNotes(s);
            }
        }
    }

    /**
     * OpenRouter limits requests per minute per account (new accounts: 20 a minute for a model); a 429 waits and
     * tries again instead of ending the conversation.
     */
    private Map<String, Object> chatWithRetry(AssistantSession s, Map<String, Object> body) throws InterruptedException {
        for (int attempt = 1; ; attempt++) {
            try {
                return engine.chat(apiKey, body);
            } catch (OpenRouterClient.RateLimited e) {
                if (attempt >= RATE_LIMIT_RETRIES) {
                    throw new IllegalStateException("OpenRouter: limit zapytań na minutę wciąż przekroczony - spróbuj za chwilę");
                }
                long waitMillis = Math.min(60_000, Math.max(5_000, e.retryAfterMillis()));
                synchronized (s) {
                    s.event("info", "Limit zapytań OpenRouter na minutę - czekam " + waitMillis / 1000 + " s", null);
                }
                Thread.sleep(waitMillis);
            }
        }
    }

    private void finish(AssistantSession s, String kind, String text) {
        synchronized (s) {
            if (kind != null) {
                s.event(kind, text, null);
            }
            s.status = AssistantSession.Status.IDLE;
            flushNotes(s);
        }
    }

    private static void flushNotes(AssistantSession s) {
        s.pendingNotes.forEach(note -> s.messages.add(Map.of("role", "user", "content", note)));
        s.pendingNotes.clear();
    }

    /**
     * The full context, cached by the provider (the long part does not change between calls), then the live state.
     */
    private Map<String, Object> systemMessage() {
        List<Map<String, Object>> parts = List.of(
                Map.of("type", "text", "text", AssistantPrompt.context(knowledge), "cache_control", Map.of("type", "ephemeral")),
                Map.of("type", "text", "text", AssistantPrompt.liveState(liveState())));
        return Map.of("role", "system", "content", parts);
    }

    String liveState() {
        StringBuilder state = new StringBuilder();
        var position = lever.position();
        var summary = reconciliation.summary();
        state.append("- Wajcha: odpowiada model ").append(position.answering().value())
                .append(position.comparing() ? ", porównanie włączone" : ", bez porównania").append('\n');
        state.append("- Rekonsyliacja od startu aplikacji: zgodne ").append(summary.agreed()).append(", różne ")
                .append(summary.different()).append(", nie znam ").append(summary.unknown()).append('\n');
        try {
            state.append("- Nowy model zna teraz: ").append(json.writeValueAsString(partyView.counts())).append('\n');
        } catch (Exception e) {
            state.append("- Nowy model: liczby niedostępne\n");
        }
        state.append("- Ostatnie wgrania: ").append(recentlyApplied.isEmpty() ? "brak" : String.join(" | ", recentlyApplied))
                .append('\n');
        state.append("- Dziś: ").append(java.time.LocalDate.now());
        return state.toString();
    }

    private double cost(Map<String, Object> usage, String model) {
        if (usage.get("cost") instanceof Number n) {
            return n.doubleValue();
        }
        try {
            double prompt = usage.get("prompt_tokens") instanceof Number n ? n.doubleValue() : 0;
            double completion = usage.get("completion_tokens") instanceof Number n ? n.doubleValue() : 0;
            return engine.models().stream().filter(m -> m.id().equals(model)).findFirst()
                    .map(m -> prompt * m.promptPrice() + completion * m.completionPrice()).orElse(0.0);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ views

    private Map<String, Object> view(AssistantSession s) {
        synchronized (s) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("id", s.id);
            view.put("title", s.title);
            view.put("team", s.team.name());
            view.put("model", s.model);
            view.put("status", s.status.name());
            view.put("error", s.error);
            view.put("events", List.copyOf(s.events));
            view.put("proposals", s.proposals.stream().map(p -> {
                Map<String, Object> pv = new LinkedHashMap<>();
                pv.put("id", p.id());
                pv.put("title", p.title());
                pv.put("summary", p.summary());
                pv.put("status", p.status());
                pv.put("preview", p.preview());
                pv.put("result", p.result());
                pv.put("at", p.at().toString());
                return pv;
            }).toList());
            view.put("cannotMap", List.copyOf(s.cannotMap));
            view.put("noTransfer", List.copyOf(s.noTransfer));
            Map<String, Object> usage = new LinkedHashMap<>();
            usage.put("modelCalls", s.modelCalls);
            usage.put("promptTokens", s.promptTokens);
            usage.put("completionTokens", s.completionTokens);
            usage.put("costUsd", round(s.costUsd));
            usage.put("teamSpentTodayUsd", round(budget.spentToday(s.team)));
            usage.put("dailyBudgetUsd", budget.dailyBudgetUsd());
            view.put("usage", usage);
            return view;
        }
    }

    private AssistantSession get(TeamBudget.Team team, String id) {
        AssistantSession s = id == null ? null : sessions.get(id);
        if (s == null || !s.team.code().equals(team.code())) {
            throw new IllegalArgumentException("Nie ma rozmowy " + id + " w tym zespole");
        }
        return s;
    }

    private static int proposalIndex(AssistantSession s, String proposalId) {
        for (int i = 0; i < s.proposals.size(); i++) {
            if (s.proposals.get(i).id().equals(proposalId)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Nie ma propozycji " + proposalId);
    }

    private static Map<String, Object> toolMessage(String callId, String content) {
        return Map.of("role", "tool", "tool_call_id", callId, "content", content);
    }

    private static double round(double usd) {
        return Math.round(usd * 10_000) / 10_000.0;
    }
}
