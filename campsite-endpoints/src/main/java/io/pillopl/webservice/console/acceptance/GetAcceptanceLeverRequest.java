package io.pillopl.webservice.console.acceptance;

import java.io.Serializable;

/**
 * The lever and the reconciliation; {@code recent} = how many last lines of today's files of differences and of
 * unknowns to answer (default 20).
 */
public record GetAcceptanceLeverRequest(Integer recent) implements Serializable {
}
