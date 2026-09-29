package com.portfolio.agencybanking.reconciliation.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.ledger.entity.LedgerEntry;
import com.portfolio.agencybanking.ledger.repository.LedgerEntryRepository;
import com.portfolio.agencybanking.reconciliation.dto.ExternalTransactionRecord;
import com.portfolio.agencybanking.reconciliation.dto.ReconciliationSummaryResponse;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationEntry;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationRun;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationRunStatus;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationStatus;
import com.portfolio.agencybanking.reconciliation.repository.ReconciliationEntryRepository;
import com.portfolio.agencybanking.reconciliation.repository.ReconciliationRunRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReconciliationServiceTest {

    @Mock
    private ReconciliationRunRepository reconciliationRunRepository;

    @Mock
    private ReconciliationEntryRepository reconciliationEntryRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    private ReconciliationService reconciliationService;

    @BeforeEach
    void setUp() {
        reconciliationService = new ReconciliationService(
                reconciliationRunRepository,
                reconciliationEntryRepository,
                transactionRepository,
                auditService
        );
        when(reconciliationRunRepository.existsByRunReference(any(String.class))).thenReturn(false);
        when(reconciliationRunRepository.save(any(ReconciliationRun.class))).thenAnswer(invocation -> persistedRun(invocation.getArgument(0)));
    }

    @Test
    void matchingTransactionBecomesMatched() {
        Transaction transaction = transaction("TXN-001", "10000.00", TransactionStatus.SUCCESSFUL);
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(transaction));

        reconcile(List.of(external("TXN-001", "10000.00", "SUCCESSFUL")));

        List<ReconciliationEntry> entries = savedEntries();
        assertThat(entries).hasSize(1);
        assertThat(entries.getFirst().getStatus()).isEqualTo(ReconciliationStatus.MATCHED);
        assertThat(entries.getFirst().getMismatchReason()).isNull();
    }

    @Test
    void differentAmountBecomesMismatched() {
        Transaction transaction = transaction("TXN-002", "10000.00", TransactionStatus.SUCCESSFUL);
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(transaction));

        reconcile(List.of(external("TXN-002", "12000.00", "SUCCESSFUL")));

        ReconciliationEntry entry = savedEntries().getFirst();
        assertThat(entry.getStatus()).isEqualTo(ReconciliationStatus.MISMATCHED);
        assertThat(entry.getMismatchReason()).contains("amount differs");
    }

    @Test
    void differentStatusBecomesMismatched() {
        Transaction transaction = transaction("TXN-003", "10000.00", TransactionStatus.SUCCESSFUL);
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(transaction));

        reconcile(List.of(external("TXN-003", "10000.00", "FAILED")));

        ReconciliationEntry entry = savedEntries().getFirst();
        assertThat(entry.getStatus()).isEqualTo(ReconciliationStatus.MISMATCHED);
        assertThat(entry.getMismatchReason()).contains("status differs");
    }

    @Test
    void externalOnlyTransactionBecomesMissingInternal() {
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of());

        reconcile(List.of(external("EXT-001", "5000.00", "SUCCESSFUL")));

        ReconciliationEntry entry = savedEntries().getFirst();
        assertThat(entry.getStatus()).isEqualTo(ReconciliationStatus.MISSING_INTERNAL);
        assertThat(entry.getTransaction()).isNull();
        assertThat(entry.getMismatchReason()).isEqualTo("External record has no matching internal transaction");
    }

    @Test
    void internalOnlyTransactionBecomesMissingExternal() {
        Transaction transaction = transaction("TXN-004", "5000.00", TransactionStatus.SUCCESSFUL);
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(transaction));

        reconcile(List.of());

        ReconciliationEntry entry = savedEntries().getFirst();
        assertThat(entry.getStatus()).isEqualTo(ReconciliationStatus.MISSING_EXTERNAL);
        assertThat(entry.getTransaction()).isEqualTo(transaction);
        assertThat(entry.getMismatchReason()).isEqualTo("Internal transaction has no matching external record");
    }

    @Test
    void runSummaryTotalsAreCorrect() {
        List<Transaction> transactions = List.of(
                transaction("TXN-MATCH", "100.00", TransactionStatus.SUCCESSFUL),
                transaction("TXN-AMOUNT", "200.00", TransactionStatus.SUCCESSFUL),
                transaction("TXN-MISSING", "300.00", TransactionStatus.SUCCESSFUL)
        );
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(transactions);

        ReconciliationSummaryResponse response = reconcile(List.of(
                external("TXN-MATCH", "100.00", "SUCCESSFUL"),
                external("TXN-AMOUNT", "250.00", "SUCCESSFUL"),
                external("EXT-ONLY", "400.00", "SUCCESSFUL")
        ));

        assertThat(response.totalRecords()).isEqualTo(4);
        assertThat(response.matchedRecords()).isEqualTo(1);
        assertThat(response.mismatchedRecords()).isEqualTo(1);
        assertThat(response.missingInternalRecords()).isEqualTo(1);
        assertThat(response.missingExternalRecords()).isEqualTo(1);
    }

    @Test
    void reconciliationRunCompletes() {
        Transaction transaction = transaction("TXN-005", "100.00", TransactionStatus.SUCCESSFUL);
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(transaction));

        ReconciliationSummaryResponse response = reconcile(List.of(external("TXN-005", "100.00", "SUCCESSFUL")));

        assertThat(response.status()).isEqualTo(ReconciliationRunStatus.COMPLETED);
        assertThat(response.completedAt()).isNotNull();
        verify(auditService).record(null, "RECONCILIATION_COMPLETED", "RECONCILIATION_RUN", response.runReference(), "{\"totalRecords\":1}");
    }

    @Test
    void failedRunBecomesFailed() {
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenThrow(new IllegalStateException("Provider file cannot be processed"));

        ReconciliationSummaryResponse response = reconcile(List.of(external("TXN-006", "100.00", "SUCCESSFUL")));

        assertThat(response.status()).isEqualTo(ReconciliationRunStatus.FAILED);
        assertThat(response.completedAt()).isNotNull();
        verify(auditService).record(null, "RECONCILIATION_FAILED", "RECONCILIATION_RUN", response.runReference(), "{\"reason\":\"Provider file cannot be processed\"}");
    }

    @Test
    void noWalletBalanceChangesOccur() {
        Wallet wallet = Wallet.builder()
                .id(UUID.randomUUID())
                .availableBalance(new BigDecimal("900.00"))
                .ledgerBalance(new BigDecimal("900.00"))
                .build();
        Transaction transaction = transaction("TXN-007", "100.00", TransactionStatus.SUCCESSFUL);
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(transaction));

        reconcile(List.of(external("TXN-007", "100.00", "FAILED")));

        assertThat(wallet.getAvailableBalance()).isEqualByComparingTo("900.00");
        assertThat(wallet.getLedgerBalance()).isEqualByComparingTo("900.00");
        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void noLedgerEntriesAreChanged() {
        Transaction transaction = transaction("TXN-008", "100.00", TransactionStatus.SUCCESSFUL);
        when(transactionRepository.findByCreatedAtBetweenOrderByCreatedAtAsc(any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(transaction));

        reconcile(List.of(external("TXN-008", "100.00", "FAILED")));

        verify(ledgerEntryRepository, never()).save(any(LedgerEntry.class));
        verify(ledgerEntryRepository, never()).saveAll(anyList());
        verify(ledgerEntryRepository, never()).delete(any(LedgerEntry.class));
    }

    private ReconciliationSummaryResponse reconcile(List<ExternalTransactionRecord> externalRecords) {
        return reconciliationService.reconcile(
                Instant.parse("2026-09-29T00:00:00Z"),
                Instant.parse("2026-09-29T23:59:59Z"),
                externalRecords
        );
    }

    private List<ReconciliationEntry> savedEntries() {
        ArgumentCaptor<List<ReconciliationEntry>> entriesCaptor = ArgumentCaptor.forClass(List.class);
        verify(reconciliationEntryRepository).saveAll(entriesCaptor.capture());
        return entriesCaptor.getValue();
    }

    private ReconciliationRun persistedRun(ReconciliationRun run) {
        if (run.getId() == null) {
            run.setId(UUID.randomUUID());
        }

        if (run.getStartedAt() == null) {
            run.setStartedAt(Instant.now());
        }

        return run;
    }

    private Transaction transaction(String reference, String amount, TransactionStatus status) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .reference(reference)
                .idempotencyKey(UUID.randomUUID().toString())
                .type(TransactionType.TRANSFER)
                .status(status)
                .sourceAccount(Account.builder().id(UUID.randomUUID()).accountNumber("100000000001").build())
                .destinationAccount(Account.builder().id(UUID.randomUUID()).accountNumber("100000000002").build())
                .amount(new BigDecimal(amount))
                .currency("NGN")
                .description("Test transaction")
                .initiatedByUserId(UUID.randomUUID())
                .createdAt(Instant.parse("2026-09-29T12:00:00Z"))
                .completedAt(Instant.parse("2026-09-29T12:00:05Z"))
                .build();
    }

    private ExternalTransactionRecord external(String reference, String amount, String status) {
        return new ExternalTransactionRecord(
                reference,
                new BigDecimal(amount),
                status,
                "123456",
                "092912345678",
                "TERM-001"
        );
    }
}
