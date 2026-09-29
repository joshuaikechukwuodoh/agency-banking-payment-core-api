package com.portfolio.agencybanking.reversal.repository;

import com.portfolio.agencybanking.reversal.entity.ReversalRequest;
import com.portfolio.agencybanking.reversal.entity.ReversalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ReversalRepository extends JpaRepository<ReversalRequest, UUID> {

    Optional<ReversalRequest> findByReversalReference(String reversalReference);

    Optional<ReversalRequest> findByOriginalTransactionId(UUID transactionId);

    boolean existsByReversalReference(String reversalReference);

    boolean existsByOriginalTransactionIdAndStatus(UUID transactionId, ReversalStatus status);
}
