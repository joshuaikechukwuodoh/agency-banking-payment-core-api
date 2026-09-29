package com.portfolio.agencybanking.switching.dto;

import com.portfolio.agencybanking.iso8583.message.Iso8583Response;

public record SwitchResponse(
        Iso8583Response isoResponse
) {
}
