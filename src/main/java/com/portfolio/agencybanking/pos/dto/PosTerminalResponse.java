package com.portfolio.agencybanking.pos.dto;

import com.portfolio.agencybanking.pos.entity.PosTerminalStatus;

import java.time.Instant;
import java.util.UUID;

public record PosTerminalResponse(
        UUID id,
        UUID agentId,
        String agentCode,
        String terminalId,
        String serialNumber,
        PosTerminalStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
