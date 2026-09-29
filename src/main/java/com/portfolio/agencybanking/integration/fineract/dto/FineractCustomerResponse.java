package com.portfolio.agencybanking.integration.fineract.dto;

public record FineractCustomerResponse(
        Long clientId,
        Long resourceId,
        String officeId,
        String resourceIdentifier
) {
    public Long externalId() {
        return clientId != null ? clientId : resourceId;
    }
}
