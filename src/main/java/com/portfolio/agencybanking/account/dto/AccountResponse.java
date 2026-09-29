package com.portfolio.agencybanking.account.dto;

import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;

import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String accountNumber,
        AccountType accountType,
        String currency,
        AccountStatus status,
        UUID customerId,
        String customerNumber,
        Instant createdAt
) {
}
