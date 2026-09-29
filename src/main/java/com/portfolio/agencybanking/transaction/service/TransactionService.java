package com.portfolio.agencybanking.transaction.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.ledger.service.LedgerService;
import com.portfolio.agencybanking.transaction.dto.DepositRequest;
import com.portfolio.agencybanking.transaction.dto.TransactionResponse;
import com.portfolio.agencybanking.transaction.dto.TransferRequest;
import com.portfolio.agencybanking.transaction.dto.WithdrawalRequest;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.repository.UserRepository;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransactionService {

    private static final String DEFAULT_CURRENCY = "NGN";
    private static final int MAX_REFERENCE_ATTEMPTS = 10;

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final WalletRepository walletRepository;
    private final UserRepository userRepository;
    private final LedgerService ledgerService;
    private final AuditService auditService;

    @Transactional
    public TransactionResponse deposit(String authenticatedEmail, DepositRequest request) {
        return transactionRepository.findByIdempotencyKey(request.idempotencyKey())
                .map(this::toResponse)
                .orElseGet(() -> processDeposit(authenticatedEmail, request));
    }

    @Transactional
    public TransactionResponse withdraw(String authenticatedEmail, WithdrawalRequest request) {
        return transactionRepository.findByIdempotencyKey(request.idempotencyKey())
                .map(this::toResponse)
                .orElseGet(() -> processWithdrawal(authenticatedEmail, request));
    }

    @Transactional
    public TransactionResponse transfer(String authenticatedEmail, TransferRequest request) {
        return transactionRepository.findByIdempotencyKey(request.idempotencyKey())
                .map(this::toResponse)
                .orElseGet(() -> processTransfer(authenticatedEmail, request));
    }

    @Transactional(readOnly = true)
    public TransactionResponse getTransactionByReference(String reference) {
        return transactionRepository.findByReference(reference)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));
    }

    @Transactional(readOnly = true)
    public TransactionResponse getTransactionByReference(String authenticatedEmail, String reference) {
        User user = getAuthenticatedUser(authenticatedEmail);
        Transaction transaction = transactionRepository.findByReference(reference)
                .orElseThrow(() -> new IllegalArgumentException("Transaction not found"));

        if (user.getRole() != Role.ADMIN && !user.getId().equals(transaction.getInitiatedByUserId())) {
            throw new AccessDeniedException("Transaction does not belong to authenticated user");
        }

        return toResponse(transaction);
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> getTransactionHistory(String authenticatedEmail) {
        User user = getAuthenticatedUser(authenticatedEmail);

        return transactionRepository.findByInitiatedByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private TransactionResponse processDeposit(String authenticatedEmail, DepositRequest request) {
        User user = getAuthenticatedUser(authenticatedEmail);
        BigDecimal amount = validateAmount(request.amount());
        Account destinationAccount = getAccount(request.accountNumber(), "Destination account not found");
        String currency = validateCurrency(request.currency(), destinationAccount);
        Wallet destinationWallet = getWallet(destinationAccount);

        Transaction transaction = createPendingTransaction(
                request.idempotencyKey(),
                TransactionType.DEPOSIT,
                null,
                destinationAccount,
                amount,
                currency,
                request.description(),
                user.getId()
        );

        destinationWallet.setAvailableBalance(destinationWallet.getAvailableBalance().add(amount));
        destinationWallet.setLedgerBalance(destinationWallet.getLedgerBalance().add(amount));
        walletRepository.save(destinationWallet);

        ledgerService.recordDeposit(transaction);

        transaction.setStatus(TransactionStatus.SUCCESSFUL);
        transaction.setCompletedAt(Instant.now());
        Transaction savedTransaction = transactionRepository.save(transaction);
        auditService.record(
                user.getId(),
                "DEPOSIT_COMPLETED",
                "TRANSACTION",
                savedTransaction.getId().toString(),
                transactionMetadata(savedTransaction)
        );
        return toResponse(savedTransaction);
    }

    private TransactionResponse processWithdrawal(String authenticatedEmail, WithdrawalRequest request) {
        User user = getAuthenticatedUser(authenticatedEmail);
        BigDecimal amount = validateAmount(request.amount());
        Account sourceAccount = getAccount(request.accountNumber(), "Source account not found");
        String currency = validateCurrency(request.currency(), sourceAccount);
        Wallet sourceWallet = getWallet(sourceAccount);

        Transaction transaction = createPendingTransaction(
                request.idempotencyKey(),
                TransactionType.WITHDRAWAL,
                sourceAccount,
                null,
                amount,
                currency,
                request.description(),
                user.getId()
        );

        debit(sourceWallet, amount);
        walletRepository.save(sourceWallet);

        ledgerService.recordWithdrawal(transaction);

        transaction.setStatus(TransactionStatus.SUCCESSFUL);
        transaction.setCompletedAt(Instant.now());
        Transaction savedTransaction = transactionRepository.save(transaction);
        auditService.record(
                user.getId(),
                "WITHDRAWAL_COMPLETED",
                "TRANSACTION",
                savedTransaction.getId().toString(),
                transactionMetadata(savedTransaction)
        );
        return toResponse(savedTransaction);
    }

    private TransactionResponse processTransfer(String authenticatedEmail, TransferRequest request) {
        User user = getAuthenticatedUser(authenticatedEmail);

        try {
            BigDecimal amount = validateAmount(request.amount());
            Account sourceAccount = getAccount(request.sourceAccountNumber(), "Source account not found");
            Account destinationAccount = getAccount(request.destinationAccountNumber(), "Destination account not found");

            if (sourceAccount.getId().equals(destinationAccount.getId())) {
                throw new IllegalArgumentException("Source and destination accounts must be different");
            }

            String currency = validateCurrency(request.currency(), sourceAccount);
            validateSameCurrency(sourceAccount, destinationAccount);
            Wallet sourceWallet = getWallet(sourceAccount);
            Wallet destinationWallet = getWallet(destinationAccount);

            Transaction transaction = createPendingTransaction(
                    request.idempotencyKey(),
                    TransactionType.TRANSFER,
                    sourceAccount,
                    destinationAccount,
                    amount,
                    currency,
                    request.description(),
                    user.getId()
            );

            debit(sourceWallet, amount);
            destinationWallet.setAvailableBalance(destinationWallet.getAvailableBalance().add(amount));
            destinationWallet.setLedgerBalance(destinationWallet.getLedgerBalance().add(amount));

            walletRepository.save(sourceWallet);
            walletRepository.save(destinationWallet);

            ledgerService.recordTransfer(transaction);

            transaction.setStatus(TransactionStatus.SUCCESSFUL);
            transaction.setCompletedAt(Instant.now());
            Transaction savedTransaction = transactionRepository.save(transaction);
            auditService.record(
                    user.getId(),
                    "TRANSFER_COMPLETED",
                    "TRANSACTION",
                    savedTransaction.getId().toString(),
                    transactionMetadata(savedTransaction)
            );
            return toResponse(savedTransaction);
        } catch (RuntimeException exception) {
            auditService.record(
                    user.getId(),
                    "TRANSFER_FAILED",
                    "TRANSFER_REQUEST",
                    request.idempotencyKey(),
                    "{\"reason\":\"" + exception.getMessage() + "\"}"
            );
            throw exception;
        }
    }

    private Transaction createPendingTransaction(
            String idempotencyKey,
            TransactionType type,
            Account sourceAccount,
            Account destinationAccount,
            BigDecimal amount,
            String currency,
            String description,
            UUID initiatedByUserId
    ) {
        Transaction transaction = Transaction.builder()
                .reference(generateReference())
                .idempotencyKey(idempotencyKey)
                .type(type)
                .status(TransactionStatus.PENDING)
                .sourceAccount(sourceAccount)
                .destinationAccount(destinationAccount)
                .amount(amount)
                .currency(currency)
                .description(StringUtils.hasText(description) ? description.trim() : null)
                .initiatedByUserId(initiatedByUserId)
                .build();

        return transactionRepository.save(transaction);
    }

    private User getAuthenticatedUser(String authenticatedEmail) {
        return userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
    }

    private Account getAccount(String accountNumber, String message) {
        return accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new IllegalArgumentException(message));
    }

    private Wallet getWallet(Account account) {
        return walletRepository.findByAccountIdForUpdate(account.getId())
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found for account"));
    }

    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }

        return amount;
    }

    private String validateCurrency(String requestedCurrency, Account account) {
        String currency = StringUtils.hasText(requestedCurrency)
                ? requestedCurrency.trim().toUpperCase()
                : DEFAULT_CURRENCY;

        if (!account.getCurrency().equals(currency)) {
            throw new IllegalArgumentException("Currency does not match account currency");
        }

        return currency;
    }

    private void validateSameCurrency(Account sourceAccount, Account destinationAccount) {
        if (!sourceAccount.getCurrency().equals(destinationAccount.getCurrency())) {
            throw new IllegalArgumentException("Source and destination accounts must use the same currency");
        }
    }

    private void debit(Wallet wallet, BigDecimal amount) {
        BigDecimal newAvailableBalance = wallet.getAvailableBalance().subtract(amount);
        BigDecimal newLedgerBalance = wallet.getLedgerBalance().subtract(amount);

        if (newAvailableBalance.signum() < 0 || newLedgerBalance.signum() < 0) {
            throw new IllegalArgumentException("Insufficient balance");
        }

        wallet.setAvailableBalance(newAvailableBalance);
        wallet.setLedgerBalance(newLedgerBalance);
    }

    private String generateReference() {
        for (int attempt = 0; attempt < MAX_REFERENCE_ATTEMPTS; attempt++) {
            String reference = "TXN-" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 16)
                    .toUpperCase();

            if (!transactionRepository.existsByReference(reference)) {
                return reference;
            }
        }

        throw new IllegalStateException("Could not generate a unique transaction reference");
    }

    private String transactionMetadata(Transaction transaction) {
        return "{\"reference\":\"" + transaction.getReference()
                + "\",\"type\":\"" + transaction.getType().name()
                + "\",\"amount\":\"" + transaction.getAmount()
                + "\",\"currency\":\"" + transaction.getCurrency() + "\"}";
    }

    private TransactionResponse toResponse(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getReference(),
                transaction.getType(),
                transaction.getStatus(),
                transaction.getSourceAccount() == null ? null : transaction.getSourceAccount().getAccountNumber(),
                transaction.getDestinationAccount() == null ? null : transaction.getDestinationAccount().getAccountNumber(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getDescription(),
                transaction.getInitiatedByUserId(),
                transaction.getFailureReason(),
                transaction.getCreatedAt(),
                transaction.getCompletedAt()
        );
    }
}
