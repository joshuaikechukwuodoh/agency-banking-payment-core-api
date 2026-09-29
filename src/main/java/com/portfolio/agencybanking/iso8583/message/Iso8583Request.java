package com.portfolio.agencybanking.iso8583.message;

import java.math.BigDecimal;
import java.time.Instant;

public record Iso8583Request(
        String mti,
        String processingCode,
        BigDecimal amount,
        String stan,
        String rrn,
        String terminalId,
        String merchantId,
        String currencyCode,
        Instant transmissionDateTime
) {
}
