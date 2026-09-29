package com.portfolio.agencybanking.ledger.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
import com.portfolio.agencybanking.ledger.entity.LedgerEntry;
import com.portfolio.agencybanking.ledger.entity.LedgerEntryType;
import com.portfolio.agencybanking.ledger.repository.LedgerEntryRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LedgerServiceTest {

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @Mock
    private AccountRepository accountRepository;

    private LedgerService ledgerService;

    @BeforeEach
    void setUp() {
        ledgerService = new LedgerService(ledgerEntryRepository, accountRepository);
        ReflectionTestUtils.setField(ledgerService, "clearingAccountNumber", "999999999999");
    }

    @Test
    void transferCreatesExactlyTwoBalancedLedgerEntries() {
        Account sourceAccount = account("100000000001", AccountType.SAVINGS);
        Account destinationAccount = account("100000000002", AccountType.SAVINGS);
        Transaction transaction = transaction(TransactionType.TRANSFER, sourceAccount, destinationAccount);

        when(ledgerEntryRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<LedgerEntry> entries = ledgerService.recordTransfer(transaction);

        assertThat(entries).hasSize(2);
        assertThat(entries)
                .extracting(LedgerEntry::getEntryType)
                .containsExactly(LedgerEntryType.DEBIT, LedgerEntryType.CREDIT);
        assertThat(total(entries, LedgerEntryType.DEBIT)).isEqualByComparingTo(total(entries, LedgerEntryType.CREDIT));
    }

    @Test
    void transferDebitEqualsCredit() {
        Account sourceAccount = account("100000000001", AccountType.SAVINGS);
        Account destinationAccount = account("100000000002", AccountType.SAVINGS);
        Transaction transaction = transaction(TransactionType.TRANSFER, sourceAccount, destinationAccount);

        when(ledgerEntryRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<LedgerEntry> entries = ledgerService.recordTransfer(transaction);

        assertThat(total(entries, LedgerEntryType.DEBIT)).isEqualByComparingTo("5000.00");
        assertThat(total(entries, LedgerEntryType.CREDIT)).isEqualByComparingTo("5000.00");
    }

    @Test
    void failedTransferCreatesNoPartialLedgerEntries() {
        Account sourceAccount = account("100000000001", AccountType.SAVINGS);
        Transaction transaction = transaction(TransactionType.TRANSFER, sourceAccount, null);

        assertThatThrownBy(() -> ledgerService.recordTransfer(transaction))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Destination account is required for transfer ledger entries");

        verify(ledgerEntryRepository, never()).saveAll(anyList());
    }

    @Test
    void ledgerEntriesUseBigDecimalAmounts() {
        Account sourceAccount = account("100000000001", AccountType.SAVINGS);
        Account destinationAccount = account("100000000002", AccountType.SAVINGS);
        Transaction transaction = transaction(TransactionType.TRANSFER, sourceAccount, destinationAccount);

        when(ledgerEntryRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<LedgerEntry> entries = ledgerService.recordTransfer(transaction);

        assertThat(entries.getFirst().getAmount()).isInstanceOf(BigDecimal.class);
        assertThat(entries.getFirst().getAmount()).isEqualByComparingTo("5000.00");
    }

    @Test
    void ledgerLookupByTransactionWorks() {
        UUID transactionId = UUID.randomUUID();
        List<LedgerEntry> entries = List.of(ledgerEntry());

        when(ledgerEntryRepository.findByTransactionId(transactionId)).thenReturn(entries);

        assertThat(ledgerService.getEntriesByTransactionId(transactionId)).isEqualTo(entries);
    }

    @Test
    void ledgerLookupByAccountWorks() {
        UUID accountId = UUID.randomUUID();
        List<LedgerEntry> entries = List.of(ledgerEntry());

        when(ledgerEntryRepository.findByAccountId(accountId)).thenReturn(entries);

        assertThat(ledgerService.getEntriesByAccountId(accountId)).isEqualTo(entries);
    }

    @Test
    void depositCreatesBalancedEntriesUsingClearingAccount() {
        Account clearingAccount = account("999999999999", AccountType.SETTLEMENT);
        Account destinationAccount = account("100000000002", AccountType.SAVINGS);
        Transaction transaction = transaction(TransactionType.DEPOSIT, null, destinationAccount);

        when(accountRepository.findByAccountNumber("999999999999")).thenReturn(Optional.of(clearingAccount));
        when(ledgerEntryRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        ledgerService.recordDeposit(transaction);

        ArgumentCaptor<List<LedgerEntry>> entriesCaptor = ArgumentCaptor.forClass(List.class);
        verify(ledgerEntryRepository).saveAll(entriesCaptor.capture());
        List<LedgerEntry> entries = entriesCaptor.getValue();

        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).getAccount()).isEqualTo(clearingAccount);
        assertThat(entries.get(0).getEntryType()).isEqualTo(LedgerEntryType.DEBIT);
        assertThat(entries.get(1).getAccount()).isEqualTo(destinationAccount);
        assertThat(entries.get(1).getEntryType()).isEqualTo(LedgerEntryType.CREDIT);
        assertThat(total(entries, LedgerEntryType.DEBIT)).isEqualByComparingTo(total(entries, LedgerEntryType.CREDIT));
    }

    @Test
    void withdrawalCreatesBalancedEntriesUsingClearingAccount() {
        Account sourceAccount = account("100000000001", AccountType.SAVINGS);
        Account clearingAccount = account("999999999999", AccountType.SETTLEMENT);
        Transaction transaction = transaction(TransactionType.WITHDRAWAL, sourceAccount, null);

        when(accountRepository.findByAccountNumber("999999999999")).thenReturn(Optional.of(clearingAccount));
        when(ledgerEntryRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<LedgerEntry> entries = ledgerService.recordWithdrawal(transaction);

        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).getAccount()).isEqualTo(sourceAccount);
        assertThat(entries.get(0).getEntryType()).isEqualTo(LedgerEntryType.DEBIT);
        assertThat(entries.get(1).getAccount()).isEqualTo(clearingAccount);
        assertThat(entries.get(1).getEntryType()).isEqualTo(LedgerEntryType.CREDIT);
        assertThat(total(entries, LedgerEntryType.DEBIT)).isEqualByComparingTo(total(entries, LedgerEntryType.CREDIT));
    }

    private BigDecimal total(List<LedgerEntry> entries, LedgerEntryType entryType) {
        return entries.stream()
                .filter(entry -> entry.getEntryType() == entryType)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private LedgerEntry ledgerEntry() {
        Account account = account("100000000001", AccountType.SAVINGS);
        Transaction transaction = transaction(TransactionType.DEPOSIT, null, account);

        return LedgerEntry.builder()
                .id(UUID.randomUUID())
                .transaction(transaction)
                .account(account)
                .entryType(LedgerEntryType.CREDIT)
                .amount(new BigDecimal("5000.00"))
                .currency("NGN")
                .createdAt(Instant.now())
                .build();
    }

    private Transaction transaction(TransactionType type, Account sourceAccount, Account destinationAccount) {
        Instant now = Instant.now();

        return Transaction.builder()
                .id(UUID.randomUUID())
                .reference("TXN-ABC123DEF4567890")
                .idempotencyKey(UUID.randomUUID().toString())
                .type(type)
                .status(TransactionStatus.PENDING)
                .sourceAccount(sourceAccount)
                .destinationAccount(destinationAccount)
                .amount(new BigDecimal("5000.00"))
                .currency("NGN")
                .description("Test transaction")
                .initiatedByUserId(UUID.randomUUID())
                .createdAt(now)
                .build();
    }

    private Account account(String accountNumber, AccountType accountType) {
        Instant now = Instant.now();
        User user = User.builder()
                .id(UUID.randomUUID())
                .email(accountNumber + "@example.com")
                .phoneNumber("08012345678")
                .passwordHash("hashed-password")
                .role(Role.CUSTOMER)
                .status(UserStatus.ACTIVE)
                .build();
        Customer customer = Customer.builder()
                .id(UUID.randomUUID())
                .user(user)
                .customerNumber("CUS-" + accountNumber)
                .firstName("Test")
                .lastName("User")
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
                .accountType(accountType)
                .currency("NGN")
                .status(AccountStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }
}
