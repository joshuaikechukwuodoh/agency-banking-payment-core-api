package com.portfolio.agencybanking.reversal.dto;

import com.portfolio.agencybanking.reversal.entity.ReversalStatus;

import java.time.Instant;
import java.util.UUID;

public record ReversalResponse(
        UUID id,
        UUID originalTransactionId,
        String originalTransactionReference,
        String reversalReference,
        ReversalStatus status,
        String reason,
        String switchResponseCode,
        Instant createdAt,
        Instant completedAt
) {
}
