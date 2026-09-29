package com.portfolio.agencybanking.integration.fineract.dto;

public record FineractAccountRequest(
        Long clientId,
        Long productId,
        String externalId,
        String submittedOnDate,
        String dateFormat,
        String locale
) {
}
