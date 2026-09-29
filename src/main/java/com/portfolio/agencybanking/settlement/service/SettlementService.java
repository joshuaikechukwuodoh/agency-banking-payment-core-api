package com.portfolio.agencybanking.settlement.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.settlement.dto.SettlementEntryResponse;
import com.portfolio.agencybanking.settlement.dto.SettlementSummaryResponse;
import com.portfolio.agencybanking.settlement.entity.SettlementBatch;
import com.portfolio.agencybanking.settlement.entity.SettlementEntry;
import com.portfolio.agencybanking.settlement.entity.SettlementStatus;
import com.portfolio.agencybanking.settlement.repository.SettlementBatchRepository;
import com.portfolio.agencybanking.settlement.repository.SettlementEntryRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SettlementService {

    private static final BigDecimal FEE_RATE = new BigDecimal("0.01");
    private static final int MAX_BATCH_REFERENCE_ATTEMPTS = 10;

    private final SettlementBatchRepository settlementBatchRepository;
    private final SettlementEntryRepository settlementEntryRepository;
    private final TransactionRepository transactionRepository;
    private final AuditService auditService;

    @Transactional
    public SettlementSummaryResponse createSettlementBatch(
            LocalDate settlementDate,
            Instant startInclusive,
            Instant endInclusive
    ) {
        validateRequest(settlementDate, startInclusive, endInclusive);

        SettlementBatch batch = SettlementBatch.builder()
                .batchReference(generateBatchReference())
                .settlementDate(settlementDate)
                .grossAmount(BigDecimal.ZERO)
                .feesAmount(BigDecimal.ZERO)
                .netAmount(BigDecimal.ZERO)
                .status(SettlementStatus.PROCESSING)
                .transactionCount(0)
                .build();
        SettlementBatch savedBatch = settlementBatchRepository.save(batch);
        auditService.record(null, "SETTLEMENT_STARTED", "SETTLEMENT_BATCH", savedBatch.getBatchReference(), "{}");

        try {
            List<Transaction> eligibleTransactions = transactionRepository
                    .findByStatusAndCreatedAtBetweenOrderByCreatedAtAsc(
                            TransactionStatus.SUCCESSFUL,
                            startInclusive,
                            endInclusive
                    )
                    .stream()
                    .filter(transaction -> transaction.getStatus() == TransactionStatus.SUCCESSFUL)
                    .filter(transaction -> !settlementEntryRepository.existsByTransactionId(transaction.getId()))
                    .toList();

            List<SettlementEntry> entries = eligibleTransactions.stream()
                    .map(transaction -> toEntry(savedBatch, transaction))
                    .toList();
            settlementEntryRepository.saveAll(entries);

            applyTotals(savedBatch, entries);
            savedBatch.setStatus(SettlementStatus.COMPLETED);
            savedBatch.setCompletedAt(Instant.now());
            SettlementBatch completedBatch = settlementBatchRepository.save(savedBatch);
            auditService.record(
                    null,
                    "SETTLEMENT_COMPLETED",
                    "SETTLEMENT_BATCH",
                    completedBatch.getBatchReference(),
                    "{\"transactionCount\":" + completedBatch.getTransactionCount() + "}"
            );
            return toSummary(completedBatch);
        } catch (RuntimeException exception) {
            savedBatch.setStatus(SettlementStatus.FAILED);
            savedBatch.setCompletedAt(Instant.now());
            SettlementBatch failedBatch = settlementBatchRepository.save(savedBatch);
            auditService.record(
                    null,
                    "SETTLEMENT_FAILED",
                    "SETTLEMENT_BATCH",
                    failedBatch.getBatchReference(),
                    "{\"reason\":\"" + exception.getMessage() + "\"}"
            );
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public SettlementSummaryResponse getBatch(String batchReference) {
        return settlementBatchRepository.findByBatchReference(batchReference)
                .map(this::toSummary)
                .orElseThrow(() -> new IllegalArgumentException("Settlement batch not found"));
    }

    @Transactional(readOnly = true)
    public List<SettlementSummaryResponse> getBatches() {
        return settlementBatchRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SettlementEntryResponse> getBatchEntries(String batchReference) {
        SettlementBatch batch = settlementBatchRepository.findByBatchReference(batchReference)
                .orElseThrow(() -> new IllegalArgumentException("Settlement batch not found"));

        return settlementEntryRepository.findByBatchId(batch.getId())
                .stream()
                .map(this::toEntryResponse)
                .toList();
    }

    private SettlementEntry toEntry(SettlementBatch batch, Transaction transaction) {
        BigDecimal grossAmount = money(transaction.getAmount());
        BigDecimal feeAmount = money(grossAmount.multiply(FEE_RATE));
        BigDecimal netAmount = money(grossAmount.subtract(feeAmount));

        return SettlementEntry.builder()
                .batch(batch)
                .transactionId(transaction.getId())
                .transactionReference(transaction.getReference())
                .partyId(transaction.getInitiatedByUserId())
                .grossAmount(grossAmount)
                .feeAmount(feeAmount)
                .netAmount(netAmount)
                .currency(transaction.getCurrency())
                .build();
    }

    private void applyTotals(SettlementBatch batch, List<SettlementEntry> entries) {
        BigDecimal grossAmount = sum(entries.stream().map(SettlementEntry::getGrossAmount).toList());
        BigDecimal feesAmount = sum(entries.stream().map(SettlementEntry::getFeeAmount).toList());
        BigDecimal netAmount = sum(entries.stream().map(SettlementEntry::getNetAmount).toList());

        batch.setGrossAmount(grossAmount);
        batch.setFeesAmount(feesAmount);
        batch.setNetAmount(netAmount);
        batch.setTransactionCount(entries.size());
    }

    private BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private String generateBatchReference() {
        for (int attempt = 0; attempt < MAX_BATCH_REFERENCE_ATTEMPTS; attempt++) {
            String reference = "SET-" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 16)
                    .toUpperCase();

            if (!settlementBatchRepository.existsByBatchReference(reference)) {
                return reference;
            }
        }

        throw new IllegalStateException("Could not generate a unique settlement batch reference");
    }

    private void validateRequest(LocalDate settlementDate, Instant startInclusive, Instant endInclusive) {
        if (settlementDate == null) {
            throw new IllegalArgumentException("Settlement date is required");
        }

        if (startInclusive == null || endInclusive == null) {
            throw new IllegalArgumentException("Settlement period is required");
        }

        if (endInclusive.isBefore(startInclusive)) {
            throw new IllegalArgumentException("Settlement end time cannot be before start time");
        }
    }

    private SettlementSummaryResponse toSummary(SettlementBatch batch) {
        return new SettlementSummaryResponse(
                batch.getId(),
                batch.getBatchReference(),
                batch.getSettlementDate(),
                batch.getGrossAmount(),
                batch.getFeesAmount(),
                batch.getNetAmount(),
                batch.getStatus(),
                batch.getTransactionCount(),
                batch.getCreatedAt(),
                batch.getCompletedAt()
        );
    }

    private SettlementEntryResponse toEntryResponse(SettlementEntry entry) {
        return new SettlementEntryResponse(
                entry.getId(),
                entry.getTransactionId(),
                entry.getTransactionReference(),
                entry.getPartyId(),
                entry.getGrossAmount(),
                entry.getFeeAmount(),
                entry.getNetAmount(),
                entry.getCurrency(),
                entry.getCreatedAt()
        );
    }
}
