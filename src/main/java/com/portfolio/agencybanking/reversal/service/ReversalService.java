package com.portfolio.agencybanking.reversal.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.iso8583.message.Iso8583Request;
import com.portfolio.agencybanking.iso8583.message.Iso8583Response;
import com.portfolio.agencybanking.iso8583.service.Iso8583Service;
import com.portfolio.agencybanking.ledger.service.LedgerService;
import com.portfolio.agencybanking.reversal.dto.ReversalResponse;
import com.portfolio.agencybanking.reversal.entity.ReversalRequest;
import com.portfolio.agencybanking.reversal.entity.ReversalStatus;
import com.portfolio.agencybanking.reversal.repository.ReversalRepository;
import com.portfolio.agencybanking.switching.adapter.PaymentSwitch;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReversalService {

    private static final int MAX_REVERSAL_REFERENCE_ATTEMPTS = 10;
    private static final String REVERSAL_TERMINAL_ID = "SYSTEM-REVERSAL";
    private static final String REVERSAL_MERCHANT_ID = "SIMULATOR-MERCHANT";

    private final ReversalRepository reversalRepository;
    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final LedgerService ledgerService;
    private final Iso8583Service iso8583Service;
    private final PaymentSwitch paymentSwitch;
    private final AuditService auditService;

    @Transactional
    public ReversalResponse reverseTransaction(UUID originalTransactionId, String reason) {
        return reversalRepository.findByOriginalTransactionId(originalTransactionId)
                .map(this::handleExistingReversal)
                .orElseGet(() -> createAndProcessReversal(originalTransactionId, reason));
    }

    @Transactional(readOnly = true)
    public ReversalResponse getByReversalReference(String reversalReference) {
        return reversalRepository.findByReversalReference(reversalReference)
                .map(this::toResponse)
                .orElseThrow(() -> new IllegalArgumentException("Reversal request not found"));
    }

    private ReversalResponse handleExistingReversal(ReversalRequest reversalRequest) {
        if (reversalRequest.getStatus() == ReversalStatus.SUCCESSFUL) {
            return toResponse(reversalRequest);
        }

        throw new IllegalArgumentException("Reversal request already exists for this transaction");
    }

    private ReversalResponse createAndProcessReversal(UUID originalTransactionId, String reason) {
        Transaction originalTransaction = transactionRepository.findById(originalTransactionId)
                .orElseThrow(() -> new IllegalArgumentException("Original transaction not found"));
        validateReversible(originalTransaction);

        ReversalRequest reversalRequest = ReversalRequest.builder()
                .originalTransaction(originalTransaction)
                .reversalReference(generateReversalReference())
                .status(ReversalStatus.PENDING)
                .reason(StringUtils.hasText(reason) ? reason.trim() : null)
                .build();
        ReversalRequest savedReversalRequest = reversalRepository.save(reversalRequest);

        auditService.record(
                originalTransaction.getInitiatedByUserId(),
                "REVERSAL_INITIATED",
                "REVERSAL",
                savedReversalRequest.getReversalReference(),
                "{\"transactionReference\":\"" + originalTransaction.getReference() + "\"}"
        );

        Iso8583Request isoRequest = iso8583Service.buildFinancialRequest(
                originalTransaction.getAmount(),
                REVERSAL_TERMINAL_ID,
                REVERSAL_MERCHANT_ID,
                originalTransaction.getCurrency()
        );
        Iso8583Response isoResponse = paymentSwitch.sendReversal(isoRequest);

        savedReversalRequest.setSwitchResponseCode(isoResponse.responseCode());
        if (!"00".equals(isoResponse.responseCode())) {
            savedReversalRequest.setStatus(ReversalStatus.FAILED);
            savedReversalRequest.setCompletedAt(Instant.now());
            ReversalRequest failedReversal = reversalRepository.save(savedReversalRequest);
            auditService.record(
                    originalTransaction.getInitiatedByUserId(),
                    "REVERSAL_FAILED",
                    "REVERSAL",
                    failedReversal.getReversalReference(),
                    "{\"transactionReference\":\"" + originalTransaction.getReference()
                            + "\",\"switchResponseCode\":\"" + isoResponse.responseCode() + "\"}"
            );
            return toResponse(failedReversal);
        }

        reverseWalletMovement(originalTransaction);
        ledgerService.recordReversal(originalTransaction);
        originalTransaction.setStatus(TransactionStatus.REVERSED);
        transactionRepository.save(originalTransaction);

        savedReversalRequest.setStatus(ReversalStatus.SUCCESSFUL);
        savedReversalRequest.setCompletedAt(Instant.now());
        ReversalRequest completedReversal = reversalRepository.save(savedReversalRequest);
        auditService.record(
                originalTransaction.getInitiatedByUserId(),
                "REVERSAL_COMPLETED",
                "REVERSAL",
                completedReversal.getReversalReference(),
                "{\"transactionReference\":\"" + originalTransaction.getReference() + "\"}"
        );

        return toResponse(completedReversal);
    }

    private void validateReversible(Transaction transaction) {
        if (transaction.getStatus() == TransactionStatus.REVERSED) {
            throw new IllegalArgumentException("Transaction is already reversed");
        }

        if (transaction.getStatus() != TransactionStatus.SUCCESSFUL) {
            throw new IllegalArgumentException("Only successful transactions can be reversed");
        }

        if (transaction.getType() == TransactionType.PAYMENT) {
            throw new IllegalArgumentException("Payment reversal is not supported yet");
        }
    }

    private void reverseWalletMovement(Transaction transaction) {
        if (transaction.getType() == TransactionType.TRANSFER) {
            credit(wallet(transaction.getSourceAccount().getId()), transaction.getAmount());
            debit(wallet(transaction.getDestinationAccount().getId()), transaction.getAmount());
            return;
        }

        if (transaction.getType() == TransactionType.WITHDRAWAL) {
            credit(wallet(transaction.getSourceAccount().getId()), transaction.getAmount());
            return;
        }

        if (transaction.getType() == TransactionType.DEPOSIT) {
            debit(wallet(transaction.getDestinationAccount().getId()), transaction.getAmount());
            return;
        }

        throw new IllegalArgumentException("Unsupported transaction type for reversal");
    }

    private Wallet wallet(UUID accountId) {
        return walletRepository.findByAccountIdForUpdate(accountId)
                .orElseThrow(() -> new IllegalArgumentException("Wallet not found for account"));
    }

    private void credit(Wallet wallet, BigDecimal amount) {
        wallet.setAvailableBalance(wallet.getAvailableBalance().add(amount));
        wallet.setLedgerBalance(wallet.getLedgerBalance().add(amount));
        walletRepository.save(wallet);
    }

    private void debit(Wallet wallet, BigDecimal amount) {
        BigDecimal newAvailableBalance = wallet.getAvailableBalance().subtract(amount);
        BigDecimal newLedgerBalance = wallet.getLedgerBalance().subtract(amount);

        if (newAvailableBalance.signum() < 0 || newLedgerBalance.signum() < 0) {
            throw new IllegalArgumentException("Reversal would create an invalid balance");
        }

        wallet.setAvailableBalance(newAvailableBalance);
        wallet.setLedgerBalance(newLedgerBalance);
        walletRepository.save(wallet);
    }

    private String generateReversalReference() {
        for (int attempt = 0; attempt < MAX_REVERSAL_REFERENCE_ATTEMPTS; attempt++) {
            String reversalReference = "REV-" + UUID.randomUUID().toString()
                    .replace("-", "")
                    .substring(0, 16)
                    .toUpperCase();

            if (!reversalRepository.existsByReversalReference(reversalReference)) {
                return reversalReference;
            }
        }

        throw new IllegalStateException("Could not generate a unique reversal reference");
    }

    private ReversalResponse toResponse(ReversalRequest reversalRequest) {
        Transaction originalTransaction = reversalRequest.getOriginalTransaction();
        return new ReversalResponse(
                reversalRequest.getId(),
                originalTransaction.getId(),
                originalTransaction.getReference(),
                reversalRequest.getReversalReference(),
                reversalRequest.getStatus(),
                reversalRequest.getReason(),
                reversalRequest.getSwitchResponseCode(),
                reversalRequest.getCreatedAt(),
                reversalRequest.getCompletedAt()
        );
    }
}
