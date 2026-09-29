package com.portfolio.agencybanking.reconciliation.repository;

import com.portfolio.agencybanking.reconciliation.entity.ReconciliationEntry;
import com.portfolio.agencybanking.reconciliation.entity.ReconciliationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReconciliationEntryRepository extends JpaRepository<ReconciliationEntry, UUID> {

    List<ReconciliationEntry> findByRunId(UUID runId);

    List<ReconciliationEntry> findByRunIdAndStatus(UUID runId, ReconciliationStatus status);
}
