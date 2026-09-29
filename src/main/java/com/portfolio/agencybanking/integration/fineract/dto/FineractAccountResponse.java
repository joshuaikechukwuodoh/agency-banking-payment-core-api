package com.portfolio.agencybanking.integration.fineract.dto;

public record FineractAccountResponse(
        Long savingsId,
        Long resourceId,
        String resourceIdentifier
) {
    public Long externalId() {
        return savingsId != null ? savingsId : resourceId;
    }
}
