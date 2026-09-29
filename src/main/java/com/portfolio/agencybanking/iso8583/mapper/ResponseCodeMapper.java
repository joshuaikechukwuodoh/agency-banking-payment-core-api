package com.portfolio.agencybanking.iso8583.mapper;

import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ResponseCodeMapper {

    private static final Map<String, String> RESPONSE_MESSAGES = Map.of(
            "00", "APPROVED",
            "51", "INSUFFICIENT_FUNDS",
            "54", "EXPIRED_CARD",
            "91", "ISSUER_OR_SWITCH_INOPERATIVE",
            "96", "SYSTEM_MALFUNCTION"
    );

    public String toMessage(String responseCode) {
        return RESPONSE_MESSAGES.getOrDefault(responseCode, "UNKNOWN_RESPONSE_CODE");
    }
}
