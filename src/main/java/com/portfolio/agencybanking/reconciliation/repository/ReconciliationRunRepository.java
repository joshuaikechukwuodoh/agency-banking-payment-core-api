package com.portfolio.agencybanking.reconciliation.repository;

import com.portfolio.agencybanking.reconciliation.entity.ReconciliationRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, UUID> {

    Optional<ReconciliationRun> findByRunReference(String runReference);

    boolean existsByRunReference(String runReference);
}
