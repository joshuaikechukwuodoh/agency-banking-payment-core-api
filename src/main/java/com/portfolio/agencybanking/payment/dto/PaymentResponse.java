package com.portfolio.agencybanking.payment.dto;

import com.portfolio.agencybanking.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID transactionId,
        String transactionReference,
        String idempotencyKey,
        String provider,
        String providerReference,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
