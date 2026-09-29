package com.portfolio.agencybanking.wallet.controller;

import com.portfolio.agencybanking.common.dto.ApiResponse;
import com.portfolio.agencybanking.wallet.dto.WalletBalanceResponse;
import com.portfolio.agencybanking.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static com.portfolio.agencybanking.common.config.OpenApiConfig.BEARER_AUTH;

@RestController
@RequestMapping("/api/wallets")
@RequiredArgsConstructor
@Tag(name = "Wallet", description = "Wallet balance lookup APIs")
@SecurityRequirement(name = BEARER_AUTH)
public class WalletController {

    private final WalletService walletService;

    @GetMapping("/{id}/balance")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get wallet balance", description = "Expected role: ADMIN. Retrieves wallet balances by wallet UUID.")
    public ResponseEntity<ApiResponse<WalletBalanceResponse>> getWalletBalance(@PathVariable UUID id) {
        WalletBalanceResponse response = walletService.getWalletBalance(id);
        return ResponseEntity.ok(ApiResponse.success("Wallet balance retrieved", response));
    }

    @GetMapping("/account/{accountNumber}/balance")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get wallet balance by account number", description = "Expected role: ADMIN. Retrieves wallet balances for an account number.")
    public ResponseEntity<ApiResponse<WalletBalanceResponse>> getWalletBalanceByAccountNumber(
            @PathVariable String accountNumber
    ) {
        WalletBalanceResponse response = walletService.getWalletBalanceByAccountNumber(accountNumber);
        return ResponseEntity.ok(ApiResponse.success("Wallet balance retrieved", response));
    }
}
