package com.portfolio.agencybanking.agent.service;

import com.portfolio.agencybanking.agent.dto.AgentResponse;
import com.portfolio.agencybanking.agent.dto.CreateAgentRequest;
import com.portfolio.agencybanking.agent.entity.Agent;
import com.portfolio.agencybanking.agent.entity.AgentStatus;
import com.portfolio.agencybanking.agent.repository.AgentRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AgentService {

    private static final int MAX_AGENT_CODE_ATTEMPTS = 10;

    private final AgentRepository agentRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @Transactional
    public AgentResponse createAgentProfile(String authenticatedEmail, CreateAgentRequest request) {
        User user = getAuthenticatedUser(authenticatedEmail);

        if (user.getRole() != Role.AGENT) {
            throw new AccessDeniedException("Only agent users can create an agent profile");
        }

        if (agentRepository.existsByUserId(user.getId())) {
            throw new IllegalArgumentException("Agent profile already exists for this user");
        }

        Agent agent = Agent.builder()
                .user(user)
                .agentCode(generateAgentCode())
                .businessName(request.businessName().trim())
                .phoneNumber(request.phoneNumber().trim())
                .status(AgentStatus.PENDING)
                .build();

        Agent savedAgent = agentRepository.save(agent);
        auditService.record(
                user.getId(),
                "AGENT_CREATED",
                "AGENT",
                savedAgent.getId().toString(),
                "{\"agentCode\":\"" + savedAgent.getAgentCode() + "\"}"
        );

        return toResponse(savedAgent);
    }

    @Transactional(readOnly = true)
    public AgentResponse getAgentById(UUID id) {
        return agentRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Agent not found"));
    }

    @Transactional(readOnly = true)
    public AgentResponse getAgentByAgentCode(String agentCode) {
        return agentRepository.findByAgentCode(agentCode)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Agent not found"));
    }

    @Transactional(readOnly = true)
    public AgentResponse getCurrentAgentProfile(String authenticatedEmail) {
        User user = getAuthenticatedUser(authenticatedEmail);

        return agentRepository.findByUserId(user.getId())
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Agent profile not found"));
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        return userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
    }

    private String generateAgentCode() {
        for (int attempt = 0; attempt < MAX_AGENT_CODE_ATTEMPTS; attempt++) {
            String agentCode = "AGT-" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 12)
                    .toUpperCase();

            if (!agentRepository.existsByAgentCode(agentCode)) {
                return agentCode;
            }
        }

        throw new IllegalStateException("Could not generate a unique agent code");
    }

    private AgentResponse toResponse(Agent agent) {
        return new AgentResponse(
                agent.getId(),
                agent.getAgentCode(),
                agent.getBusinessName(),
                agent.getPhoneNumber(),
                agent.getStatus(),
                agent.getCreatedAt()
        );
    }
}
