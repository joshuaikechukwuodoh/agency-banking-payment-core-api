package com.portfolio.agencybanking.iso8583.service;

import com.portfolio.agencybanking.iso8583.mapper.ResponseCodeMapper;
import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Iso8583ServiceTest {

    private Iso8583Service iso8583Service;

    @BeforeEach
    void setUp() {
        iso8583Service = new Iso8583Service(new ResponseCodeMapper());
    }

    @Test
    void buildFinancialRequestCreatesIsoStyleRequest() {
        Iso8583Request request = iso8583Service.buildFinancialRequest(
                new BigDecimal("2500.00"),
                "POS-ABC12345",
                "MERCHANT-001",
                "NGN"
        );

        assertThat(request.mti()).isEqualTo("0200");
        assertThat(request.processingCode()).isEqualTo("000000");
        assertThat(request.amount()).isEqualByComparingTo("2500.00");
        assertThat(request.terminalId()).isEqualTo("POS-ABC12345");
        assertThat(request.merchantId()).isEqualTo("MERCHANT-001");
        assertThat(request.currencyCode()).isEqualTo("566");
        assertThat(request.transmissionDateTime()).isNotNull();
    }

    @Test
    void generateStanReturnsSixDigitNumericValue() {
        String stan = iso8583Service.generateStan();

        assertThat(stan).matches("\\d{6}");
    }

    @Test
    void generateRrnReturnsTraceableNumericValue() {
        String rrn = iso8583Service.generateRrn();

        assertThat(rrn).matches("\\d{16}");
    }

    @Test
    void buildFinancialRequestPreservesAmountMapping() {
        Iso8583Request request = iso8583Service.buildFinancialRequest(
                new BigDecimal("100.50"),
                "POS-ABC12345",
                "MERCHANT-001",
                "566"
        );

        assertThat(request.amount()).isEqualByComparingTo("100.50");
    }

    @Test
    void buildFinancialRequestMapsTerminalId() {
        Iso8583Request request = iso8583Service.buildFinancialRequest(
                new BigDecimal("100.00"),
                "POS-000001",
                "MERCHANT-001",
                "NGN"
        );

        assertThat(request.terminalId()).isEqualTo("POS-000001");
    }

    @Test
    void buildResponseMapsResponseCodeToMessage() {
        Iso8583Request request = validRequest();

        Iso8583Response response = iso8583Service.buildResponse(request, "51");

        assertThat(response.mti()).isEqualTo("0210");
        assertThat(response.stan()).isEqualTo(request.stan());
        assertThat(response.rrn()).isEqualTo(request.rrn());
        assertThat(response.responseCode()).isEqualTo("51");
        assertThat(response.responseMessage()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void validateRequiredFieldsRejectsMissingTerminalId() {
        Iso8583Request request = new Iso8583Request(
                "0200",
                "000000",
                new BigDecimal("100.00"),
                "123456",
                "0929085012123456",
                null,
                "MERCHANT-001",
                "566",
                Instant.now()
        );

        assertThatThrownBy(() -> iso8583Service.validateRequiredFields(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("terminalId is required");
    }

    @Test
    void validateRequiredFieldsRejectsInvalidAmount() {
        Iso8583Request request = new Iso8583Request(
                "0200",
                "000000",
                BigDecimal.ZERO,
                "123456",
                "0929085012123456",
                "POS-ABC12345",
                "MERCHANT-001",
                "566",
                Instant.now()
        );

        assertThatThrownBy(() -> iso8583Service.validateRequiredFields(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must be greater than zero");
    }

    private Iso8583Request validRequest() {
        return new Iso8583Request(
                "0200",
                "000000",
                new BigDecimal("100.00"),
                "123456",
                "0929085012123456",
                "POS-ABC12345",
                "MERCHANT-001",
                "566",
                Instant.now()
        );
    }
}
