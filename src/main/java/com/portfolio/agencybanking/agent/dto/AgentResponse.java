package com.portfolio.agencybanking.agent.dto;

import com.portfolio.agencybanking.agent.entity.AgentStatus;

import java.time.Instant;
import java.util.UUID;

public record AgentResponse(
        UUID id,
        String agentCode,
        String businessName,
        String phoneNumber,
        AgentStatus status,
        Instant createdAt
) {
}
