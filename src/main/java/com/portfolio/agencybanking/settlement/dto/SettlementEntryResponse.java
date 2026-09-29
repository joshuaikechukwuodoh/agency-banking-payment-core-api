package com.portfolio.agencybanking.settlement.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SettlementEntryResponse(
        UUID id,
        UUID transactionId,
        String transactionReference,
        UUID partyId,
        BigDecimal grossAmount,
        BigDecimal feeAmount,
        BigDecimal netAmount,
        String currency,
        Instant createdAt
) {
}
