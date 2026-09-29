package com.portfolio.agencybanking.settlement.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.settlement.dto.SettlementSummaryResponse;
import com.portfolio.agencybanking.settlement.entity.SettlementBatch;
import com.portfolio.agencybanking.settlement.entity.SettlementEntry;
import com.portfolio.agencybanking.settlement.entity.SettlementStatus;
import com.portfolio.agencybanking.settlement.repository.SettlementBatchRepository;
import com.portfolio.agencybanking.settlement.repository.SettlementEntryRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettlementServiceTest {

    @Mock
    private SettlementBatchRepository settlementBatchRepository;

    @Mock
    private SettlementEntryRepository settlementEntryRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AuditService auditService;

    private SettlementService settlementService;

    @BeforeEach
    void setUp() {
        settlementService = new SettlementService(
                settlementBatchRepository,
                settlementEntryRepository,
                transactionRepository,
                auditService
        );
        when(settlementBatchRepository.existsByBatchReference(any(String.class))).thenReturn(false);
        when(settlementBatchRepository.save(any(SettlementBatch.class))).thenAnswer(invocation -> persistedBatch(invocation.getArgument(0)));
        when(settlementEntryRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void successfulSettlementBatchCreation() {
        Transaction transaction = transaction("TXN-001", "100.00", TransactionStatus.SUCCESSFUL);
        stubTransactions(List.of(transaction));

        SettlementSummaryResponse response = createBatch();

        assertThat(response.batchReference()).startsWith("SET-");
        assertThat(response.transactionCount()).isEqualTo(1);
        assertThat(response.status()).isEqualTo(SettlementStatus.COMPLETED);
    }

    @Test
    void onlySuccessfulTransactionsIncluded() {
        Transaction successful = transaction("TXN-002", "100.00", TransactionStatus.SUCCESSFUL);
        Transaction failed = transaction("TXN-003", "200.00", TransactionStatus.FAILED);
        Transaction reversed = transaction("TXN-004", "300.00", TransactionStatus.REVERSED);
        stubTransactions(List.of(successful, failed, reversed));

        createBatch();

        List<SettlementEntry> entries = savedEntries();
        assertThat(entries).extracting(SettlementEntry::getTransactionReference).containsExactly("TXN-002");
    }

    @Test
    void failedTransactionsExcluded() {
        Transaction failed = transaction("TXN-005", "200.00", TransactionStatus.FAILED);
        stubTransactions(List.of(failed));

        SettlementSummaryResponse response = createBatch();

        assertThat(response.transactionCount()).isZero();
        assertThat(response.grossAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void reversedTransactionsExcluded() {
        Transaction reversed = transaction("TXN-006", "200.00", TransactionStatus.REVERSED);
        stubTransactions(List.of(reversed));

        SettlementSummaryResponse response = createBatch();

        assertThat(response.transactionCount()).isZero();
        assertThat(response.grossAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void duplicateSettlementPrevention() {
        Transaction alreadySettled = transaction("TXN-007", "100.00", TransactionStatus.SUCCESSFUL);
        stubTransactions(List.of(alreadySettled));
        when(settlementEntryRepository.existsByTransactionId(alreadySettled.getId())).thenReturn(true);

        SettlementSummaryResponse response = createBatch();

        assertThat(response.transactionCount()).isZero();
        assertThat(savedEntries()).isEmpty();
    }

    @Test
    void grossAmountCalculatedCorrectly() {
        stubTransactions(List.of(
                transaction("TXN-008", "100.00", TransactionStatus.SUCCESSFUL),
                transaction("TXN-009", "250.50", TransactionStatus.SUCCESSFUL)
        ));

        SettlementSummaryResponse response = createBatch();

        assertThat(response.grossAmount()).isEqualByComparingTo("350.50");
    }

    @Test
    void netAmountCalculatedCorrectly() {
        stubTransactions(List.of(
                transaction("TXN-010", "100.00", TransactionStatus.SUCCESSFUL),
                transaction("TXN-011", "250.50", TransactionStatus.SUCCESSFUL)
        ));

        SettlementSummaryResponse response = createBatch();

        assertThat(response.feesAmount()).isEqualByComparingTo("3.51");
        assertThat(response.netAmount()).isEqualByComparingTo("346.99");
    }

    @Test
    void settlementEntryTotalsMatchBatchTotals() {
        stubTransactions(List.of(
                transaction("TXN-012", "100.00", TransactionStatus.SUCCESSFUL),
                transaction("TXN-013", "250.50", TransactionStatus.SUCCESSFUL)
        ));

        SettlementSummaryResponse response = createBatch();
        List<SettlementEntry> entries = savedEntries();

        assertThat(totalGross(entries)).isEqualByComparingTo(response.grossAmount());
        assertThat(totalFees(entries)).isEqualByComparingTo(response.feesAmount());
        assertThat(totalNet(entries)).isEqualByComparingTo(response.netAmount());
    }

    @Test
    void completedBatchStatusCorrect() {
        stubTransactions(List.of(transaction("TXN-014", "50.00", TransactionStatus.SUCCESSFUL)));

        SettlementSummaryResponse response = createBatch();

        assertThat(response.status()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(response.completedAt()).isNotNull();
    }

    @Test
    void auditRecordCreated() {
        stubTransactions(List.of(transaction("TXN-015", "50.00", TransactionStatus.SUCCESSFUL)));

        SettlementSummaryResponse response = createBatch();

        verify(auditService).record(null, "SETTLEMENT_STARTED", "SETTLEMENT_BATCH", response.batchReference(), "{}");
        verify(auditService).record(null, "SETTLEMENT_COMPLETED", "SETTLEMENT_BATCH", response.batchReference(), "{\"transactionCount\":1}");
    }

    @Test
    void originalTransactionsAreNotModified() {
        Transaction transaction = transaction("TXN-016", "50.00", TransactionStatus.SUCCESSFUL);
        stubTransactions(List.of(transaction));

        createBatch();

        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.SUCCESSFUL);
        verify(transactionRepository, never()).save(any(Transaction.class));
    }

    private SettlementSummaryResponse createBatch() {
        return settlementService.createSettlementBatch(
                LocalDate.of(2026, 9, 29),
                Instant.parse("2026-09-29T00:00:00Z"),
                Instant.parse("2026-09-29T23:59:59Z")
        );
    }

    private void stubTransactions(List<Transaction> transactions) {
        when(transactionRepository.findByStatusAndCreatedAtBetweenOrderByCreatedAtAsc(
                any(TransactionStatus.class),
                any(Instant.class),
                any(Instant.class)
        )).thenReturn(transactions);
    }

    private List<SettlementEntry> savedEntries() {
        ArgumentCaptor<List<SettlementEntry>> entriesCaptor = ArgumentCaptor.forClass(List.class);
        verify(settlementEntryRepository).saveAll(entriesCaptor.capture());
        return entriesCaptor.getValue();
    }

    private BigDecimal totalGross(List<SettlementEntry> entries) {
        return entries.stream().map(SettlementEntry::getGrossAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal totalFees(List<SettlementEntry> entries) {
        return entries.stream().map(SettlementEntry::getFeeAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal totalNet(List<SettlementEntry> entries) {
        return entries.stream().map(SettlementEntry::getNetAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private SettlementBatch persistedBatch(SettlementBatch batch) {
        if (batch.getId() == null) {
            batch.setId(UUID.randomUUID());
        }

        if (batch.getCreatedAt() == null) {
            batch.setCreatedAt(Instant.now());
        }

        return batch;
    }

    private Transaction transaction(String reference, String amount, TransactionStatus status) {
        return Transaction.builder()
                .id(UUID.randomUUID())
                .reference(reference)
                .idempotencyKey(UUID.randomUUID().toString())
                .type(TransactionType.PAYMENT)
                .status(status)
                .amount(new BigDecimal(amount))
                .currency("NGN")
                .description("Settlement test")
                .initiatedByUserId(UUID.randomUUID())
                .createdAt(Instant.parse("2026-09-29T12:00:00Z"))
                .completedAt(Instant.parse("2026-09-29T12:00:05Z"))
                .build();
    }
}
