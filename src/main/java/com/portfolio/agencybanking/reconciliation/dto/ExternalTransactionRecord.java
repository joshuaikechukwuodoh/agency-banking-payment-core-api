package com.portfolio.agencybanking.reconciliation.dto;

import java.math.BigDecimal;

public record ExternalTransactionRecord(
        String reference,
        BigDecimal amount,
        String status,
        String stan,
        String rrn,
        String terminalId
) {
}
