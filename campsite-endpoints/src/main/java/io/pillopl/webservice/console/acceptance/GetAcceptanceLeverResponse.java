package io.pillopl.webservice.console.acceptance;

import java.io.Serializable;

/**
 * Where the card acceptance lever stands and what the reconciliation found.
 */
public record GetAcceptanceLeverResponse(AcceptanceLeverDTO lever) implements Serializable {
}
