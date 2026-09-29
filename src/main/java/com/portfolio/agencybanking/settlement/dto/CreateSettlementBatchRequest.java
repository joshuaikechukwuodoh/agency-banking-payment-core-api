package com.portfolio.agencybanking.settlement.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;

public record CreateSettlementBatchRequest(
        @NotNull
        LocalDate settlementDate,

        @NotNull
        Instant startInclusive,

        @NotNull
        Instant endInclusive
) {
}
