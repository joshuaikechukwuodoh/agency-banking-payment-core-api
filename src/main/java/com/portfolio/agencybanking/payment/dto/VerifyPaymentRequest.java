package com.portfolio.agencybanking.payment.dto;

import jakarta.validation.constraints.Size;

public record VerifyPaymentRequest(
        @Size(max = 80)
        String providerReference,

        @Size(max = 100)
        String idempotencyKey
) {
}
