package com.portfolio.agencybanking.reversal.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountStatus;
import com.portfolio.agencybanking.account.entity.AccountType;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.customer.entity.Customer;
import com.portfolio.agencybanking.customer.entity.KycStatus;
import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import com.portfolio.agencybanking.iso8583.service.Iso8583Service;
import com.portfolio.agencybanking.ledger.entity.LedgerEntry;
import com.portfolio.agencybanking.ledger.entity.LedgerEntryType;
import com.portfolio.agencybanking.ledger.repository.LedgerEntryRepository;
import com.portfolio.agencybanking.ledger.service.LedgerService;
import com.portfolio.agencybanking.reversal.dto.ReversalResponse;
import com.portfolio.agencybanking.reversal.entity.ReversalRequest;
import com.portfolio.agencybanking.reversal.entity.ReversalStatus;
import com.portfolio.agencybanking.reversal.repository.ReversalRepository;
import com.portfolio.agencybanking.switching.adapter.PaymentSwitch;
import com.portfolio.agencybanking.switching.simulator.SwitchTimeoutException;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReversalServiceTest {

    @Mock
    private ReversalRepository reversalRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private Iso8583Service iso8583Service;

    @Mock
    private PaymentSwitch paymentSwitch;

    @Mock
    private AuditService auditService;

    private LedgerService ledgerService;
    private ReversalService reversalService;

    @BeforeEach
    void setUp() {
        ledgerService = new LedgerService(ledgerEntryRepository, accountRepository);
        ReflectionTestUtils.setField(ledgerService, "clearingAccountNumber", "999999999999");
        reversalService = new ReversalService(
                reversalRepository,
                transactionRepository,
                walletRepository,
                ledgerService,
                iso8583Service,
                paymentSwitch,
                auditService
        );
    }

    @Test
    void successfulTransferReversalMarksReversalSuccessful() {
        TransferFixture fixture = transferFixture();
        stubApprovedReversal(fixture.transaction);

        ReversalResponse response = reversalService.reverseTransaction(fixture.transaction.getId(), "POS timeout");

        assertThat(response.status()).isEqualTo(ReversalStatus.SUCCESSFUL);
        assertThat(response.originalTransactionId()).isEqualTo(fixture.transaction.getId());
        assertThat(response.reversalReference()).startsWith("REV-");
        assertThat(response.switchResponseCode()).isEqualTo("00");
    }

    @Test
    void successfulTransferReversalRestoresWalletBalances() {
        TransferFixture fixture = transferFixture();
        stubApprovedReversal(fixture.transaction);

        reversalService.reverseTransaction(fixture.transaction.getId(), "POS timeout");

        assertThat(fixture.sourceWallet.getAvailableBalance()).isEqualByComparingTo("100.00");
        assertThat(fixture.sourceWallet.getLedgerBalance()).isEqualByComparingTo("100.00");
        assertThat(fixture.destinationWallet.getAvailableBalance()).isEqualByComparingTo("20.00");
        assertThat(fixture.destinationWallet.getLedgerBalance()).isEqualByComparingTo("20.00");
    }

    @Test
    void successfulTransferReversalCreatesReverseLedgerEntries() {
        TransferFixture fixture = transferFixture();
        stubApprovedReversal(fixture.transaction);

        reversalService.reverseTransaction(fixture.transaction.getId(), "POS timeout");

        ArgumentCaptor<List<LedgerEntry>> entriesCaptor = ArgumentCaptor.forClass(List.class);
        verify(ledgerEntryRepository).saveAll(entriesCaptor.capture());
        List<LedgerEntry> entries = entriesCaptor.getValue();

        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).getAccount()).isEqualTo(fixture.sourceAccount);
        assertThat(entries.get(0).getEntryType()).isEqualTo(LedgerEntryType.CREDIT);
        assertThat(entries.get(1).getAccount()).isEqualTo(fixture.destinationAccount);
        assertThat(entries.get(1).getEntryType()).isEqualTo(LedgerEntryType.DEBIT);
    }

    @Test
    void reversalKeepsOriginalLedgerEntriesUnchanged() {
        TransferFixture fixture = transferFixture();
        stubApprovedReversal(fixture.transaction);
        List<LedgerEntry> originalEntries = List.of(
                ledgerEntry(fixture.transaction, fixture.sourceAccount, LedgerEntryType.DEBIT),
                ledgerEntry(fixture.transaction, fixture.destinationAccount, LedgerEntryType.CREDIT)
        );

        reversalService.reverseTransaction(fixture.transaction.getId(), "POS timeout");

        assertThat(originalEntries.get(0).getEntryType()).isEqualTo(LedgerEntryType.DEBIT);
        assertThat(originalEntries.get(1).getEntryType()).isEqualTo(LedgerEntryType.CREDIT);
        verify(ledgerEntryRepository, never()).delete(any(LedgerEntry.class));
    }

    @Test
    void successfulTransferReversalMarksOriginalTransactionReversed() {
        TransferFixture fixture = transferFixture();
        stubApprovedReversal(fixture.transaction);

        reversalService.reverseTransaction(fixture.transaction.getId(), "POS timeout");

        assertThat(fixture.transaction.getStatus()).isEqualTo(TransactionStatus.REVERSED);
        verify(transactionRepository).save(fixture.transaction);
    }

    @Test
    void duplicateSuccessfulReversalReturnsExistingResultWithoutMovingMoneyAgain() {
        TransferFixture fixture = transferFixtureWithoutRepositoryStubs();
        ReversalRequest existingReversal = reversalRequest(fixture.transaction, ReversalStatus.SUCCESSFUL);
        when(reversalRepository.findByOriginalTransactionId(fixture.transaction.getId()))
                .thenReturn(Optional.of(existingReversal));

        ReversalResponse response = reversalService.reverseTransaction(fixture.transaction.getId(), "Duplicate");

        assertThat(response.status()).isEqualTo(ReversalStatus.SUCCESSFUL);
        verify(walletRepository, never()).save(any(Wallet.class));
        verify(ledgerEntryRepository, never()).saveAll(anyList());
        verify(paymentSwitch, never()).sendReversal(any(Iso8583Request.class));
    }

    @Test
    void failedTransactionCannotBeReversed() {
        Transaction transaction = transaction(TransactionType.TRANSFER, TransactionStatus.FAILED, account("100000000001"), account("100000000002"));
        when(reversalRepository.findByOriginalTransactionId(transaction.getId())).thenReturn(Optional.empty());
        when(transactionRepository.findById(transaction.getId())).thenReturn(Optional.of(transaction));

        assertThatThrownBy(() -> reversalService.reverseTransaction(transaction.getId(), "Failed transaction"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Only successful transactions can be reversed");

        verify(paymentSwitch, never()).sendReversal(any(Iso8583Request.class));
    }

    @Test
    void switchDeclineCausesNoBalanceChange() {
        TransferFixture fixture = transferFixtureBeforeSwitchOnly();
        stubSwitchResponse(fixture.transaction, "91", "ISSUER_OR_SWITCH_INOPERATIVE");

        ReversalResponse response = reversalService.reverseTransaction(fixture.transaction.getId(), "Switch unavailable");

        assertThat(response.status()).isEqualTo(ReversalStatus.FAILED);
        assertThat(fixture.sourceWallet.getAvailableBalance()).isEqualByComparingTo("70.00");
        assertThat(fixture.destinationWallet.getAvailableBalance()).isEqualByComparingTo("50.00");
        assertThat(fixture.transaction.getStatus()).isEqualTo(TransactionStatus.SUCCESSFUL);
        verify(ledgerEntryRepository, never()).saveAll(anyList());
    }

    @Test
    void switchTimeoutCausesNoPartialLocalReversal() {
        TransferFixture fixture = transferFixtureBeforeSwitchOnly();
        Iso8583Request isoRequest = isoRequest(fixture.transaction);
        when(iso8583Service.buildFinancialRequest(any(BigDecimal.class), any(String.class), any(String.class), any(String.class)))
                .thenReturn(isoRequest);
        when(paymentSwitch.sendReversal(isoRequest)).thenThrow(new SwitchTimeoutException("Simulated switch timeout"));

        assertThatThrownBy(() -> reversalService.reverseTransaction(fixture.transaction.getId(), "Timeout"))
                .isInstanceOf(SwitchTimeoutException.class)
                .hasMessage("Simulated switch timeout");

        assertThat(fixture.sourceWallet.getAvailableBalance()).isEqualByComparingTo("70.00");
        assertThat(fixture.destinationWallet.getAvailableBalance()).isEqualByComparingTo("50.00");
        verify(walletRepository, never()).save(any(Wallet.class));
        verify(ledgerEntryRepository, never()).saveAll(anyList());
    }

    @Test
    void successfulReversalWritesAuditRecord() {
        TransferFixture fixture = transferFixture();
        stubApprovedReversal(fixture.transaction);

        ReversalResponse response = reversalService.reverseTransaction(fixture.transaction.getId(), "POS timeout");

        verify(auditService).record(
                fixture.transaction.getInitiatedByUserId(),
                "REVERSAL_COMPLETED",
                "REVERSAL",
                response.reversalReference(),
                "{\"transactionReference\":\"" + fixture.transaction.getReference() + "\"}"
        );
    }

    @Test
    void reverseLedgerEntriesRemainBalanced() {
        TransferFixture fixture = transferFixture();
        stubApprovedReversal(fixture.transaction);

        reversalService.reverseTransaction(fixture.transaction.getId(), "POS timeout");

        ArgumentCaptor<List<LedgerEntry>> entriesCaptor = ArgumentCaptor.forClass(List.class);
        verify(ledgerEntryRepository).saveAll(entriesCaptor.capture());
        List<LedgerEntry> entries = entriesCaptor.getValue();

        assertThat(total(entries, LedgerEntryType.DEBIT)).isEqualByComparingTo(total(entries, LedgerEntryType.CREDIT));
    }

    private TransferFixture transferFixture() {
        TransferFixture fixture = transferFixtureWithoutRepositoryStubs();
        when(reversalRepository.findByOriginalTransactionId(fixture.transaction.getId())).thenReturn(Optional.empty());
        when(transactionRepository.findById(fixture.transaction.getId())).thenReturn(Optional.of(fixture.transaction));
        when(reversalRepository.existsByReversalReference(any(String.class))).thenReturn(false);
        when(reversalRepository.save(any(ReversalRequest.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));
        when(walletRepository.findByAccountIdForUpdate(fixture.sourceAccount.getId())).thenReturn(Optional.of(fixture.sourceWallet));
        when(walletRepository.findByAccountIdForUpdate(fixture.destinationAccount.getId())).thenReturn(Optional.of(fixture.destinationWallet));
        when(ledgerEntryRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        return fixture;
    }

    private TransferFixture transferFixtureBeforeSwitchOnly() {
        TransferFixture fixture = transferFixtureWithoutRepositoryStubs();
        when(reversalRepository.findByOriginalTransactionId(fixture.transaction.getId())).thenReturn(Optional.empty());
        when(transactionRepository.findById(fixture.transaction.getId())).thenReturn(Optional.of(fixture.transaction));
        when(reversalRepository.existsByReversalReference(any(String.class))).thenReturn(false);
        when(reversalRepository.save(any(ReversalRequest.class))).thenAnswer(invocation -> persisted(invocation.getArgument(0)));
        return fixture;
    }

    private TransferFixture transferFixtureWithoutRepositoryStubs() {
        Account sourceAccount = account("100000000001");
        Account destinationAccount = account("100000000002");
        Transaction transaction = transaction(TransactionType.TRANSFER, TransactionStatus.SUCCESSFUL, sourceAccount, destinationAccount);
        Wallet sourceWallet = wallet(sourceAccount, "70.00");
        Wallet destinationWallet = wallet(destinationAccount, "50.00");
        return new TransferFixture(sourceAccount, destinationAccount, transaction, sourceWallet, destinationWallet);
    }

    private void stubApprovedReversal(Transaction transaction) {
        stubSwitchResponse(transaction, "00", "APPROVED");
    }

    private void stubSwitchResponse(Transaction transaction, String responseCode, String responseMessage) {
        Iso8583Request isoRequest = isoRequest(transaction);
        when(iso8583Service.buildFinancialRequest(any(BigDecimal.class), any(String.class), any(String.class), any(String.class)))
                .thenReturn(isoRequest);
        when(paymentSwitch.sendReversal(isoRequest)).thenReturn(new Iso8583Response(
                "0430",
                isoRequest.stan(),
                isoRequest.rrn(),
                responseCode,
                responseMessage
        ));
    }

    private ReversalRequest persisted(ReversalRequest reversalRequest) {
        if (reversalRequest.getId() == null) {
            reversalRequest.setId(UUID.randomUUID());
        }

        if (reversalRequest.getCreatedAt() == null) {
            reversalRequest.setCreatedAt(Instant.now());
        }

        return reversalRequest;
    }

    private ReversalRequest reversalRequest(Transaction transaction, ReversalStatus status) {
        Instant now = Instant.now();
        return ReversalRequest.builder()
                .id(UUID.randomUUID())
                .originalTransaction(transaction)
                .reversalReference("REV-ABC123DEF4567890")
                .status(status)
                .reason("Existing reversal")
                .switchResponseCode("00")
                .createdAt(now)
                .completedAt(now)
                .build();
    }

    private Iso8583Request isoRequest(Transaction transaction) {
        return new Iso8583Request(
                "0200",
                "000000",
                transaction.getAmount(),
                "123456",
                "0929092012123456",
                "SYSTEM-REVERSAL",
                "SIMULATOR-MERCHANT",
                "566",
                Instant.now()
        );
    }

    private LedgerEntry ledgerEntry(Transaction transaction, Account account, LedgerEntryType entryType) {
        return LedgerEntry.builder()
                .id(UUID.randomUUID())
                .transaction(transaction)
                .account(account)
                .entryType(entryType)
                .amount(transaction.getAmount())
                .currency(transaction.getCurrency())
                .createdAt(Instant.now())
                .build();
    }

    private BigDecimal total(List<LedgerEntry> entries, LedgerEntryType entryType) {
        return entries.stream()
                .filter(entry -> entry.getEntryType() == entryType)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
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

    private Transaction transaction(TransactionType type, TransactionStatus status, Account sourceAccount, Account destinationAccount) {
        Instant now = Instant.now();
        return Transaction.builder()
                .id(UUID.randomUUID())
                .reference("TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase())
                .idempotencyKey(UUID.randomUUID().toString())
                .type(type)
                .status(status)
                .sourceAccount(sourceAccount)
                .destinationAccount(destinationAccount)
                .amount(new BigDecimal("30.00"))
                .currency("NGN")
                .description("Transfer")
                .initiatedByUserId(UUID.randomUUID())
                .createdAt(now)
                .completedAt(now)
                .build();
    }

    private Account account(String accountNumber) {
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
                .accountType(AccountType.SAVINGS)
                .currency("NGN")
                .status(AccountStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private record TransferFixture(
            Account sourceAccount,
            Account destinationAccount,
            Transaction transaction,
            Wallet sourceWallet,
            Wallet destinationWallet
    ) {
    }
}
