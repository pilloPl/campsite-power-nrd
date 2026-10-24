package io.pillopl.webservice.console.acceptance;

import io.pillopl.webservice.console.common.AbstractWebService;
import io.pillopl.webservice.console.common.WebServicePaths;
import io.pillopl.webservice.console.common.WsErrorCode;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Web service of the card acceptance lever screen: where the lever stands and what the reconciliation found. The
 * lever is moved through the system properties ({@code /api/console/administration/setSystemProperty} with
 * {@code AcceptanceAnswer} and {@code AcceptanceCompare}), so a move is audited like any other configuration change.
 */
@RestController
@RequestMapping(AcceptanceLeverWebService.PATH)
public class AcceptanceLeverWebService extends AbstractWebService<AcceptanceLeverView, AcceptanceLeverWebServiceFault> {

    public static final String PATH = WebServicePaths.CONSOLE + "/acceptanceLever";

    public AcceptanceLeverWebService(AcceptanceLeverView view) {
        super(view);
    }

    @PostMapping("/getAcceptanceLever")
    public GetAcceptanceLeverResponse getAcceptanceLever(@RequestBody GetAcceptanceLeverRequest request)
            throws AcceptanceLeverWebServiceFault {
        return invoke("getAcceptanceLever", () -> new GetAcceptanceLeverResponse(
                getBean().lever(caller(), request.recent())));
    }

    @Override
    protected AcceptanceLeverWebServiceFault createFault(String message, WsErrorCode errorCode) {
        return new AcceptanceLeverWebServiceFault(message, errorCode);
    }
}
