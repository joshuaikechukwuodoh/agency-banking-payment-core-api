package com.portfolio.agencybanking.pos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePosTerminalRequest(
        @NotBlank(message = "Serial number is required")
        @Size(max = 80, message = "Serial number must not exceed 80 characters")
        String serialNumber
) {
}
