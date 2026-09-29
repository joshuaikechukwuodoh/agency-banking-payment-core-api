package com.portfolio.agencybanking.switching.adapter;

import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentSwitchTest {

    @Test
    void paymentSwitchInterfaceCanBeImplementedForFutureAdapters() {
        PaymentSwitch paymentSwitch = new PaymentSwitch() {
            @Override
            public Iso8583Response sendFinancialRequest(Iso8583Request request) {
                return approvedResponse(request);
            }

            @Override
            public Iso8583Response balanceEnquiry(Iso8583Request request) {
                return approvedResponse(request);
            }

            @Override
            public Iso8583Response sendReversal(Iso8583Request request) {
                return approvedResponse(request);
            }
        };

        Iso8583Request request = new Iso8583Request(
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

        Iso8583Response response = paymentSwitch.sendFinancialRequest(request);

        assertThat(response.responseCode()).isEqualTo("00");
        assertThat(response.responseMessage()).isEqualTo("APPROVED");
    }

    private Iso8583Response approvedResponse(Iso8583Request request) {
        return new Iso8583Response("0210", request.stan(), request.rrn(), "00", "APPROVED");
    }
}
