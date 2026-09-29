package com.portfolio.agencybanking.account.service;

import com.portfolio.agencybanking.account.dto.AccountResponse;
import com.portfolio.agencybanking.account.dto.CreateAccountRequest;
import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.repository.CustomerRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountService {

    private static final String DEFAULT_CURRENCY = "NGN";
    private static final int MAX_ACCOUNT_NUMBER_ATTEMPTS = 10;

    private final AccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @Transactional
    public AccountResponse createAccount(String authenticatedEmail, CreateAccountRequest request) {
        User user = getAuthenticatedUser(authenticatedEmail);

        if (user.getRole() != Role.CUSTOMER) {
            throw new AccessDeniedException("Only customer users can create accounts");
        }

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Customer profile not found"));
        String currency = normalizeCurrency(request.currency());

        if (accountRepository.existsByCustomerIdAndAccountTypeAndCurrency(
                customer.getId(),
                request.accountType(),
                currency
        )) {
            throw new IllegalArgumentException("Customer already has this account type for the currency");
        }

        Account account = Account.builder()
                .customer(customer)
                .accountNumber(generateAccountNumber())
                .accountType(request.accountType())
                .currency(currency)
                .status(AccountStatus.ACTIVE)
                .build();

        Account savedAccount = accountRepository.save(account);
        auditService.record(
                user.getId(),
                "ACCOUNT_CREATED",
                "ACCOUNT",
                savedAccount.getId().toString(),
                "{\"accountNumber\":\"" + savedAccount.getAccountNumber()
                        + "\",\"accountType\":\"" + savedAccount.getAccountType().name()
                        + "\",\"currency\":\"" + savedAccount.getCurrency() + "\"}"
        );

        return toResponse(savedAccount);
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccountById(UUID id) {
        return accountRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccountByAccountNumber(String accountNumber) {
        return accountRepository.findByAccountNumber(accountNumber)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getCurrentCustomerAccounts(String authenticatedEmail) {
        User user = getAuthenticatedUser(authenticatedEmail);

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Customer profile not found"));

        return accountRepository.findByCustomerId(customer.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        return userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
    }

    private String normalizeCurrency(String currency) {
        return StringUtils.hasText(currency) ? currency.trim().toUpperCase() : DEFAULT_CURRENCY;
    }

    private String generateAccountNumber() {
        for (int attempt = 0; attempt < MAX_ACCOUNT_NUMBER_ATTEMPTS; attempt++) {
            String accountNumber = "10" + Math.abs(UUID.randomUUID().getMostSignificantBits());
            accountNumber = accountNumber.substring(0, Math.min(accountNumber.length(), 12));

            if (!accountRepository.existsByAccountNumber(accountNumber)) {
                return accountNumber;
            }
        }

        throw new IllegalStateException("Could not generate a unique account number");
    }

    private AccountResponse toResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getAccountType(),
                account.getCurrency(),
                account.getStatus(),
                account.getCustomer().getId(),
                account.getCustomer().getCustomerNumber(),
                account.getCreatedAt()
        );
    }
}
