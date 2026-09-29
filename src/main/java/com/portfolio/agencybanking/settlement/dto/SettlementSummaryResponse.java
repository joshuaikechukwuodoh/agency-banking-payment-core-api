package com.portfolio.agencybanking.settlement.dto;

import com.portfolio.agencybanking.settlement.entity.SettlementStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record SettlementSummaryResponse(
        UUID id,
        String batchReference,
        LocalDate settlementDate,
        BigDecimal grossAmount,
        BigDecimal feesAmount,
        BigDecimal netAmount,
        SettlementStatus status,
        int transactionCount,
        Instant createdAt,
        Instant completedAt
) {
}
