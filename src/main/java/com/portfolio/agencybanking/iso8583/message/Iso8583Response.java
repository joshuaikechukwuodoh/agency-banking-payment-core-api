package com.portfolio.agencybanking.iso8583.message;

public record Iso8583Response(
        String mti,
        String stan,
        String rrn,
        String responseCode,
        String responseMessage
) {
}
