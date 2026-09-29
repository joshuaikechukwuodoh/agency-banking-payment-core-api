package com.portfolio.agencybanking.pos.service;

import com.portfolio.agencybanking.agent.entity.Agent;
import com.portfolio.agencybanking.agent.repository.AgentRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.pos.dto.CreatePosTerminalRequest;
import com.portfolio.agencybanking.pos.dto.PosTerminalResponse;
import com.portfolio.agencybanking.pos.entity.PosTerminal;
import com.portfolio.agencybanking.pos.entity.PosTerminalStatus;
import com.portfolio.agencybanking.pos.repository.PosTerminalRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PosTerminalService {

    private static final int MAX_TERMINAL_ID_ATTEMPTS = 10;

    private final PosTerminalRepository posTerminalRepository;
    private final AgentRepository agentRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @Transactional
    public PosTerminalResponse createTerminal(String authenticatedEmail, CreatePosTerminalRequest request) {
        User user = getAuthenticatedUser(authenticatedEmail);

        if (user.getRole() != Role.AGENT) {
            throw new AccessDeniedException("Only agent users can create POS terminals");
        }

        Agent agent = agentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Agent profile not found"));

        String serialNumber = normalizeSerialNumber(request.serialNumber());
        if (posTerminalRepository.existsBySerialNumber(serialNumber)) {
            throw new IllegalArgumentException("Serial number is already assigned to a POS terminal");
        }

        PosTerminal terminal = PosTerminal.builder()
                .agent(agent)
                .terminalId(generateTerminalId())
                .serialNumber(serialNumber)
                .status(PosTerminalStatus.ACTIVE)
                .build();

        PosTerminal savedTerminal = posTerminalRepository.save(terminal);
        auditService.record(
                user.getId(),
                "POS_TERMINAL_CREATED",
                "POS_TERMINAL",
                savedTerminal.getTerminalId(),
                "{\"agentCode\":\"" + agent.getAgentCode()
                        + "\",\"serialNumber\":\"" + savedTerminal.getSerialNumber() + "\"}"
        );

        return toResponse(savedTerminal);
    }

    @Transactional(readOnly = true)
    public PosTerminalResponse getTerminalByTerminalId(String terminalId) {
        return posTerminalRepository.findByTerminalId(terminalId)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("POS terminal not found"));
    }

    @Transactional(readOnly = true)
    public List<PosTerminalResponse> getCurrentAgentTerminals(String authenticatedEmail) {
        User user = getAuthenticatedUser(authenticatedEmail);

        if (user.getRole() != Role.AGENT) {
            throw new AccessDeniedException("Only agent users can view their POS terminals");
        }

        Agent agent = agentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Agent profile not found"));

        return posTerminalRepository.findByAgentIdOrderByCreatedAtDesc(agent.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PosTerminalResponse> getAllTerminals() {
        return posTerminalRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PosTerminal validateActiveTerminal(String terminalId) {
        PosTerminal terminal = posTerminalRepository.findByTerminalId(terminalId)
                .orElseThrow(() -> new IllegalArgumentException("POS terminal not found"));

        if (terminal.getStatus() == PosTerminalStatus.INACTIVE) {
            throw new IllegalArgumentException("POS terminal is inactive");
        }

        if (terminal.getStatus() == PosTerminalStatus.BLOCKED) {
            throw new IllegalArgumentException("POS terminal is blocked");
        }

        return terminal;
    }

    @Transactional
    public PosTerminalResponse activateTerminal(String terminalId) {
        PosTerminal terminal = getTerminal(terminalId);
        terminal.setStatus(PosTerminalStatus.ACTIVE);
        PosTerminal savedTerminal = posTerminalRepository.save(terminal);
        auditService.record(
                null,
                "POS_TERMINAL_ACTIVATED",
                "POS_TERMINAL",
                savedTerminal.getTerminalId(),
                "{\"agentCode\":\"" + savedTerminal.getAgent().getAgentCode() + "\"}"
        );
        return toResponse(savedTerminal);
    }

    @Transactional
    public PosTerminalResponse blockTerminal(String terminalId) {
        PosTerminal terminal = getTerminal(terminalId);
        terminal.setStatus(PosTerminalStatus.BLOCKED);
        PosTerminal savedTerminal = posTerminalRepository.save(terminal);
        auditService.record(
                null,
                "POS_TERMINAL_BLOCKED",
                "POS_TERMINAL",
                savedTerminal.getTerminalId(),
                "{\"agentCode\":\"" + savedTerminal.getAgent().getAgentCode() + "\"}"
        );
        return toResponse(savedTerminal);
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        return userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
    }

    private PosTerminal getTerminal(String terminalId) {
        return posTerminalRepository.findByTerminalId(terminalId)
                .orElseThrow(() -> new IllegalArgumentException("POS terminal not found"));
    }

    private String normalizeSerialNumber(String serialNumber) {
        return serialNumber.trim().toUpperCase();
    }

    private String generateTerminalId() {
        for (int attempt = 0; attempt < MAX_TERMINAL_ID_ATTEMPTS; attempt++) {
            String terminalId = "POS-" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 8)
                    .toUpperCase();

            if (!posTerminalRepository.existsByTerminalId(terminalId)) {
                return terminalId;
            }
        }

        throw new IllegalStateException("Could not generate a unique POS terminal ID");
    }

    private PosTerminalResponse toResponse(PosTerminal terminal) {
        return new PosTerminalResponse(
                terminal.getId(),
                terminal.getAgent().getId(),
                terminal.getAgent().getAgentCode(),
                terminal.getTerminalId(),
                terminal.getSerialNumber(),
                terminal.getStatus(),
                terminal.getCreatedAt(),
                terminal.getUpdatedAt()
        );
    }
}
