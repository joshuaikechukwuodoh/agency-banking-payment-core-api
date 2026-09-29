package com.portfolio.agencybanking.agent.controller;

import com.portfolio.agencybanking.agent.dto.AgentResponse;
import com.portfolio.agencybanking.agent.dto.CreateAgentRequest;
import com.portfolio.agencybanking.agent.service.AgentService;
import com.portfolio.agencybanking.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static com.portfolio.agencybanking.common.config.OpenApiConfig.BEARER_AUTH;

@RestController
@RequestMapping("/api/agents")
@RequiredArgsConstructor
@Tag(name = "Agent", description = "Agent profile APIs")
@SecurityRequirement(name = BEARER_AUTH)
public class AgentController {

    private final AgentService agentService;

    @PostMapping
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Create agent profile", description = "Expected role: AGENT. Creates the authenticated user's agent profile.")
    public ResponseEntity<ApiResponse<AgentResponse>> createAgent(
            @Valid @RequestBody CreateAgentRequest request,
            Authentication authentication
    ) {
        AgentResponse response = agentService.createAgentProfile(authentication.getName(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Agent profile created", response));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Get my agent profile", description = "Expected role: AGENT. Returns the authenticated agent profile.")
    public ResponseEntity<ApiResponse<AgentResponse>> getCurrentAgent(Authentication authentication) {
        AgentResponse response = agentService.getCurrentAgentProfile(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Agent profile retrieved", response));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AgentResponse>> getAgentById(@PathVariable UUID id) {
        AgentResponse response = agentService.getAgentById(id);
        return ResponseEntity.ok(ApiResponse.success("Agent retrieved", response));
    }

    @GetMapping("/code/{agentCode}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AgentResponse>> getAgentByAgentCode(@PathVariable String agentCode) {
        AgentResponse response = agentService.getAgentByAgentCode(agentCode);
        return ResponseEntity.ok(ApiResponse.success("Agent retrieved", response));
    }
}
