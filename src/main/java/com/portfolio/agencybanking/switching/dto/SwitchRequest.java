package com.portfolio.agencybanking.switching.dto;

import com.portfolio.agencybanking.iso8583.message.Iso8583Request;

public record SwitchRequest(
        Iso8583Request isoRequest
) {
}
