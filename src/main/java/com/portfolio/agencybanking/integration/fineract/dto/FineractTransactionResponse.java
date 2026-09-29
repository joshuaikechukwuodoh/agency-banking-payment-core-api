package com.portfolio.agencybanking.integration.fineract.dto;

public record FineractTransactionResponse(
        Long transactionId,
        Long resourceId,
        String resourceIdentifier
) {
    public Long externalId() {
        return transactionId != null ? transactionId : resourceId;
    }
}
