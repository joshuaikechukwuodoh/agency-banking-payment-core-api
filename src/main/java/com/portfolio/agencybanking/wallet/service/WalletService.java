package com.portfolio.agencybanking.wallet.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.wallet.dto.WalletBalanceResponse;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;
    private final AccountRepository accountRepository;

    @Transactional
    public WalletBalanceResponse createWalletForAccount(UUID accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));

        if (walletRepository.existsByAccountId(account.getId())) {
            throw new IllegalArgumentException("Wallet already exists for this account");
        }

        Wallet wallet = Wallet.builder()
                .account(account)
                .availableBalance(BigDecimal.ZERO)
                .ledgerBalance(BigDecimal.ZERO)
                .build();

        return toResponse(walletRepository.save(wallet));
    }

    @Transactional(readOnly = true)
    public WalletBalanceResponse getWalletBalance(UUID id) {
        return walletRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found"));
    }

    @Transactional(readOnly = true)
    public WalletBalanceResponse getWalletBalanceByAccountNumber(String accountNumber) {
        return walletRepository.findByAccountAccountNumber(accountNumber)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found"));
    }

    @Transactional
    public void ensureSufficientAvailableBalance(Wallet wallet, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }

        if (wallet.getAvailableBalance().subtract(amount).signum() < 0) {
            throw new IllegalArgumentException("Insufficient available balance");
        }
    }

    private WalletBalanceResponse toResponse(Wallet wallet) {
        return new WalletBalanceResponse(
                wallet.getId(),
                wallet.getAccount().getAccountNumber(),
                wallet.getAccount().getCurrency(),
                wallet.getAvailableBalance(),
                wallet.getLedgerBalance(),
                wallet.getVersion(),
                wallet.getUpdatedAt()
        );
    }
}
