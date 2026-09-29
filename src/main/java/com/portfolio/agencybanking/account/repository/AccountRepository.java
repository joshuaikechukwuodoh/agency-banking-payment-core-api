package com.portfolio.agencybanking.account.repository;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.entity.AccountType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByAccountNumber(String accountNumber);

    List<Account> findByCustomerId(UUID customerId);

    boolean existsByAccountNumber(String accountNumber);

    boolean existsByCustomerIdAndAccountTypeAndCurrency(UUID customerId, AccountType accountType, String currency);
}
