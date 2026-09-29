package com.portfolio.agencybanking.integration.fineract.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.integration.fineract.client.FineractClient;
import com.portfolio.agencybanking.integration.fineract.client.FineractIntegrationException;
import com.portfolio.agencybanking.integration.fineract.dto.FineractAccountRequest;
import com.portfolio.agencybanking.integration.fineract.dto.FineractAccountResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FineractAccountService {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String LOCALE = "en";

    private final FineractClient fineractClient;
    private final AccountRepository accountRepository;
    private final AuditService auditService;

    @Transactional
    public FineractAccountResponse createAccount(UUID accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));

        if (account.getFineractAccountId() != null) {
            return new FineractAccountResponse(account.getFineractAccountId(), account.getFineractAccountId(), null);
        }

        try {
            FineractAccountResponse response = fineractClient.post(
                    "/savingsaccounts",
                    toRequest(account),
                    FineractAccountResponse.class
            );
            Long fineractAccountId = requireExternalId(response.externalId(), "Fineract account ID missing");
            account.setFineractAccountId(fineractAccountId);
            accountRepository.save(account);
            auditService.record(
                    account.getCustomer().getUser().getId(),
                    "FINERACT_ACCOUNT_CREATED",
                    "ACCOUNT",
                    account.getId().toString(),
                    "{\"fineractAccountId\":" + fineractAccountId + "}"
            );
            return response;
        } catch (RuntimeException exception) {
            auditService.record(
                    account.getCustomer().getUser().getId(),
                    "FINERACT_REQUEST_FAILED",
                    "ACCOUNT",
                    account.getId().toString(),
                    "{\"operation\":\"CREATE_ACCOUNT\"}"
            );
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public FineractAccountResponse getAccount(Long fineractAccountId) {
        return fineractClient.get("/savingsaccounts/" + fineractAccountId, FineractAccountResponse.class);
    }

    FineractAccountRequest toRequest(Account account) {
        Long fineractCustomerId = account.getCustomer().getFineractCustomerId();
        if (fineractCustomerId == null) {
            throw new IllegalArgumentException("Customer must be created in Fineract before account creation");
        }

        return new FineractAccountRequest(
                fineractCustomerId,
                fineractClient.properties().savingsProductId(),
                account.getAccountNumber(),
                LocalDate.now().format(DateTimeFormatter.ofPattern(DATE_FORMAT)),
                DATE_FORMAT,
                LOCALE
        );
    }

    private Long requireExternalId(Long externalId, String message) {
        if (externalId == null) {
            throw new FineractIntegrationException(message);
        }

        return externalId;
    }
}
