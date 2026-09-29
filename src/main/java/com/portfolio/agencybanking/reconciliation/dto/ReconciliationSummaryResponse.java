package com.portfolio.agencybanking.reconciliation.dto;

import com.portfolio.agencybanking.reconciliation.entity.ReconciliationRunStatus;

import java.time.Instant;
import java.util.UUID;

public record ReconciliationSummaryResponse(
        UUID id,
        String runReference,
        Instant startedAt,
        Instant completedAt,
        ReconciliationRunStatus status,
        int totalRecords,
        int matchedRecords,
        int mismatchedRecords,
        int missingInternalRecords,
        int missingExternalRecords
) {
}
