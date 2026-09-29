package com.portfolio.agencybanking.integration.fineract.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.integration.fineract.client.FineractClient;
import com.portfolio.agencybanking.integration.fineract.client.FineractIntegrationException;
import com.portfolio.agencybanking.integration.fineract.dto.FineractTransactionRequest;
import com.portfolio.agencybanking.integration.fineract.dto.FineractTransactionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FineractTransactionService {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String LOCALE = "en";

    private final FineractClient fineractClient;
    private final AccountRepository accountRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public FineractTransactionResponse postDeposit(UUID accountId, BigDecimal amount, String note) {
        return postTransaction(accountId, amount, note, "deposit");
    }

    @Transactional(readOnly = true)
    public FineractTransactionResponse postWithdrawal(UUID accountId, BigDecimal amount, String note) {
        return postTransaction(accountId, amount, note, "withdrawal");
    }

    private FineractTransactionResponse postTransaction(UUID accountId, BigDecimal amount, String note, String command) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));

        if (account.getFineractAccountId() == null) {
            throw new IllegalArgumentException("Account must be created in Fineract before posting transactions");
        }

        try {
            FineractTransactionResponse response = fineractClient.post(
                    "/savingsaccounts/" + account.getFineractAccountId() + "/transactions?command=" + command,
                    toRequest(amount, note),
                    FineractTransactionResponse.class
            );
            if (response.externalId() == null) {
                throw new FineractIntegrationException("Fineract transaction ID missing");
            }
            auditService.record(
                    account.getCustomer().getUser().getId(),
                    "FINERACT_TRANSACTION_POSTED",
                    "ACCOUNT",
                    account.getId().toString(),
                    "{\"command\":\"" + command + "\",\"fineractTransactionId\":" + response.externalId() + "}"
            );
            return response;
        } catch (RuntimeException exception) {
            auditService.record(
                    account.getCustomer().getUser().getId(),
                    "FINERACT_REQUEST_FAILED",
                    "ACCOUNT",
                    account.getId().toString(),
                    "{\"operation\":\"POST_" + command.toUpperCase() + "\"}"
            );
            throw exception;
        }
    }

    FineractTransactionRequest toRequest(BigDecimal amount, String note) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }

        return new FineractTransactionRequest(
                LocalDate.now().format(DateTimeFormatter.ofPattern(DATE_FORMAT)),
                amount,
                null,
                note,
                DATE_FORMAT,
                LOCALE
        );
    }
}
