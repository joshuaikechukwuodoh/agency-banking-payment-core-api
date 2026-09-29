package com.portfolio.agencybanking.pos.controller;

import com.portfolio.agencybanking.common.dto.ApiResponse;
import com.portfolio.agencybanking.pos.dto.CreatePosTerminalRequest;
import com.portfolio.agencybanking.pos.dto.PosTerminalResponse;
import com.portfolio.agencybanking.pos.service.PosTerminalService;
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

import java.util.List;

import static com.portfolio.agencybanking.common.config.OpenApiConfig.BEARER_AUTH;

@RestController
@RequestMapping("/api/pos/terminals")
@RequiredArgsConstructor
@Tag(name = "POS Terminal", description = "POS terminal registration and lookup APIs")
@SecurityRequirement(name = BEARER_AUTH)
public class PosTerminalController {

    private final PosTerminalService posTerminalService;

    @PostMapping
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Create POS terminal", description = "Expected role: AGENT. Registers a POS terminal for the authenticated agent.")
    public ResponseEntity<ApiResponse<PosTerminalResponse>> createTerminal(
            @Valid @RequestBody CreatePosTerminalRequest request,
            Authentication authentication
    ) {
        PosTerminalResponse response = posTerminalService.createTerminal(authentication.getName(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("POS terminal created", response));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('AGENT')")
    @Operation(summary = "Get my POS terminals", description = "Expected role: AGENT. Lists terminals owned by the authenticated agent.")
    public ResponseEntity<ApiResponse<List<PosTerminalResponse>>> getMyTerminals(Authentication authentication) {
        List<PosTerminalResponse> response = posTerminalService.getCurrentAgentTerminals(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("POS terminals retrieved", response));
    }

    @GetMapping("/{terminalId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get POS terminal by terminal ID", description = "Expected role: ADMIN. Retrieves one terminal by terminal ID.")
    public ResponseEntity<ApiResponse<PosTerminalResponse>> getTerminalByTerminalId(@PathVariable String terminalId) {
        PosTerminalResponse response = posTerminalService.getTerminalByTerminalId(terminalId);
        return ResponseEntity.ok(ApiResponse.success("POS terminal retrieved", response));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<PosTerminalResponse>>> getAllTerminals() {
        List<PosTerminalResponse> response = posTerminalService.getAllTerminals();
        return ResponseEntity.ok(ApiResponse.success("POS terminals retrieved", response));
    }
}
