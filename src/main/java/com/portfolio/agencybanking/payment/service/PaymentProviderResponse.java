package com.portfolio.agencybanking.payment.service;

import com.portfolio.agencybanking.payment.entity.PaymentStatus;

public record PaymentProviderResponse(
        String providerReference,
        PaymentStatus status,
        String safePayload
) {
}
