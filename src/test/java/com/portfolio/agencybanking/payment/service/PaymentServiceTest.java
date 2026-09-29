package com.portfolio.agencybanking.payment.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.ledger.entity.LedgerEntry;
import com.portfolio.agencybanking.ledger.repository.LedgerEntryRepository;
import com.portfolio.agencybanking.payment.dto.InitiatePaymentRequest;
import com.portfolio.agencybanking.payment.dto.PaymentResponse;
import com.portfolio.agencybanking.payment.dto.VerifyPaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentStatus;
import com.portfolio.agencybanking.payment.repository.PaymentRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.entity.UserStatus;
import com.portfolio.agencybanking.user.repository.UserRepository;
import com.portfolio.agencybanking.wallet.entity.Wallet;
import com.portfolio.agencybanking.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PaymentProvider paymentProvider;

    @Mock
    private AuditService auditService;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    private PaymentService paymentService;
    private User user;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(
                paymentRepository,
                transactionRepository,
                userRepository,
                List.of(paymentProvider),
                auditService
        );
        user = User.builder()
                .id(UUID.randomUUID())
                .email("customer@example.com")
                .phoneNumber("08012345678")
                .passwordHash("hash")
                .role(Role.CUSTOMER)
                .status(UserStatus.ACTIVE)
                .build();
    }

    @Test
    void successfulPaymentInitiation() {
        stubNewPayment();
        when(paymentProvider.initiate(any(PaymentRequest.class)))
                .thenReturn(new PaymentProviderResponse("PAY-OK", PaymentStatus.SUCCESSFUL, "{\"status\":\"SUCCESSFUL\"}"));

        PaymentResponse response = paymentService.initiatePayment("customer@example.com", initiateRequest("idem-1", "100.00"));

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESSFUL);
        assertThat(response.providerReference()).isEqualTo("PAY-OK");
        verify(auditService).record(user.getId(), "PAYMENT_SUCCESSFUL", "PAYMENT", response.id().toString(), "{\"provider\":\"SIMULATOR\",\"providerReference\":\"PAY-OK\",\"status\":\"SUCCESSFUL\"}");
    }

    @Test
    void duplicateIdempotencyKeyDoesNotDuplicatePayment() {
        PaymentRequest existingPayment = paymentRequest(PaymentStatus.SUCCESSFUL);
        when(userRepository.findByEmail("customer@example.com")).thenReturn(Optional.of(user));
        when(paymentRepository.findByIdempotencyKey("idem-duplicate")).thenReturn(Optional.of(existingPayment));

        PaymentResponse response = paymentService.initiatePayment("customer@example.com", initiateRequest("idem-duplicate", "100.00"));

        assertThat(response.id()).isEqualTo(existingPayment.getId());
        verify(transactionRepository, never()).save(any(Transaction.class));
        verify(paymentProvider, never()).initiate(any(PaymentRequest.class));
    }

    @Test
    void successfulPaymentVerification() {
        PaymentRequest paymentRequest = paymentRequest(PaymentStatus.PENDING);
        when(userRepository.findByEmail("customer@example.com")).thenReturn(Optional.of(user));
        when(paymentRepository.findByProviderReference("PAY-VERIFY")).thenReturn(Optional.of(paymentRequest));
        when(paymentProvider.providerName()).thenReturn("SIMULATOR");
        when(paymentProvider.verify(paymentRequest))
                .thenReturn(new PaymentProviderResponse("PAY-VERIFY", PaymentStatus.SUCCESSFUL, "{\"verified\":true}"));
        when(paymentRepository.save(any(PaymentRequest.class))).thenAnswer(invocation -> persistedPayment(invocation.getArgument(0)));

        PaymentResponse response = paymentService.verifyPayment("customer@example.com", new VerifyPaymentRequest("PAY-VERIFY", null));

        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESSFUL);
        assertThat(paymentRequest.getTransaction().getStatus()).isEqualTo(TransactionStatus.SUCCESSFUL);
        verify(auditService).record(paymentRequest.getTransaction().getInitiatedByUserId(), "PAYMENT_VERIFIED", "PAYMENT", response.id().toString(), "{\"provider\":\"SIMULATOR\",\"providerReference\":\"PAY-VERIFY\",\"status\":\"SUCCESSFUL\"}");
    }

    @Test
    void failedPaymentVerification() {
        PaymentRequest paymentRequest = paymentRequest(PaymentStatus.PENDING);
        when(userRepository.findByEmail("customer@example.com")).thenReturn(Optional.of(user));
        when(paymentRepository.findByProviderReference("PAY-VERIFY")).thenReturn(Optional.of(paymentRequest));
        when(paymentProvider.providerName()).thenReturn("SIMULATOR");
        when(paymentProvider.verify(paymentRequest))
                .thenReturn(new PaymentProviderResponse("PAY-VERIFY", PaymentStatus.FAILED, "{\"verified\":true}"));
        when(paymentRepository.save(any(PaymentRequest.class))).thenAnswer(invocation -> persistedPayment(invocation.getArgument(0)));

        PaymentResponse response = paymentService.verifyPayment("customer@example.com", new VerifyPaymentRequest("PAY-VERIFY", null));

        assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(paymentRequest.getTransaction().getStatus()).isEqualTo(TransactionStatus.FAILED);
        assertThat(paymentRequest.getTransaction().getFailureReason()).isEqualTo("Payment provider returned FAILED");
    }

    @Test
    void paymentStatusTransitionRulesWork() {
        assertThat(paymentService.canTransition(PaymentStatus.PENDING, PaymentStatus.SUCCESSFUL)).isTrue();
        assertThat(paymentService.canTransition(PaymentStatus.PENDING, PaymentStatus.FAILED)).isTrue();
        assertThat(paymentService.canTransition(PaymentStatus.SUCCESSFUL, PaymentStatus.FAILED)).isFalse();
        assertThat(paymentService.canTransition(PaymentStatus.FAILED, PaymentStatus.SUCCESSFUL)).isFalse();
    }

    @Test
    void noDuplicateLedgerOrWalletMovement() {
        PaymentRequest existingPayment = paymentRequest(PaymentStatus.SUCCESSFUL);
        when(userRepository.findByEmail("customer@example.com")).thenReturn(Optional.of(user));
        when(paymentRepository.findByIdempotencyKey("idem-no-money-move")).thenReturn(Optional.of(existingPayment));

        paymentService.initiatePayment("customer@example.com", initiateRequest("idem-no-money-move", "100.00"));

        verifyNoInteractions(walletRepository);
        verifyNoInteractions(ledgerEntryRepository);
        verify(ledgerEntryRepository, never()).save(any(LedgerEntry.class));
        verify(walletRepository, never()).save(any(Wallet.class));
    }

    @Test
    void requestAndResponsePayloadDoesNotContainSensitiveSecrets() {
        stubNewPayment();
        when(paymentProvider.initiate(any(PaymentRequest.class)))
                .thenReturn(new PaymentProviderResponse("PAY-SAFE", PaymentStatus.SUCCESSFUL, "{\"token\":\"secret-value\"}"));

        paymentService.initiatePayment("customer@example.com", initiateRequest("idem-safe", "100.00"));

        verify(paymentRepository, atLeastOnce()).save(org.mockito.ArgumentMatchers.argThat(payment ->
                !payment.getRequestPayload().toLowerCase().contains("pin")
                        && !payment.getRequestPayload().toLowerCase().contains("cvv")
                        && "[REDACTED_SENSITIVE_PAYLOAD]".equals(payment.getResponsePayload())
        ));
    }

    private void stubNewPayment() {
        when(userRepository.findByEmail("customer@example.com")).thenReturn(Optional.of(user));
        when(paymentRepository.findByIdempotencyKey(any(String.class))).thenReturn(Optional.empty());
        when(transactionRepository.existsByReference(any(String.class))).thenReturn(false);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> persistedTransaction(invocation.getArgument(0)));
        when(paymentRepository.save(any(PaymentRequest.class))).thenAnswer(invocation -> persistedPayment(invocation.getArgument(0)));
        when(paymentProvider.providerName()).thenReturn("SIMULATOR");
    }

    private InitiatePaymentRequest initiateRequest(String idempotencyKey, String amount) {
        return new InitiatePaymentRequest(idempotencyKey, "SIMULATOR", new BigDecimal(amount), "NGN", "Provider payment");
    }

    private Transaction persistedTransaction(Transaction transaction) {
        if (transaction.getId() == null) {
            transaction.setId(UUID.randomUUID());
        }
        if (transaction.getCreatedAt() == null) {
            transaction.setCreatedAt(Instant.now());
        }
        return transaction;
    }

    private PaymentRequest persistedPayment(PaymentRequest paymentRequest) {
        Instant now = Instant.now();
        if (paymentRequest.getId() == null) {
            paymentRequest.setId(UUID.randomUUID());
        }
        if (paymentRequest.getCreatedAt() == null) {
            paymentRequest.setCreatedAt(now);
        }
        paymentRequest.setUpdatedAt(now);
        return paymentRequest;
    }

    private PaymentRequest paymentRequest(PaymentStatus status) {
        Transaction transaction = persistedTransaction(Transaction.builder()
                .reference("TXN-TEST")
                .idempotencyKey("PAYMENT-TXN")
                .status(TransactionStatus.PENDING)
                .amount(new BigDecimal("100.00"))
                .currency("NGN")
                .initiatedByUserId(user.getId())
                .build());
        return persistedPayment(PaymentRequest.builder()
                .transaction(transaction)
                .idempotencyKey("idem-duplicate")
                .provider("SIMULATOR")
                .providerReference("PAY-VERIFY")
                .amount(new BigDecimal("100.00"))
                .currency("NGN")
                .status(status)
                .requestPayload("{}")
                .responsePayload("{}")
                .build());
    }
}
