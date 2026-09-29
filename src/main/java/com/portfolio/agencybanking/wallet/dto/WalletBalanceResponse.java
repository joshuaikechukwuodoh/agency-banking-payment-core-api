package com.portfolio.agencybanking.wallet.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WalletBalanceResponse(
        UUID id,
        String accountNumber,
        String currency,
        BigDecimal availableBalance,
        BigDecimal ledgerBalance,
        Long version,
        Instant updatedAt
) {
}
