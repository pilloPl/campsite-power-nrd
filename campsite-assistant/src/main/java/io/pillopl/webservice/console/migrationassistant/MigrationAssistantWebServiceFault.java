package io.pillopl.webservice.console.migrationassistant;

import io.pillopl.webservice.console.common.WebServiceFault;
import io.pillopl.webservice.console.common.WsErrorCode;

/**
 * A call of the MigrationAssistantWebService failed or was refused (unknown team, budget spent, no key).
 */
public class MigrationAssistantWebServiceFault extends WebServiceFault {

    public MigrationAssistantWebServiceFault(String message, WsErrorCode errorCode) {
        super(message, errorCode);
    }
}
