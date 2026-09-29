package com.portfolio.agencybanking.pos.service;

import com.portfolio.agencybanking.agent.entity.Agent;
import com.portfolio.agencybanking.agent.entity.AgentStatus;
import com.portfolio.agencybanking.agent.repository.AgentRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.pos.dto.CreatePosTerminalRequest;
import com.portfolio.agencybanking.pos.dto.PosTerminalResponse;
import com.portfolio.agencybanking.pos.entity.PosTerminal;
import com.portfolio.agencybanking.pos.entity.PosTerminalStatus;
import com.portfolio.agencybanking.pos.repository.PosTerminalRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosTerminalServiceTest {

    @Mock
    private PosTerminalRepository posTerminalRepository;

    @Mock
    private AgentRepository agentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditService auditService;

    private PosTerminalService posTerminalService;

    @BeforeEach
    void setUp() {
        posTerminalService = new PosTerminalService(
                posTerminalRepository,
                agentRepository,
                userRepository,
                auditService
        );
    }

    @Test
    void createTerminalCreatesActiveTerminalForAuthenticatedAgent() {
        User user = user(Role.AGENT);
        Agent agent = agent(user);
        CreatePosTerminalRequest request = new CreatePosTerminalRequest(" sn-001 ");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.findByUserId(user.getId())).thenReturn(Optional.of(agent));
        when(posTerminalRepository.existsBySerialNumber("SN-001")).thenReturn(false);
        when(posTerminalRepository.existsByTerminalId(anyString())).thenReturn(false);
        when(posTerminalRepository.save(any(PosTerminal.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        PosTerminalResponse response = posTerminalService.createTerminal(user.getEmail(), request);

        ArgumentCaptor<PosTerminal> terminalCaptor = ArgumentCaptor.forClass(PosTerminal.class);
        verify(posTerminalRepository).save(terminalCaptor.capture());
        PosTerminal savedTerminal = terminalCaptor.getValue();

        assertThat(savedTerminal.getAgent()).isEqualTo(agent);
        assertThat(savedTerminal.getTerminalId()).startsWith("POS-");
        assertThat(savedTerminal.getSerialNumber()).isEqualTo("SN-001");
        assertThat(savedTerminal.getStatus()).isEqualTo(PosTerminalStatus.ACTIVE);
        assertThat(response.terminalId()).isEqualTo(savedTerminal.getTerminalId());
        assertThat(response.agentId()).isEqualTo(agent.getId());
    }

    @Test
    void createTerminalRejectsNonAgentUser() {
        User user = user(Role.CUSTOMER);
        CreatePosTerminalRequest request = new CreatePosTerminalRequest("SN-001");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> posTerminalService.createTerminal(user.getEmail(), request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only agent users can create POS terminals");

        verify(posTerminalRepository, never()).save(any(PosTerminal.class));
    }

    @Test
    void createTerminalRejectsMissingAgentProfile() {
        User user = user(Role.AGENT);
        CreatePosTerminalRequest request = new CreatePosTerminalRequest("SN-001");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.findByUserId(user.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> posTerminalService.createTerminal(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Agent profile not found");

        verify(posTerminalRepository, never()).save(any(PosTerminal.class));
    }

    @Test
    void createTerminalRejectsDuplicateSerialNumber() {
        User user = user(Role.AGENT);
        Agent agent = agent(user);
        CreatePosTerminalRequest request = new CreatePosTerminalRequest("SN-001");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.findByUserId(user.getId())).thenReturn(Optional.of(agent));
        when(posTerminalRepository.existsBySerialNumber("SN-001")).thenReturn(true);

        assertThatThrownBy(() -> posTerminalService.createTerminal(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Serial number is already assigned to a POS terminal");

        verify(posTerminalRepository, never()).save(any(PosTerminal.class));
    }

    @Test
    void getTerminalByTerminalIdReturnsTerminal() {
        PosTerminal terminal = terminal(agent(user(Role.AGENT)), PosTerminalStatus.ACTIVE);
        when(posTerminalRepository.findByTerminalId(terminal.getTerminalId())).thenReturn(Optional.of(terminal));

        PosTerminalResponse response = posTerminalService.getTerminalByTerminalId(terminal.getTerminalId());

        assertThat(response.terminalId()).isEqualTo(terminal.getTerminalId());
        assertThat(response.serialNumber()).isEqualTo(terminal.getSerialNumber());
    }

    @Test
    void getCurrentAgentTerminalsReturnsAuthenticatedAgentTerminals() {
        User user = user(Role.AGENT);
        Agent agent = agent(user);
        PosTerminal terminal = terminal(agent, PosTerminalStatus.ACTIVE);

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.findByUserId(user.getId())).thenReturn(Optional.of(agent));
        when(posTerminalRepository.findByAgentIdOrderByCreatedAtDesc(agent.getId())).thenReturn(List.of(terminal));

        List<PosTerminalResponse> response = posTerminalService.getCurrentAgentTerminals(user.getEmail());

        assertThat(response).hasSize(1);
        assertThat(response.getFirst().terminalId()).isEqualTo(terminal.getTerminalId());
    }

    @Test
    void validateActiveTerminalReturnsActiveTerminal() {
        PosTerminal terminal = terminal(agent(user(Role.AGENT)), PosTerminalStatus.ACTIVE);
        when(posTerminalRepository.findByTerminalId(terminal.getTerminalId())).thenReturn(Optional.of(terminal));

        PosTerminal response = posTerminalService.validateActiveTerminal(terminal.getTerminalId());

        assertThat(response).isEqualTo(terminal);
    }

    @Test
    void validateActiveTerminalRejectsInactiveTerminal() {
        PosTerminal terminal = terminal(agent(user(Role.AGENT)), PosTerminalStatus.INACTIVE);
        when(posTerminalRepository.findByTerminalId(terminal.getTerminalId())).thenReturn(Optional.of(terminal));

        assertThatThrownBy(() -> posTerminalService.validateActiveTerminal(terminal.getTerminalId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("POS terminal is inactive");
    }

    @Test
    void validateActiveTerminalRejectsBlockedTerminal() {
        PosTerminal terminal = terminal(agent(user(Role.AGENT)), PosTerminalStatus.BLOCKED);
        when(posTerminalRepository.findByTerminalId(terminal.getTerminalId())).thenReturn(Optional.of(terminal));

        assertThatThrownBy(() -> posTerminalService.validateActiveTerminal(terminal.getTerminalId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("POS terminal is blocked");
    }

    @Test
    void createTerminalWritesAuditRecord() {
        User user = user(Role.AGENT);
        Agent agent = agent(user);
        CreatePosTerminalRequest request = new CreatePosTerminalRequest("SN-001");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.findByUserId(user.getId())).thenReturn(Optional.of(agent));
        when(posTerminalRepository.existsBySerialNumber("SN-001")).thenReturn(false);
        when(posTerminalRepository.existsByTerminalId(anyString())).thenReturn(false);
        when(posTerminalRepository.save(any(PosTerminal.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        PosTerminalResponse response = posTerminalService.createTerminal(user.getEmail(), request);

        verify(auditService).record(
                user.getId(),
                "POS_TERMINAL_CREATED",
                "POS_TERMINAL",
                response.terminalId(),
                "{\"agentCode\":\"" + agent.getAgentCode() + "\",\"serialNumber\":\"SN-001\"}"
        );
    }

    private PosTerminal persisted(PosTerminal terminal) {
        if (terminal.getId() == null) {
            terminal.setId(UUID.randomUUID());
        }

        if (terminal.getCreatedAt() == null) {
            Instant now = Instant.now();
            terminal.setCreatedAt(now);
            terminal.setUpdatedAt(now);
        }

        return terminal;
    }

    private User user(Role role) {
        return User.builder()
                .id(UUID.randomUUID())
                .email("agent@example.com")
                .phoneNumber("08012345678")
                .passwordHash("hashed-password")
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
    }

    private Agent agent(User user) {
        Instant now = Instant.now();

        return Agent.builder()
                .id(UUID.randomUUID())
                .user(user)
                .agentCode("AGT-ABC123DEF456")
                .businessName("Main Street Agency")
                .phoneNumber("08012345678")
                .status(AgentStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private PosTerminal terminal(Agent agent, PosTerminalStatus status) {
        Instant now = Instant.now();

        return PosTerminal.builder()
                .id(UUID.randomUUID())
                .agent(agent)
                .terminalId("POS-ABC12345")
                .serialNumber("SN-001")
                .status(status)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
