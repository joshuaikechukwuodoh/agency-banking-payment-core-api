package com.portfolio.agencybanking.switching.simulator;

import com.portfolio.agencybanking.iso8583.mapper.ResponseCodeMapper;
import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import com.portfolio.agencybanking.iso8583.service.Iso8583Service;
import com.portfolio.agencybanking.switching.adapter.PaymentSwitch;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SwitchSimulator implements PaymentSwitch {

    private static final String FINANCIAL_RESPONSE_MTI = "0210";
    private static final String REVERSAL_RESPONSE_MTI = "0430";

    private final Iso8583Service iso8583Service;
    private final ResponseCodeMapper responseCodeMapper;
    private final SwitchSimulationConfig simulationConfig;

    @Override
    public Iso8583Response sendFinancialRequest(Iso8583Request request) {
        iso8583Service.validateRequiredFields(request);
        return simulatedResponse(request, FINANCIAL_RESPONSE_MTI);
    }

    @Override
    public Iso8583Response balanceEnquiry(Iso8583Request request) {
        iso8583Service.validateRequiredFields(request);
        return simulatedResponse(request, FINANCIAL_RESPONSE_MTI);
    }

    @Override
    public Iso8583Response sendReversal(Iso8583Request request) {
        iso8583Service.validateRequiredFields(request);
        return simulatedResponse(request, REVERSAL_RESPONSE_MTI);
    }

    private Iso8583Response simulatedResponse(Iso8583Request request, String responseMti) {
        String responseCode = responseCodeForScenario(simulationConfig.getScenario());
        return new Iso8583Response(
                responseMti,
                request.stan(),
                request.rrn(),
                responseCode,
                responseCodeMapper.toMessage(responseCode)
        );
    }

    private String responseCodeForScenario(SimulationScenario scenario) {
        return switch (scenario) {
            case APPROVED -> "00";
            case INSUFFICIENT_FUNDS -> "51";
            case SWITCH_UNAVAILABLE -> "91";
            case SYSTEM_ERROR -> "96";
            case TIMEOUT -> throwTimeout();
        };
    }

    private String throwTimeout() {
        long timeoutDelayMillis = simulationConfig.getTimeoutDelayMillis();
        if (timeoutDelayMillis > 0) {
            try {
                Thread.sleep(timeoutDelayMillis);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new SwitchTimeoutException("Simulated switch timeout interrupted");
            }
        }

        throw new SwitchTimeoutException("Simulated switch timeout");
    }
}
