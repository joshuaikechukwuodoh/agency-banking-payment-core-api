package com.portfolio.agencybanking.account.dto;

import com.portfolio.agencybanking.account.entity.AccountType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CreateAccountRequest(
        @NotNull(message = "Account type is required")
        AccountType accountType,

        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a valid 3-letter code")
        String currency
) {
}
