package com.portfolio.agencybanking.agent.service;

import com.portfolio.agencybanking.agent.dto.AgentResponse;
import com.portfolio.agencybanking.agent.dto.CreateAgentRequest;
import com.portfolio.agencybanking.agent.entity.Agent;
import com.portfolio.agencybanking.agent.entity.AgentStatus;
import com.portfolio.agencybanking.agent.repository.AgentRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentServiceTest {

    @Mock
    private AgentRepository agentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditService auditService;

    private AgentService agentService;

    @BeforeEach
    void setUp() {
        agentService = new AgentService(agentRepository, userRepository, auditService);
    }

    @Test
    void createAgentProfileCreatesPendingProfileForAgentUser() {
        User user = user(Role.AGENT);
        CreateAgentRequest request = new CreateAgentRequest(" Main Street Agency ", "08012345678");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.existsByUserId(user.getId())).thenReturn(false);
        when(agentRepository.existsByAgentCode(any(String.class))).thenReturn(false);
        when(agentRepository.save(any(Agent.class))).thenAnswer(invocation -> {
            Agent agent = invocation.getArgument(0);
            agent.setId(UUID.randomUUID());
            agent.setCreatedAt(Instant.now());
            agent.setUpdatedAt(agent.getCreatedAt());
            return agent;
        });

        AgentResponse response = agentService.createAgentProfile(user.getEmail(), request);

        ArgumentCaptor<Agent> agentCaptor = ArgumentCaptor.forClass(Agent.class);
        verify(agentRepository).save(agentCaptor.capture());
        Agent savedAgent = agentCaptor.getValue();

        assertThat(savedAgent.getUser()).isEqualTo(user);
        assertThat(savedAgent.getBusinessName()).isEqualTo("Main Street Agency");
        assertThat(savedAgent.getPhoneNumber()).isEqualTo("08012345678");
        assertThat(savedAgent.getStatus()).isEqualTo(AgentStatus.PENDING);
        assertThat(savedAgent.getAgentCode()).startsWith("AGT-");
        assertThat(response.agentCode()).isEqualTo(savedAgent.getAgentCode());
        assertThat(response.businessName()).isEqualTo("Main Street Agency");
        verify(auditService).record(
                user.getId(),
                "AGENT_CREATED",
                "AGENT",
                savedAgent.getId().toString(),
                "{\"agentCode\":\"" + savedAgent.getAgentCode() + "\"}"
        );
    }

    @Test
    void createAgentProfileRejectsDuplicateProfile() {
        User user = user(Role.AGENT);
        CreateAgentRequest request = new CreateAgentRequest("Main Street Agency", "08012345678");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.existsByUserId(user.getId())).thenReturn(true);

        assertThatThrownBy(() -> agentService.createAgentProfile(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Agent profile already exists for this user");

        verify(agentRepository, never()).save(any(Agent.class));
    }

    @Test
    void createAgentProfileRejectsNonAgentUser() {
        User user = user(Role.CUSTOMER);
        CreateAgentRequest request = new CreateAgentRequest("Main Street Agency", "08012345678");

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentService.createAgentProfile(user.getEmail(), request))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Only agent users can create an agent profile");

        verify(agentRepository, never()).save(any(Agent.class));
    }

    @Test
    void getAgentByIdReturnsAgent() {
        Agent agent = agent(user(Role.AGENT));
        when(agentRepository.findById(agent.getId())).thenReturn(Optional.of(agent));

        AgentResponse response = agentService.getAgentById(agent.getId());

        assertThat(response.id()).isEqualTo(agent.getId());
        assertThat(response.agentCode()).isEqualTo(agent.getAgentCode());
    }

    @Test
    void getAgentByAgentCodeReturnsAgent() {
        Agent agent = agent(user(Role.AGENT));
        when(agentRepository.findByAgentCode(agent.getAgentCode())).thenReturn(Optional.of(agent));

        AgentResponse response = agentService.getAgentByAgentCode(agent.getAgentCode());

        assertThat(response.id()).isEqualTo(agent.getId());
        assertThat(response.agentCode()).isEqualTo(agent.getAgentCode());
    }

    @Test
    void getCurrentAgentProfileReturnsProfileForAuthenticatedUser() {
        User user = user(Role.AGENT);
        Agent agent = agent(user);

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(agentRepository.findByUserId(user.getId())).thenReturn(Optional.of(agent));

        AgentResponse response = agentService.getCurrentAgentProfile(user.getEmail());

        assertThat(response.id()).isEqualTo(agent.getId());
        assertThat(response.businessName()).isEqualTo(agent.getBusinessName());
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
                .status(AgentStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
