package io.pillopl.assistant;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One conversation with the assistant: the messages in the OpenAI format (without the system prompt, which is
 * rebuilt for every call), the events shown in the console, the proposals waiting for a human and the explicit
 * "cannot map" answers. Belongs to one team.
 */
class AssistantSession {

    enum Status { IDLE, RUNNING, ERROR }

    record Event(String id, Instant at, String kind, String text, Map<String, Object> data) {
    }

    /**
     * @param status PROPOSED | APPLIED | REJECTED
     */
    record Proposal(String id, String title, String summary, List<TransferCommand> commands, Map<String, Object> preview,
                    Instant at, String status, Object result) {

        Proposal with(String newStatus, Object newResult) {
            return new Proposal(id, title, summary, commands, preview, at, newStatus, newResult);
        }
    }

    record CannotMap(String id, Instant at, String title, String fact, String source, String missing, String toDecide) {
    }

    record NoTransfer(String id, Instant at, String title, String decision, String source, String reason) {
    }

    final String id = UUID.randomUUID().toString();
    final Instant createdAt = Instant.now();
    final TeamBudget.Team team;
    final String title;
    final String model;
    volatile Status status = Status.IDLE;
    String error;
    final List<Map<String, Object>> messages = new ArrayList<>();
    final List<Event> events = new ArrayList<>();
    final List<Proposal> proposals = new ArrayList<>();
    final List<CannotMap> cannotMap = new ArrayList<>();
    final List<NoTransfer> noTransfer = new ArrayList<>();
    final List<String> pendingNotes = new ArrayList<>();
    int modelCalls;
    int promptTokens;
    int completionTokens;
    double costUsd;

    AssistantSession(TeamBudget.Team team, String title, String model) {
        this.team = team;
        this.title = title;
        this.model = model;
    }

    void event(String kind, String text, Map<String, Object> data) {
        events.add(new Event(UUID.randomUUID().toString(), Instant.now(), kind, text, data != null ? data : Map.of()));
    }
}
