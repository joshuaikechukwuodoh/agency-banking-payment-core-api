package com.portfolio.agencybanking.settlement.repository;

import com.portfolio.agencybanking.settlement.entity.SettlementEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SettlementEntryRepository extends JpaRepository<SettlementEntry, UUID> {

    List<SettlementEntry> findByBatchId(UUID batchId);

    boolean existsByTransactionId(UUID transactionId);
}
