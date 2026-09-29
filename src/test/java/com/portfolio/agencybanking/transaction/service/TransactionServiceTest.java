package com.portfolio.agencybanking.transaction.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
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
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.user.repository.UserRepository;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private LedgerService ledgerService;

    @Mock
    private AuditService auditService;

    private TransactionService transactionService;

    @BeforeEach
    void setUp() {
        transactionService = new TransactionService(
                transactionRepository,
                accountRepository,
                walletRepository,
                userRepository,
                ledgerService,
                auditService
        );
    }

    @Test
    void depositCreditsDestinationWallet() {
        User user = user();
        Account account = account("100000000001");
        Wallet wallet = wallet(account, "100.00");
        DepositRequest request = new DepositRequest(
                account.getAccountNumber(),
                new BigDecimal("50.00"),
                "NGN",
                "Cash deposit",
                "deposit-key"
        );

        when(transactionRepository.findByIdempotencyKey("deposit-key")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(accountRepository.findByAccountNumber(account.getAccountNumber())).thenReturn(Optional.of(account));
        when(walletRepository.findByAccountIdForUpdate(account.getId())).thenReturn(Optional.of(wallet));
        when(transactionRepository.existsByReference(any(String.class))).thenReturn(false);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        TransactionResponse response = transactionService.deposit(user.getEmail(), request);

        assertThat(response.status()).isEqualTo(TransactionStatus.SUCCESSFUL);
        assertThat(response.type()).isEqualTo(TransactionType.DEPOSIT);
        assertThat(wallet.getAvailableBalance()).isEqualByComparingTo("150.00");
        assertThat(wallet.getLedgerBalance()).isEqualByComparingTo("150.00");
        verify(walletRepository).save(wallet);
        verify(ledgerService).recordDeposit(any(Transaction.class));
        verify(auditService).record(
                user.getId(),
                "DEPOSIT_COMPLETED",
                "TRANSACTION",
                response.id().toString(),
                "{\"reference\":\"" + response.reference()
                        + "\",\"type\":\"DEPOSIT\",\"amount\":\"50.00\",\"currency\":\"NGN\"}"
        );
    }

    @Test
    void withdrawalDebitsSourceWallet() {
        User user = user();
        Account account = account("100000000001");
        Wallet wallet = wallet(account, "100.00");
        WithdrawalRequest request = new WithdrawalRequest(
                account.getAccountNumber(),
                new BigDecimal("40.00"),
                "NGN",
                "ATM withdrawal",
                "withdraw-key"
        );

        when(transactionRepository.findByIdempotencyKey("withdraw-key")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(accountRepository.findByAccountNumber(account.getAccountNumber())).thenReturn(Optional.of(account));
        when(walletRepository.findByAccountIdForUpdate(account.getId())).thenReturn(Optional.of(wallet));
        when(transactionRepository.existsByReference(any(String.class))).thenReturn(false);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        TransactionResponse response = transactionService.withdraw(user.getEmail(), request);

        assertThat(response.status()).isEqualTo(TransactionStatus.SUCCESSFUL);
        assertThat(response.type()).isEqualTo(TransactionType.WITHDRAWAL);
        assertThat(wallet.getAvailableBalance()).isEqualByComparingTo("60.00");
        assertThat(wallet.getLedgerBalance()).isEqualByComparingTo("60.00");
        verify(walletRepository).save(wallet);
        verify(ledgerService).recordWithdrawal(any(Transaction.class));
        verify(auditService).record(
                user.getId(),
                "WITHDRAWAL_COMPLETED",
                "TRANSACTION",
                response.id().toString(),
                "{\"reference\":\"" + response.reference()
                        + "\",\"type\":\"WITHDRAWAL\",\"amount\":\"40.00\",\"currency\":\"NGN\"}"
        );
    }

    @Test
    void transferMovesMoneyBetweenWallets() {
        User user = user();
        Account sourceAccount = account("100000000001");
        Account destinationAccount = account("100000000002");
        Wallet sourceWallet = wallet(sourceAccount, "100.00");
        Wallet destinationWallet = wallet(destinationAccount, "20.00");
        TransferRequest request = new TransferRequest(
                sourceAccount.getAccountNumber(),
                destinationAccount.getAccountNumber(),
                new BigDecimal("30.00"),
                "NGN",
                "Transfer",
                "transfer-key"
        );

        when(transactionRepository.findByIdempotencyKey("transfer-key")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(accountRepository.findByAccountNumber(sourceAccount.getAccountNumber())).thenReturn(Optional.of(sourceAccount));
        when(accountRepository.findByAccountNumber(destinationAccount.getAccountNumber())).thenReturn(Optional.of(destinationAccount));
        when(walletRepository.findByAccountIdForUpdate(sourceAccount.getId())).thenReturn(Optional.of(sourceWallet));
        when(walletRepository.findByAccountIdForUpdate(destinationAccount.getId())).thenReturn(Optional.of(destinationWallet));
        when(transactionRepository.existsByReference(any(String.class))).thenReturn(false);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        TransactionResponse response = transactionService.transfer(user.getEmail(), request);

        assertThat(response.status()).isEqualTo(TransactionStatus.SUCCESSFUL);
        assertThat(sourceWallet.getAvailableBalance()).isEqualByComparingTo("70.00");
        assertThat(destinationWallet.getAvailableBalance()).isEqualByComparingTo("50.00");
        verify(walletRepository).save(sourceWallet);
        verify(walletRepository).save(destinationWallet);
        verify(ledgerService).recordTransfer(any(Transaction.class));
        verify(auditService).record(
                user.getId(),
                "TRANSFER_COMPLETED",
                "TRANSACTION",
                response.id().toString(),
                "{\"reference\":\"" + response.reference()
                        + "\",\"type\":\"TRANSFER\",\"amount\":\"30.00\",\"currency\":\"NGN\"}"
        );
    }

    @Test
    void transferRejectsInsufficientBalance() {
        User user = user();
        Account sourceAccount = account("100000000001");
        Account destinationAccount = account("100000000002");
        Wallet sourceWallet = wallet(sourceAccount, "10.00");
        Wallet destinationWallet = wallet(destinationAccount, "20.00");
        TransferRequest request = new TransferRequest(
                sourceAccount.getAccountNumber(),
                destinationAccount.getAccountNumber(),
                new BigDecimal("30.00"),
                "NGN",
                "Transfer",
                "transfer-key"
        );

        when(transactionRepository.findByIdempotencyKey("transfer-key")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(accountRepository.findByAccountNumber(sourceAccount.getAccountNumber())).thenReturn(Optional.of(sourceAccount));
        when(accountRepository.findByAccountNumber(destinationAccount.getAccountNumber())).thenReturn(Optional.of(destinationAccount));
        when(walletRepository.findByAccountIdForUpdate(sourceAccount.getId())).thenReturn(Optional.of(sourceWallet));
        when(walletRepository.findByAccountIdForUpdate(destinationAccount.getId())).thenReturn(Optional.of(destinationWallet));
        when(transactionRepository.existsByReference(any(String.class))).thenReturn(false);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));

        assertThatThrownBy(() -> transactionService.transfer(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Insufficient balance");

        verify(walletRepository, never()).save(any(Wallet.class));
        verify(ledgerService, never()).recordTransfer(any(Transaction.class));
        verify(auditService).record(
                user.getId(),
                "TRANSFER_FAILED",
                "TRANSFER_REQUEST",
                "transfer-key",
                "{\"reason\":\"Insufficient balance\"}"
        );
    }

    @Test
    void depositRejectsInvalidAmount() {
        DepositRequest request = new DepositRequest(
                "100000000001",
                BigDecimal.ZERO,
                "NGN",
                null,
                "deposit-key"
        );

        when(transactionRepository.findByIdempotencyKey("deposit-key")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(user()));

        assertThatThrownBy(() -> transactionService.deposit("john@example.com", request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Amount must be greater than zero");

        verify(transactionRepository, never()).save(any(Transaction.class));
    }

    @Test
    void transferRejectsInvalidSourceAccount() {
        User user = user();
        TransferRequest request = new TransferRequest(
                "missing-source",
                "100000000002",
                new BigDecimal("30.00"),
                "NGN",
                "Transfer",
                "transfer-key"
        );

        when(transactionRepository.findByIdempotencyKey("transfer-key")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(accountRepository.findByAccountNumber("missing-source")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.transfer(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Source account not found");

        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void transferRejectsInvalidDestinationAccountWithoutMovingSourceWallet() {
        User user = user();
        Account sourceAccount = account("100000000001");
        TransferRequest request = new TransferRequest(
                sourceAccount.getAccountNumber(),
                "missing-destination",
                new BigDecimal("30.00"),
                "NGN",
                "Transfer",
                "transfer-key"
        );

        when(transactionRepository.findByIdempotencyKey("transfer-key")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(accountRepository.findByAccountNumber(sourceAccount.getAccountNumber())).thenReturn(Optional.of(sourceAccount));
        when(accountRepository.findByAccountNumber("missing-destination")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.transfer(user.getEmail(), request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Destination account not found");

        verify(walletRepository, never()).save(any(Wallet.class));
        verify(ledgerService, never()).recordTransfer(any(Transaction.class));
        verify(transactionRepository, never()).save(any(Transaction.class));
    }

    @Test
    void duplicateIdempotencyKeyReturnsExistingTransaction() {
        Transaction existing = transaction(TransactionType.DEPOSIT);
        DepositRequest request = new DepositRequest(
                "100000000001",
                new BigDecimal("50.00"),
                "NGN",
                "Cash deposit",
                existing.getIdempotencyKey()
        );

        when(transactionRepository.findByIdempotencyKey(existing.getIdempotencyKey())).thenReturn(Optional.of(existing));

        TransactionResponse response = transactionService.deposit("john@example.com", request);

        assertThat(response.reference()).isEqualTo(existing.getReference());
        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void getTransactionByReferenceReturnsTransaction() {
        Transaction transaction = transaction(TransactionType.TRANSFER);
        when(transactionRepository.findByReference(transaction.getReference())).thenReturn(Optional.of(transaction));

        TransactionResponse response = transactionService.getTransactionByReference(transaction.getReference());

        assertThat(response.reference()).isEqualTo(transaction.getReference());
        assertThat(response.status()).isEqualTo(TransactionStatus.SUCCESSFUL);
    }

    @Test
    void getTransactionHistoryReturnsTransactionsForAuthenticatedUser() {
        User user = user();
        Transaction transaction = transaction(TransactionType.DEPOSIT);

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(transactionRepository.findByInitiatedByUserIdOrderByCreatedAtDesc(user.getId()))
                .thenReturn(List.of(transaction));

        List<TransactionResponse> response = transactionService.getTransactionHistory(user.getEmail());

        assertThat(response).hasSize(1);
        assertThat(response.getFirst().reference()).isEqualTo(transaction.getReference());
    }

    private Transaction persisted(Transaction transaction) {
        if (transaction.getId() == null) {
            transaction.setId(UUID.randomUUID());
        }

        if (transaction.getCreatedAt() == null) {
            transaction.setCreatedAt(Instant.now());
        }

        return transaction;
    }

    private User user() {
        return User.builder()
                .id(UUID.randomUUID())
                .email("john@example.com")
                .phoneNumber("08012345678")
                .passwordHash("hashed-password")
                .role(Role.CUSTOMER)
                .status(UserStatus.ACTIVE)
                .build();
    }

    private Account account(String accountNumber) {
        Instant now = Instant.now();
        User user = user();
        Customer customer = Customer.builder()
                .id(UUID.randomUUID())
                .user(user)
                .customerNumber("CUS-ABC123DEF456")
                .firstName("John")
                .lastName("Doe")
                .phoneNumber("08012345678")
                .email(user.getEmail())
                .kycStatus(KycStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();

        return Account.builder()
                .id(UUID.randomUUID())
                .customer(customer)
                .accountNumber(accountNumber)
                .accountType(AccountType.SAVINGS)
                .currency("NGN")
                .status(AccountStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private Wallet wallet(Account account, String balance) {
        Instant now = Instant.now();

        return Wallet.builder()
                .id(UUID.randomUUID())
                .account(account)
                .availableBalance(new BigDecimal(balance))
                .ledgerBalance(new BigDecimal(balance))
                .version(1L)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private Transaction transaction(TransactionType type) {
        Account sourceAccount = type == TransactionType.DEPOSIT ? null : account("100000000001");
        Account destinationAccount = type == TransactionType.WITHDRAWAL ? null : account("100000000002");
        Instant now = Instant.now();

        return Transaction.builder()
                .id(UUID.randomUUID())
                .reference("TXN-ABC123DEF4567890")
                .idempotencyKey("existing-key")
                .type(type)
                .status(TransactionStatus.SUCCESSFUL)
                .sourceAccount(sourceAccount)
                .destinationAccount(destinationAccount)
                .amount(new BigDecimal("50.00"))
                .currency("NGN")
                .description("Existing transaction")
                .initiatedByUserId(UUID.randomUUID())
                .createdAt(now)
                .completedAt(now)
                .build();
    }
}
