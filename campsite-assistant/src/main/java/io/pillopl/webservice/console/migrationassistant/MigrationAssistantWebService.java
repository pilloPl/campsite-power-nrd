package io.pillopl.webservice.console.migrationassistant;

import io.pillopl.webservice.console.common.AbstractWebService;
import io.pillopl.webservice.console.common.WebServicePaths;
import io.pillopl.webservice.console.common.WsErrorCode;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * Web service of the migration assistant ("Asystent migracji" in the console). Every request carries the team code
 * ({@code team}; ignored in local mode). Conversations run in the background: {@code startSession} and
 * {@code sendMessage} answer at once, {@code getSession} shows the progress.
 */
@RestController
@RequestMapping(MigrationAssistantWebService.PATH)
public class MigrationAssistantWebService
        extends AbstractWebService<MigrationAssistantConsole, MigrationAssistantWebServiceFault> {

    public static final String PATH = WebServicePaths.CONSOLE + "/migrationAssistant";

    public MigrationAssistantWebService(MigrationAssistantConsole console) {
        super(console);
    }

    public record TeamRequest(String team) implements Serializable {
    }

    public record StartSessionRequest(String team, String message) implements Serializable {
    }

    public record SendMessageRequest(String team, String sessionId, String message) implements Serializable {
    }

    public record SessionRequest(String team, String sessionId) implements Serializable {
    }

    public record ProposalRequest(String team, String sessionId, String proposalId, String reason)
            implements Serializable {
    }

    public record PartyRequest(String team, String idOrName) implements Serializable {
    }

    public record AskPlacesRequest(String team, List<io.pillopl.assistant.AcceptancePlaces.Input> questions)
            implements Serializable {
    }

    public record AnswersResponse(List<Map<String, Object>> answers) implements Serializable {
    }

    public record ConfigResponse(Map<String, Object> config) implements Serializable {
    }

    public record SessionsResponse(List<Map<String, Object>> sessions) implements Serializable {
    }

    public record SessionResponse(Map<String, Object> session) implements Serializable {
    }

    public record PartiesResponse(List<Map<String, Object>> parties) implements Serializable {
    }

    @PostMapping("/getConfig")
    public ConfigResponse getConfig(@RequestBody TeamRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("getConfig", () -> new ConfigResponse(getBean().config(caller(), request.team())));
    }

    @PostMapping("/listSessions")
    public SessionsResponse listSessions(@RequestBody TeamRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("listSessions", () -> new SessionsResponse(getBean().sessions(caller(), request.team())));
    }

    @PostMapping("/startSession")
    public SessionResponse startSession(@RequestBody StartSessionRequest request)
            throws MigrationAssistantWebServiceFault {
        return invoke("startSession", () -> new SessionResponse(
                getBean().start(caller(), request.team(), request.message())));
    }

    @PostMapping("/sendMessage")
    public SessionResponse sendMessage(@RequestBody SendMessageRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("sendMessage", () -> new SessionResponse(
                getBean().message(caller(), request.team(), request.sessionId(), request.message())));
    }

    @PostMapping("/getSession")
    public SessionResponse getSession(@RequestBody SessionRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("getSession", () -> new SessionResponse(
                getBean().session(caller(), request.team(), request.sessionId())));
    }

    @PostMapping("/applyProposal")
    public SessionResponse applyProposal(@RequestBody ProposalRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("applyProposal", () -> new SessionResponse(
                getBean().apply(caller(), request.team(), request.sessionId(), request.proposalId())));
    }

    @PostMapping("/rejectProposal")
    public SessionResponse rejectProposal(@RequestBody ProposalRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("rejectProposal", () -> new SessionResponse(getBean().reject(caller(), request.team(),
                request.sessionId(), request.proposalId(), request.reason())));
    }

    @PostMapping("/askPlaces")
    public AnswersResponse askPlaces(@RequestBody AskPlacesRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("askPlaces", () -> new AnswersResponse(getBean().askPlaces(caller(), request.questions())));
    }

    @PostMapping("/getParty")
    public PartiesResponse getParty(@RequestBody PartyRequest request) throws MigrationAssistantWebServiceFault {
        return invoke("getParty", () -> new PartiesResponse(getBean().parties(caller(), request.idOrName())));
    }

    @Override
    protected MigrationAssistantWebServiceFault createFault(String message, WsErrorCode errorCode) {
        return new MigrationAssistantWebServiceFault(message, errorCode);
    }
}
