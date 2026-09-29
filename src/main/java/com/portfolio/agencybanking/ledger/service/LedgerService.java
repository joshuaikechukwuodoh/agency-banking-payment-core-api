package com.portfolio.agencybanking.ledger.service;

import com.portfolio.agencybanking.account.entity.Account;
import com.portfolio.agencybanking.account.repository.AccountRepository;
import com.portfolio.agencybanking.ledger.entity.LedgerEntry;
import com.portfolio.agencybanking.ledger.entity.LedgerEntryType;
import com.portfolio.agencybanking.ledger.repository.LedgerEntryRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;
    private final AccountRepository accountRepository;

    @Value("${ledger.clearing-account-number:${LEDGER_CLEARING_ACCOUNT_NUMBER:999999999999}}")
    private String clearingAccountNumber;

    @Transactional
    public List<LedgerEntry> recordTransfer(Transaction transaction) {
        requireAccount(transaction.getSourceAccount(), "Source account is required for transfer ledger entries");
        requireAccount(transaction.getDestinationAccount(), "Destination account is required for transfer ledger entries");

        return saveBalancedEntries(List.of(
                buildEntry(transaction, transaction.getSourceAccount(), LedgerEntryType.DEBIT),
                buildEntry(transaction, transaction.getDestinationAccount(), LedgerEntryType.CREDIT)
        ));
    }

    @Transactional
    public List<LedgerEntry> recordDeposit(Transaction transaction) {
        requireAccount(transaction.getDestinationAccount(), "Destination account is required for deposit ledger entries");
        Account clearingAccount = getClearingAccount();

        return saveBalancedEntries(List.of(
                buildEntry(transaction, clearingAccount, LedgerEntryType.DEBIT),
                buildEntry(transaction, transaction.getDestinationAccount(), LedgerEntryType.CREDIT)
        ));
    }

    @Transactional
    public List<LedgerEntry> recordWithdrawal(Transaction transaction) {
        requireAccount(transaction.getSourceAccount(), "Source account is required for withdrawal ledger entries");
        Account clearingAccount = getClearingAccount();

        return saveBalancedEntries(List.of(
                buildEntry(transaction, transaction.getSourceAccount(), LedgerEntryType.DEBIT),
                buildEntry(transaction, clearingAccount, LedgerEntryType.CREDIT)
        ));
    }

    @Transactional
    public List<LedgerEntry> recordReversal(Transaction transaction) {
        return switch (transaction.getType()) {
            case TRANSFER -> recordTransferReversal(transaction);
            case DEPOSIT -> recordDepositReversal(transaction);
            case WITHDRAWAL -> recordWithdrawalReversal(transaction);
            case PAYMENT -> throw new IllegalArgumentException("Payment reversal ledger entries are not supported yet");
        };
    }

    private List<LedgerEntry> recordTransferReversal(Transaction transaction) {
        requireAccount(transaction.getSourceAccount(), "Source account is required for transfer reversal ledger entries");
        requireAccount(transaction.getDestinationAccount(), "Destination account is required for transfer reversal ledger entries");

        return saveBalancedEntries(List.of(
                buildEntry(transaction, transaction.getSourceAccount(), LedgerEntryType.CREDIT),
                buildEntry(transaction, transaction.getDestinationAccount(), LedgerEntryType.DEBIT)
        ));
    }

    private List<LedgerEntry> recordDepositReversal(Transaction transaction) {
        requireAccount(transaction.getDestinationAccount(), "Destination account is required for deposit reversal ledger entries");
        Account clearingAccount = getClearingAccount();

        return saveBalancedEntries(List.of(
                buildEntry(transaction, transaction.getDestinationAccount(), LedgerEntryType.DEBIT),
                buildEntry(transaction, clearingAccount, LedgerEntryType.CREDIT)
        ));
    }

    private List<LedgerEntry> recordWithdrawalReversal(Transaction transaction) {
        requireAccount(transaction.getSourceAccount(), "Source account is required for withdrawal reversal ledger entries");
        Account clearingAccount = getClearingAccount();

        return saveBalancedEntries(List.of(
                buildEntry(transaction, transaction.getSourceAccount(), LedgerEntryType.CREDIT),
                buildEntry(transaction, clearingAccount, LedgerEntryType.DEBIT)
        ));
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> getEntriesByTransactionId(UUID transactionId) {
        return ledgerEntryRepository.findByTransactionId(transactionId);
    }

    @Transactional(readOnly = true)
    public List<LedgerEntry> getEntriesByAccountId(UUID accountId) {
        return ledgerEntryRepository.findByAccountId(accountId);
    }

    private List<LedgerEntry> saveBalancedEntries(List<LedgerEntry> entries) {
        verifyBalanced(entries);
        return ledgerEntryRepository.saveAll(entries);
    }

    private LedgerEntry buildEntry(Transaction transaction, Account account, LedgerEntryType entryType) {
        return LedgerEntry.builder()
                .transaction(transaction)
                .account(account)
                .entryType(entryType)
                .amount(transaction.getAmount())
                .currency(transaction.getCurrency())
                .build();
    }

    private void verifyBalanced(List<LedgerEntry> entries) {
        BigDecimal totalDebit = entries.stream()
                .filter(entry -> entry.getEntryType() == LedgerEntryType.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCredit = entries.stream()
                .filter(entry -> entry.getEntryType() == LedgerEntryType.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalDebit.compareTo(totalCredit) != 0) {
            throw new IllegalStateException("Ledger entries are not balanced");
        }
    }

    private Account getClearingAccount() {
        return accountRepository.findByAccountNumber(clearingAccountNumber)
                .orElseThrow(() -> new IllegalStateException("Ledger clearing account is not configured"));
    }

    private void requireAccount(Account account, String message) {
        if (account == null) {
            throw new IllegalArgumentException(message);
        }
    }
}
