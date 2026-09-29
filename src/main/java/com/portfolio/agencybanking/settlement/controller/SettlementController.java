package com.portfolio.agencybanking.settlement.controller;

import com.portfolio.agencybanking.common.dto.ApiResponse;
import com.portfolio.agencybanking.settlement.dto.CreateSettlementBatchRequest;
import com.portfolio.agencybanking.settlement.dto.SettlementEntryResponse;
import com.portfolio.agencybanking.settlement.dto.SettlementSummaryResponse;
import com.portfolio.agencybanking.settlement.service.SettlementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.portfolio.agencybanking.common.config.OpenApiConfig.BEARER_AUTH;

@RestController
@RequestMapping("/api/settlements")
@RequiredArgsConstructor
@Tag(name = "Settlement", description = "Admin settlement calculation and tracking APIs")
@SecurityRequirement(name = BEARER_AUTH)
public class SettlementController {

    private final SettlementService settlementService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create settlement batch", description = "Expected role: ADMIN. Calculates settlement entries for eligible successful transactions.")
    public ResponseEntity<ApiResponse<SettlementSummaryResponse>> createSettlement(
            @Valid @RequestBody CreateSettlementBatchRequest request
    ) {
        SettlementSummaryResponse response = settlementService.createSettlementBatch(
                request.settlementDate(),
                request.startInclusive(),
                request.endInclusive()
        );
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Settlement batch created", response));
    }

    @GetMapping("/{batchReference}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get settlement batch", description = "Expected role: ADMIN. Retrieves settlement batch summary by reference.")
    public ResponseEntity<ApiResponse<SettlementSummaryResponse>> getSettlement(@PathVariable String batchReference) {
        SettlementSummaryResponse response = settlementService.getBatch(batchReference);
        return ResponseEntity.ok(ApiResponse.success("Settlement batch retrieved", response));
    }

    @GetMapping("/{batchReference}/entries")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get settlement entries", description = "Expected role: ADMIN. Lists settlement entries for a batch.")
    public ResponseEntity<ApiResponse<List<SettlementEntryResponse>>> getSettlementEntries(@PathVariable String batchReference) {
        List<SettlementEntryResponse> response = settlementService.getBatchEntries(batchReference);
        return ResponseEntity.ok(ApiResponse.success("Settlement entries retrieved", response));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List settlement batches", description = "Expected role: ADMIN. Lists settlement batches newest first.")
    public ResponseEntity<ApiResponse<List<SettlementSummaryResponse>>> getSettlements() {
        List<SettlementSummaryResponse> response = settlementService.getBatches();
        return ResponseEntity.ok(ApiResponse.success("Settlement batches retrieved", response));
    }
}
