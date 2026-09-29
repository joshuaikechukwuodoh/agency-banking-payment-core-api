package com.portfolio.agencybanking.customer.dto;

import com.portfolio.agencybanking.customer.entity.KycStatus;

import java.time.Instant;
import java.util.UUID;

public record CustomerResponse(
        UUID id,
        String customerNumber,
        String firstName,
        String lastName,
        String phoneNumber,
        String email,
        KycStatus kycStatus,
        Instant createdAt
) {
}
