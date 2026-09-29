package com.portfolio.agencybanking.integration.fineract.dto;

public record FineractCustomerRequest(
        Long officeId,
        String firstname,
        String lastname,
        String mobileNo,
        String emailAddress,
        String externalId,
        boolean active,
        String activationDate,
        String dateFormat,
        String locale
) {
}
