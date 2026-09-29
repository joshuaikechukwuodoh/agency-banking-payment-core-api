package com.portfolio.agencybanking.switching.simulator;

import com.portfolio.agencybanking.iso8583.mapper.ResponseCodeMapper;
import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import com.portfolio.agencybanking.iso8583.service.Iso8583Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SwitchSimulatorTest {

    private SwitchSimulationConfig simulationConfig;
    private SwitchSimulator switchSimulator;

    @BeforeEach
    void setUp() {
        ResponseCodeMapper responseCodeMapper = new ResponseCodeMapper();
        simulationConfig = new SwitchSimulationConfig();
        switchSimulator = new SwitchSimulator(
                new Iso8583Service(responseCodeMapper),
                responseCodeMapper,
                simulationConfig
        );
    }

    @Test
    void sendFinancialRequestReturnsApprovedResponseByDefault() {
        Iso8583Response response = switchSimulator.sendFinancialRequest(validRequest());

        assertThat(response.responseCode()).isEqualTo("00");
        assertThat(response.responseMessage()).isEqualTo("APPROVED");
    }

    @Test
    void sendFinancialRequestReturnsInsufficientFundsResponse() {
        simulationConfig.setScenario(SimulationScenario.INSUFFICIENT_FUNDS);

        Iso8583Response response = switchSimulator.sendFinancialRequest(validRequest());

        assertThat(response.responseCode()).isEqualTo("51");
        assertThat(response.responseMessage()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void sendFinancialRequestReturnsSwitchUnavailableResponse() {
        simulationConfig.setScenario(SimulationScenario.SWITCH_UNAVAILABLE);

        Iso8583Response response = switchSimulator.sendFinancialRequest(validRequest());

        assertThat(response.responseCode()).isEqualTo("91");
        assertThat(response.responseMessage()).isEqualTo("ISSUER_OR_SWITCH_INOPERATIVE");
    }

    @Test
    void sendFinancialRequestReturnsSystemErrorResponse() {
        simulationConfig.setScenario(SimulationScenario.SYSTEM_ERROR);

        Iso8583Response response = switchSimulator.sendFinancialRequest(validRequest());

        assertThat(response.responseCode()).isEqualTo("96");
        assertThat(response.responseMessage()).isEqualTo("SYSTEM_MALFUNCTION");
    }

    @Test
    void sendFinancialRequestCanSimulateTimeout() {
        simulationConfig.setScenario(SimulationScenario.TIMEOUT);
        simulationConfig.setTimeoutDelayMillis(1);

        assertThatThrownBy(() -> switchSimulator.sendFinancialRequest(validRequest()))
                .isInstanceOf(SwitchTimeoutException.class)
                .hasMessage("Simulated switch timeout");
    }

    @Test
    void balanceEnquiryReturnsSimulatedResponse() {
        Iso8583Response response = switchSimulator.balanceEnquiry(validRequest());

        assertThat(response.responseCode()).isEqualTo("00");
        assertThat(response.responseMessage()).isEqualTo("APPROVED");
    }

    @Test
    void sendReversalReturnsSimulatedReversalResponse() {
        Iso8583Response response = switchSimulator.sendReversal(validRequest());

        assertThat(response.mti()).isEqualTo("0430");
        assertThat(response.responseCode()).isEqualTo("00");
    }

    @Test
    void responseCopiesStanFromRequest() {
        Iso8583Request request = validRequest();

        Iso8583Response response = switchSimulator.sendFinancialRequest(request);

        assertThat(response.stan()).isEqualTo(request.stan());
    }

    @Test
    void responseCopiesRrnFromRequest() {
        Iso8583Request request = validRequest();

        Iso8583Response response = switchSimulator.sendFinancialRequest(request);

        assertThat(response.rrn()).isEqualTo(request.rrn());
    }

    @Test
    void financialResponseUsesCorrectMti() {
        Iso8583Response response = switchSimulator.sendFinancialRequest(validRequest());

        assertThat(response.mti()).isEqualTo("0210");
    }

    private Iso8583Request validRequest() {
        return new Iso8583Request(
                "0200",
                "000000",
                new BigDecimal("100.00"),
                "123456",
                "0929092012123456",
                "POS-ABC12345",
                "MERCHANT-001",
                "566",
                Instant.now()
        );
    }
}
