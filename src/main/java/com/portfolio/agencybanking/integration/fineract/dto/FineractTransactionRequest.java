package com.portfolio.agencybanking.integration.fineract.dto;

import java.math.BigDecimal;

public record FineractTransactionRequest(
        String transactionDate,
        BigDecimal transactionAmount,
        String paymentTypeId,
        String note,
        String dateFormat,
        String locale
) {
}
