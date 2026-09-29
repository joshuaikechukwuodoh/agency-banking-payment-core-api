package com.portfolio.agencybanking.transaction.controller;

import com.portfolio.agencybanking.common.dto.ApiResponse;
import com.portfolio.agencybanking.transaction.dto.DepositRequest;
import com.portfolio.agencybanking.transaction.dto.TransactionResponse;
import com.portfolio.agencybanking.transaction.dto.TransferRequest;
import com.portfolio.agencybanking.transaction.dto.WithdrawalRequest;
import com.portfolio.agencybanking.transaction.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequiredArgsConstructor
@Tag(name = "Transaction", description = "Deposit, withdrawal, transfer, and transaction history APIs")
@SecurityRequirement(name = BEARER_AUTH)
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping("/api/deposits")
    @Operation(summary = "Process deposit", description = "Authenticated users only. Credits a destination account and records ledger entries.")
    public ResponseEntity<ApiResponse<TransactionResponse>> deposit(
            @Valid @RequestBody DepositRequest request,
            Authentication authentication
    ) {
        TransactionResponse response = transactionService.deposit(authentication.getName(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Deposit processed", response));
    }

    @PostMapping("/api/withdrawals")
    @Operation(summary = "Process withdrawal", description = "Authenticated users only. Debits a source account and records ledger entries.")
    public ResponseEntity<ApiResponse<TransactionResponse>> withdraw(
            @Valid @RequestBody WithdrawalRequest request,
            Authentication authentication
    ) {
        TransactionResponse response = transactionService.withdraw(authentication.getName(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Withdrawal processed", response));
    }

    @PostMapping("/api/transfers")
    @Operation(summary = "Process transfer", description = "Authenticated users only. Moves funds between accounts and records balanced ledger entries.")
    public ResponseEntity<ApiResponse<TransactionResponse>> transfer(
            @Valid @RequestBody TransferRequest request,
            Authentication authentication
    ) {
        TransactionResponse response = transactionService.transfer(authentication.getName(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Transfer processed", response));
    }

    @GetMapping("/api/transactions")
    @Operation(summary = "List my transactions", description = "Authenticated users only. Returns transaction history for the current user.")
    public ResponseEntity<ApiResponse<List<TransactionResponse>>> getTransactions(Authentication authentication) {
        List<TransactionResponse> response = transactionService.getTransactionHistory(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Transactions retrieved", response));
    }

    @GetMapping("/api/transactions/{reference}")
    @Operation(summary = "Get transaction by reference", description = "Authenticated users only. Retrieves a transaction by its business reference.")
    public ResponseEntity<ApiResponse<TransactionResponse>> getTransaction(
            @PathVariable String reference,
            Authentication authentication
    ) {
        TransactionResponse response = transactionService.getTransactionByReference(authentication.getName(), reference);
        return ResponseEntity.ok(ApiResponse.success("Transaction retrieved", response));
    }
}
