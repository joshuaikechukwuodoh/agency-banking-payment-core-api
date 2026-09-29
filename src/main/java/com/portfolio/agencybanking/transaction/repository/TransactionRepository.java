package com.portfolio.agencybanking.transaction.repository;

import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByReference(String reference);

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    boolean existsByReference(String reference);

    List<Transaction> findByInitiatedByUserIdOrderByCreatedAtDesc(UUID initiatedByUserId);

    List<Transaction> findByCreatedAtBetweenOrderByCreatedAtAsc(Instant startInclusive, Instant endInclusive);

    List<Transaction> findByStatusAndCreatedAtBetweenOrderByCreatedAtAsc(
            TransactionStatus status,
            Instant startInclusive,
            Instant endInclusive
    );
}
