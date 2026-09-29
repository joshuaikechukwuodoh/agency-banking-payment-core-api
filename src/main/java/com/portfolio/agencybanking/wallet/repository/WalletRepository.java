package com.portfolio.agencybanking.wallet.repository;

import com.portfolio.agencybanking.wallet.entity.Wallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByAccountId(UUID accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.account.id = :accountId")
    Optional<Wallet> findByAccountIdForUpdate(@Param("accountId") UUID accountId);

    Optional<Wallet> findByAccountAccountNumber(String accountNumber);

    boolean existsByAccountId(UUID accountId);
}
