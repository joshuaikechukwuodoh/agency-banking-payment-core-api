package com.portfolio.agencybanking.payment.service;

import com.portfolio.agencybanking.payment.entity.PaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class SimulatedPaymentProvider implements PaymentProvider {

    private static final String PROVIDER_NAME = "SIMULATOR";

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    @Override
    public PaymentProviderResponse initiate(PaymentRequest paymentRequest) {
        PaymentStatus status = statusForAmount(paymentRequest.getAmount());
        String providerReference = paymentRequest.getProviderReference() == null
                ? "PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase()
                : paymentRequest.getProviderReference();

        return new PaymentProviderResponse(
                providerReference,
                status,
                "{\"provider\":\"SIMULATOR\",\"status\":\"" + status.name() + "\"}"
        );
    }

    @Override
    public PaymentProviderResponse verify(PaymentRequest paymentRequest) {
        PaymentStatus status = statusForAmount(paymentRequest.getAmount());
        return new PaymentProviderResponse(
                paymentRequest.getProviderReference(),
                status,
                "{\"provider\":\"SIMULATOR\",\"verified\":true,\"status\":\"" + status.name() + "\"}"
        );
    }

    private PaymentStatus statusForAmount(BigDecimal amount) {
        return amount.remainder(new BigDecimal("13")).compareTo(BigDecimal.ZERO) == 0
                ? PaymentStatus.FAILED
                : PaymentStatus.SUCCESSFUL;
    }
}
