package io.pillopl.acceptance;

import io.pillopl.config.SystemPropertyKey;
import io.pillopl.config.SystemPropertyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The lever kept in SYSTEM_PROPERTY, changed in the console (Administration, system properties) without a restart:
 * <ul>
 *     <li>{@code AcceptanceAnswer} = {@code legacy} | {@code party}; no row or an empty value → the start-up switch
 *     ({@code acceptance.model}); any other value → {@code legacy}, logged as an error;</li>
 *     <li>{@code AcceptanceCompare} = {@code true} | {@code false}; anything else → {@code false}.</li>
 * </ul>
 * Read through the generic getters of {@link SystemPropertyService} (its in-memory cache, reloaded on every change
 * made in the console).
 */
public class SystemPropertyAcceptanceLever implements AcceptanceLever {

    private static final Logger LOG = LoggerFactory.getLogger(SystemPropertyAcceptanceLever.class);

    private final SystemPropertyService systemProperties;

    private final Model startUpModel;

    public SystemPropertyAcceptanceLever(SystemPropertyService systemProperties, Model startUpModel) {
        this.systemProperties = systemProperties;
        this.startUpModel = startUpModel;
    }

    @Override
    public Position position() {
        return new Position(answering(), systemProperties.getPropertyBoolean(SystemPropertyKey.AcceptanceCompare, false));
    }

    private Model answering() {
        String value = systemProperties.getProperty(SystemPropertyKey.AcceptanceAnswer, null);
        if (value == null || value.isBlank()) {
            return startUpModel;
        }
        return Model.named(value).orElseGet(() -> {
            LOG.error("Can't read SystemProperty {}, value={}, answering with {}",
                    SystemPropertyKey.AcceptanceAnswer, value, Model.LEGACY.value());
            return Model.LEGACY;
        });
    }
}
