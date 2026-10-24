package io.pillopl.webservice.console.migrationassistant;

import io.pillopl.assistant.MigrationAssistant;
import io.pillopl.user.PrincipalResolver;
import io.pillopl.user.UserrightName;
import io.pillopl.value.Username;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * The assistant for the console: every operation needs a logged-in user with CONFIG_EDIT (as the lever of card
 * acceptance it works next to); the team code goes with every call.
 */
@Component
public class MigrationAssistantConsole {

    private final PrincipalResolver principalResolver;
    private final MigrationAssistant assistant;

    public MigrationAssistantConsole(PrincipalResolver principalResolver, MigrationAssistant assistant) {
        this.principalResolver = principalResolver;
        this.assistant = assistant;
    }

    public Map<String, Object> config(Username caller, String team) {
        allowed(caller);
        return assistant.config(team);
    }

    public List<Map<String, Object>> sessions(Username caller, String team) {
        allowed(caller);
        return assistant.sessions(team);
    }

    public Map<String, Object> start(Username caller, String team, String message) {
        allowed(caller);
        return assistant.start(team, message);
    }

    public Map<String, Object> message(Username caller, String team, String sessionId, String message) {
        allowed(caller);
        return assistant.message(team, sessionId, message);
    }

    public Map<String, Object> session(Username caller, String team, String sessionId) {
        allowed(caller);
        return assistant.session(team, sessionId);
    }

    public Map<String, Object> apply(Username caller, String team, String sessionId, String proposalId) {
        allowed(caller);
        return assistant.applyProposal(team, sessionId, proposalId);
    }

    public Map<String, Object> reject(Username caller, String team, String sessionId, String proposalId, String reason) {
        allowed(caller);
        return assistant.rejectProposal(team, sessionId, proposalId, reason);
    }

    public List<Map<String, Object>> askPlaces(Username caller, List<io.pillopl.assistant.AcceptancePlaces.Input> questions) {
        allowed(caller);
        return assistant.askPlaces(questions);
    }

    public List<Map<String, Object>> parties(Username caller, String idOrName) {
        allowed(caller);
        return assistant.parties(idOrName);
    }

    private void allowed(Username caller) {
        principalResolver.resolve(caller, UserrightName.CONFIG_EDIT);
    }
}
