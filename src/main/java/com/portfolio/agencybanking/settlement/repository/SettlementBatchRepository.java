package com.portfolio.agencybanking.settlement.repository;

import com.portfolio.agencybanking.settlement.entity.SettlementBatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SettlementBatchRepository extends JpaRepository<SettlementBatch, UUID> {

    Optional<SettlementBatch> findByBatchReference(String batchReference);

    boolean existsByBatchReference(String batchReference);

    List<SettlementBatch> findAllByOrderByCreatedAtDesc();
}
