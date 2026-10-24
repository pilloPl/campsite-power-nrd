package io.pillopl.webservice.console.acceptance;

import io.pillopl.webservice.console.common.WebServiceFault;
import io.pillopl.webservice.console.common.WsErrorCode;

/**
 * A call of the AcceptanceLeverWebService failed.
 */
public class AcceptanceLeverWebServiceFault extends WebServiceFault {

    public AcceptanceLeverWebServiceFault(String message, WsErrorCode errorCode) {
        super(message, errorCode);
    }
}
