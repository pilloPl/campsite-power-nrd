package io.pillopl.webservice.console.acceptance;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.pillopl.acceptance.AcceptanceLever;
import io.pillopl.acceptance.AcceptanceLever.Position;
import io.pillopl.acceptance.AcceptanceReconciliation;
import io.pillopl.acceptance.AcceptanceReconciliation.Summary;
import io.pillopl.config.SystemPropertyKey;
import io.pillopl.config.SystemPropertyService;
import io.pillopl.user.PrincipalResolver;
import io.pillopl.user.UserrightName;
import io.pillopl.value.Username;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the card acceptance lever and the reconciliation for the console (right CONFIG_EDIT, as the system
 * properties the lever is kept in). Reads only: the lever is moved through the system properties.
 */
@Component
public class AcceptanceLeverView {

    static final int DEFAULT_RECENT = 20;

    static final int MAX_RECENT = 200;

    private static final TypeReference<LinkedHashMap<String, Object>> LINE = new TypeReference<>() {
    };

    private final PrincipalResolver principalResolver;

    private final SystemPropertyService systemProperties;

    private final AcceptanceLever lever;

    private final AcceptanceReconciliation reconciliation;

    private final String startUpModel;

    private final String reconciliationDirectory;

    private final ObjectMapper json = new ObjectMapper();

    public AcceptanceLeverView(PrincipalResolver principalResolver, SystemPropertyService systemProperties,
                               AcceptanceLever lever, AcceptanceReconciliation reconciliation,
                               @Value("${acceptance.model:legacy}") String startUpModel,
                               @Value("${acceptance.reconciliation.directory:${java.io.tmpdir}/campsite-acceptance}")
                               String reconciliationDirectory) {
        this.principalResolver = principalResolver;
        this.systemProperties = systemProperties;
        this.lever = lever;
        this.reconciliation = reconciliation;
        this.startUpModel = startUpModel;
        this.reconciliationDirectory = reconciliationDirectory;
    }

    public AcceptanceLeverDTO lever(Username caller, Integer recent) {
        principalResolver.resolve(caller, UserrightName.CONFIG_EDIT);
        int limit = recent == null || recent < 0 ? DEFAULT_RECENT : Math.min(recent, MAX_RECENT);
        Position position = lever.position();
        Summary summary = reconciliation.summary();
        return new AcceptanceLeverDTO(position.answering().value(), position.comparing(),
                SystemPropertyKey.AcceptanceAnswer.name(), stored(SystemPropertyKey.AcceptanceAnswer),
                SystemPropertyKey.AcceptanceCompare.name(), stored(SystemPropertyKey.AcceptanceCompare),
                startUpModel, summary.agreed(), summary.different(), summary.unknown(),
                reconciliationDirectory,
                newestFirst(reconciliation.recent(AcceptanceReconciliation.DIFFERENCES, limit)),
                newestFirst(reconciliation.recent(AcceptanceReconciliation.UNKNOWN, limit)));
    }

    private String stored(SystemPropertyKey key) {
        String value = systemProperties.getSystemProperties().get(key);
        return value == null || value.isBlank() ? null : value;
    }

    private List<Map<String, Object>> newestFirst(List<String> lines) {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (String line : lines) {
            entries.add(parsed(line));
        }
        Collections.reverse(entries);
        return entries;
    }

    private Map<String, Object> parsed(String line) {
        try {
            return json.readValue(line, LINE);
        } catch (JsonProcessingException e) {
            Map<String, Object> unreadable = new LinkedHashMap<>();
            unreadable.put("unreadable", line);
            return unreadable;
        }
    }
}
