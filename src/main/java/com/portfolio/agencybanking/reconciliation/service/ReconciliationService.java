package com.portfolio.agencybanking.reconciliation.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.reconciliation.dto.ExternalTransactionRecord;
import com.portfolio.agencybanking.reconciliation.dto.ReconciliationSummaryResponse;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationEntry;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationRun;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationRunStatus;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationStatus;
import com.portfolio.agencybanking.reconciliation.repository.ReconciliationEntryRepository;
import com.portfolio.agencybanking.reconciliation.repository.ReconciliationRunRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ReconciliationService {

    private static final int MAX_RUN_REFERENCE_ATTEMPTS = 10;

    private final ReconciliationRunRepository reconciliationRunRepository;
    private final ReconciliationEntryRepository reconciliationEntryRepository;
    private final TransactionRepository transactionRepository;
    private final AuditService auditService;

    @Transactional
    public ReconciliationSummaryResponse reconcile(
            Instant startInclusive,
            Instant endInclusive,
            List<ExternalTransactionRecord> externalRecords
    ) {
        validatePeriod(startInclusive, endInclusive);
        List<ExternalTransactionRecord> safeExternalRecords = externalRecords == null ? List.of() : externalRecords;

        ReconciliationRun run = ReconciliationRun.builder()
                .runReference(generateRunReference())
                .startedAt(Instant.now())
                .status(ReconciliationRunStatus.RUNNING)
                .build();
        ReconciliationRun savedRun = reconciliationRunRepository.save(run);
        auditService.record(null, "RECONCILIATION_STARTED", "RECONCILIATION_RUN", savedRun.getRunReference(), "{}");

        try {
            List<Transaction> internalTransactions = transactionRepository
                    .findByCreatedAtBetweenOrderByCreatedAtAsc(startInclusive, endInclusive);
            List<ReconciliationEntry> entries = compare(savedRun, internalTransactions, safeExternalRecords);

            reconciliationEntryRepository.saveAll(entries);
            applySummary(savedRun, entries);
            savedRun.setStatus(ReconciliationRunStatus.COMPLETED);
            savedRun.setCompletedAt(Instant.now());
            ReconciliationRun completedRun = reconciliationRunRepository.save(savedRun);
            auditService.record(
                    null,
                    "RECONCILIATION_COMPLETED",
                    "RECONCILIATION_RUN",
                    completedRun.getRunReference(),
                    "{\"totalRecords\":" + completedRun.getTotalRecords() + "}"
            );
            return toSummary(completedRun);
        } catch (RuntimeException exception) {
            savedRun.setStatus(ReconciliationRunStatus.FAILED);
            savedRun.setCompletedAt(Instant.now());
            ReconciliationRun failedRun = reconciliationRunRepository.save(savedRun);
            auditService.record(
                    null,
                    "RECONCILIATION_FAILED",
                    "RECONCILIATION_RUN",
                    failedRun.getRunReference(),
                    "{\"reason\":\"" + exception.getMessage() + "\"}"
            );
            return toSummary(failedRun);
        }
    }

    @Transactional(readOnly = true)
    public ReconciliationSummaryResponse getRunSummary(String runReference) {
        return reconciliationRunRepository.findByRunReference(runReference)
                .map(this::toSummary)
                .orElseThrow(() -> new IllegalArgumentException("Reconciliation run not found"));
    }

    @Transactional(readOnly = true)
    public List<ReconciliationEntry> getRunEntries(UUID runId) {
        return reconciliationEntryRepository.findByRunId(runId);
    }

    @Transactional(readOnly = true)
    public List<ReconciliationEntry> getRunEntriesByStatus(UUID runId, ReconciliationStatus status) {
        return reconciliationEntryRepository.findByRunIdAndStatus(runId, status);
    }

    private List<ReconciliationEntry> compare(
            ReconciliationRun run,
            List<Transaction> internalTransactions,
            List<ExternalTransactionRecord> externalRecords
    ) {
        Map<String, Transaction> internalByReference = new LinkedHashMap<>();
        for (Transaction transaction : internalTransactions) {
            internalByReference.put(matchingKey(transaction), transaction);
        }

        Map<String, ExternalTransactionRecord> externalByKey = new LinkedHashMap<>();
        int unmatchableExternalRecordCount = 0;
        for (ExternalTransactionRecord externalRecord : externalRecords) {
            String matchingKey = matchingKey(externalRecord);
            if (matchingKey != null) {
                externalByKey.put(matchingKey, externalRecord);
            } else {
                externalByKey.put("UNMATCHABLE_EXTERNAL_RECORD_" + unmatchableExternalRecordCount++, externalRecord);
            }
        }

        Set<String> allMatchingKeys = new LinkedHashSet<>();
        allMatchingKeys.addAll(internalByReference.keySet());
        allMatchingKeys.addAll(externalByKey.keySet());

        List<ReconciliationEntry> entries = new ArrayList<>();
        for (String matchingKey : allMatchingKeys) {
            Transaction internalTransaction = internalByReference.get(matchingKey);
            ExternalTransactionRecord externalRecord = externalByKey.get(matchingKey);
            entries.add(compareOne(run, internalTransaction, externalRecord));
        }

        return entries;
    }

    private ReconciliationEntry compareOne(
            ReconciliationRun run,
            Transaction internalTransaction,
            ExternalTransactionRecord externalRecord
    ) {
        if (internalTransaction == null) {
            return externalOnly(run, externalRecord);
        }

        if (externalRecord == null) {
            return internalOnly(run, internalTransaction);
        }

        String mismatchReason = mismatchReason(internalTransaction, externalRecord);
        ReconciliationStatus status = mismatchReason == null
                ? ReconciliationStatus.MATCHED
                : ReconciliationStatus.MISMATCHED;

        return ReconciliationEntry.builder()
                .run(run)
                .transaction(internalTransaction)
                .internalReference(internalTransaction.getReference())
                .externalReference(externalRecord.reference())
                .internalAmount(internalTransaction.getAmount())
                .externalAmount(externalRecord.amount())
                .internalStatus(internalTransaction.getStatus().name())
                .externalStatus(externalRecord.status())
                .status(status)
                .mismatchReason(mismatchReason)
                .build();
    }

    private ReconciliationEntry externalOnly(ReconciliationRun run, ExternalTransactionRecord externalRecord) {
        return ReconciliationEntry.builder()
                .run(run)
                .externalReference(externalRecord.reference())
                .externalAmount(externalRecord.amount())
                .externalStatus(externalRecord.status())
                .status(ReconciliationStatus.MISSING_INTERNAL)
                .mismatchReason("External record has no matching internal transaction")
                .build();
    }

    private ReconciliationEntry internalOnly(ReconciliationRun run, Transaction transaction) {
        return ReconciliationEntry.builder()
                .run(run)
                .transaction(transaction)
                .internalReference(transaction.getReference())
                .internalAmount(transaction.getAmount())
                .internalStatus(transaction.getStatus().name())
                .status(ReconciliationStatus.MISSING_EXTERNAL)
                .mismatchReason("Internal transaction has no matching external record")
                .build();
    }

    private String mismatchReason(Transaction transaction, ExternalTransactionRecord externalRecord) {
        List<String> reasons = new ArrayList<>();

        if (externalRecord.amount() == null || transaction.getAmount().compareTo(externalRecord.amount()) != 0) {
            reasons.add("amount differs");
        }

        if (!transaction.getStatus().name().equals(externalRecord.status())) {
            reasons.add("status differs");
        }

        return reasons.isEmpty() ? null : String.join("; ", reasons);
    }

    private String matchingKey(Transaction transaction) {
        return normalize(transaction.getReference());
    }

    private String matchingKey(ExternalTransactionRecord externalRecord) {
        if (StringUtils.hasText(externalRecord.reference())) {
            return normalize(externalRecord.reference());
        }

        if (StringUtils.hasText(externalRecord.stan()) && StringUtils.hasText(externalRecord.rrn())) {
            return normalize(externalRecord.stan()) + "|" + normalize(externalRecord.rrn());
        }

        if (StringUtils.hasText(externalRecord.stan())) {
            return normalize(externalRecord.stan());
        }

        if (StringUtils.hasText(externalRecord.rrn())) {
            return normalize(externalRecord.rrn());
        }

        return null;
    }

    private String normalize(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }

    private void applySummary(ReconciliationRun run, List<ReconciliationEntry> entries) {
        run.setTotalRecords(entries.size());
        run.setMatchedRecords(count(entries, ReconciliationStatus.MATCHED));
        run.setMismatchedRecords(count(entries, ReconciliationStatus.MISMATCHED));
        run.setMissingInternalRecords(count(entries, ReconciliationStatus.MISSING_INTERNAL));
        run.setMissingExternalRecords(count(entries, ReconciliationStatus.MISSING_EXTERNAL));
    }

    private int count(List<ReconciliationEntry> entries, ReconciliationStatus status) {
        return (int) entries.stream()
                .filter(entry -> entry.getStatus() == status)
                .count();
    }

    private String generateRunReference() {
        for (int attempt = 0; attempt < MAX_RUN_REFERENCE_ATTEMPTS; attempt++) {
            String runReference = "REC-" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 16)
                    .toUpperCase();

            if (!reconciliationRunRepository.existsByRunReference(runReference)) {
                return runReference;
            }
        }

        throw new IllegalStateException("Could not generate a unique reconciliation run reference");
    }

    private void validatePeriod(Instant startInclusive, Instant endInclusive) {
        if (startInclusive == null || endInclusive == null) {
            throw new IllegalArgumentException("Reconciliation period is required");
        }

        if (endInclusive.isBefore(startInclusive)) {
            throw new IllegalArgumentException("Reconciliation end time cannot be before start time");
        }
    }

    private ReconciliationSummaryResponse toSummary(ReconciliationRun run) {
        return new ReconciliationSummaryResponse(
                run.getId(),
                run.getRunReference(),
                run.getStartedAt(),
                run.getCompletedAt(),
                run.getStatus(),
                run.getTotalRecords(),
                run.getMatchedRecords(),
                run.getMismatchedRecords(),
                run.getMissingInternalRecords(),
                run.getMissingExternalRecords()
        );
    }
}
