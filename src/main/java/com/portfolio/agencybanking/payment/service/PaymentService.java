package com.portfolio.agencybanking.payment.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.payment.dto.InitiatePaymentRequest;
import com.portfolio.agencybanking.payment.dto.PaymentResponse;
import com.portfolio.agencybanking.payment.dto.VerifyPaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentStatus;
import com.portfolio.agencybanking.payment.repository.PaymentRepository;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.transaction.entity.TransactionType;
import com.portfolio.agencybanking.transaction.repository.TransactionRepository;
import com.portfolio.agencybanking.user.entity.Role;
import com.portfolio.agencybanking.user.entity.User;
import com.portfolio.agencybanking.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final int MAX_REFERENCE_ATTEMPTS = 10;

    private final PaymentRepository paymentRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final List<PaymentProvider> paymentProviders;
    private final AuditService auditService;

    @Transactional
    public PaymentResponse initiatePayment(String authenticatedEmail, InitiatePaymentRequest request) {
        User user = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
        validateAmount(request.amount());
        String idempotencyKey = requireText(request.idempotencyKey(), "Idempotency key is required");

        return paymentRepository.findByIdempotencyKey(idempotencyKey)
                .map(this::toResponse)
                .orElseGet(() -> processNewPayment(user, request, idempotencyKey));
    }

    @Transactional
    public PaymentResponse verifyPayment(String authenticatedEmail, VerifyPaymentRequest request) {
        User user = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
        PaymentRequest paymentRequest = findPaymentForVerification(request);
        if (user.getRole() != Role.ADMIN && !user.getId().equals(paymentRequest.getTransaction().getInitiatedByUserId())) {
            throw new AccessDeniedException("Payment does not belong to authenticated user");
        }

        PaymentProvider provider = provider(paymentRequest.getProvider());
        PaymentProviderResponse providerResponse = provider.verify(paymentRequest);
        applyProviderResponse(paymentRequest, providerResponse);
        PaymentRequest savedPaymentRequest = paymentRepository.save(paymentRequest);

        auditService.record(
                paymentRequest.getTransaction().getInitiatedByUserId(),
                "PAYMENT_VERIFIED",
                "PAYMENT",
                savedPaymentRequest.getId().toString(),
                paymentMetadata(savedPaymentRequest)
        );
        return toResponse(savedPaymentRequest);
    }

    @Transactional
    public PaymentRequest applyWebhookUpdate(String providerReference, PaymentStatus providerStatus) {
        PaymentRequest paymentRequest = paymentRepository.findByProviderReference(providerReference)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found"));

        updateStatus(paymentRequest, providerStatus);
        return paymentRepository.save(paymentRequest);
    }

    public boolean canTransition(PaymentStatus currentStatus, PaymentStatus nextStatus) {
        if (currentStatus == nextStatus) {
            return true;
        }

        return currentStatus == PaymentStatus.PENDING
                && (nextStatus == PaymentStatus.SUCCESSFUL || nextStatus == PaymentStatus.FAILED);
    }

    private PaymentResponse processNewPayment(User user, InitiatePaymentRequest request, String idempotencyKey) {
        Transaction transaction = createPaymentTransaction(user, request, idempotencyKey);
        PaymentRequest paymentRequest = PaymentRequest.builder()
                .transaction(transaction)
                .idempotencyKey(idempotencyKey)
                .provider(normalizeProvider(request.provider()))
                .amount(request.amount())
                .currency(request.currency().trim().toUpperCase(Locale.ROOT))
                .status(PaymentStatus.PENDING)
                .requestPayload(safeRequestPayload(request))
                .build();
        PaymentRequest savedPaymentRequest = paymentRepository.save(paymentRequest);
        auditService.record(user.getId(), "PAYMENT_INITIATED", "PAYMENT", savedPaymentRequest.getId().toString(), paymentMetadata(savedPaymentRequest));

        PaymentProviderResponse providerResponse = provider(savedPaymentRequest.getProvider()).initiate(savedPaymentRequest);
        applyProviderResponse(savedPaymentRequest, providerResponse);
        PaymentRequest completedPaymentRequest = paymentRepository.save(savedPaymentRequest);
        auditTerminalStatus(completedPaymentRequest);
        return toResponse(completedPaymentRequest);
    }

    private PaymentRequest findPaymentForVerification(VerifyPaymentRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Verification request is required");
        }

        if (StringUtils.hasText(request.providerReference())) {
            return paymentRepository.findByProviderReference(request.providerReference().trim())
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
        }

        if (StringUtils.hasText(request.idempotencyKey())) {
            return paymentRepository.findByIdempotencyKey(request.idempotencyKey().trim())
                    .orElseThrow(() -> new IllegalArgumentException("Payment not found"));
        }

        throw new IllegalArgumentException("Provider reference or idempotency key is required");
    }

    private void applyProviderResponse(PaymentRequest paymentRequest, PaymentProviderResponse providerResponse) {
        if (StringUtils.hasText(providerResponse.providerReference())) {
            paymentRequest.setProviderReference(providerResponse.providerReference().trim());
        }
        paymentRequest.setResponsePayload(sanitizePayload(providerResponse.safePayload()));
        updateStatus(paymentRequest, providerResponse.status());
    }

    private void updateStatus(PaymentRequest paymentRequest, PaymentStatus nextStatus) {
        PaymentStatus currentStatus = paymentRequest.getStatus();
        if (!canTransition(currentStatus, nextStatus)) {
            return;
        }

        paymentRequest.setStatus(nextStatus);
        Transaction transaction = paymentRequest.getTransaction();
        if (nextStatus == PaymentStatus.SUCCESSFUL && transaction.getStatus() == TransactionStatus.PENDING) {
            transaction.setStatus(TransactionStatus.SUCCESSFUL);
            transaction.setCompletedAt(Instant.now());
            transactionRepository.save(transaction);
        } else if (nextStatus == PaymentStatus.FAILED && transaction.getStatus() == TransactionStatus.PENDING) {
            transaction.setStatus(TransactionStatus.FAILED);
            transaction.setFailureReason("Payment provider returned FAILED");
            transaction.setCompletedAt(Instant.now());
            transactionRepository.save(transaction);
        }
    }

    private Transaction createPaymentTransaction(User user, InitiatePaymentRequest request, String idempotencyKey) {
        Transaction transaction = Transaction.builder()
                .reference(generateTransactionReference())
                .idempotencyKey(transactionIdempotencyKey(idempotencyKey))
                .type(TransactionType.PAYMENT)
                .status(TransactionStatus.PENDING)
                .amount(request.amount())
                .currency(request.currency().trim().toUpperCase(Locale.ROOT))
                .description(StringUtils.hasText(request.description()) ? request.description().trim() : "External payment")
                .initiatedByUserId(user.getId())
                .build();
        return transactionRepository.save(transaction);
    }

    private PaymentProvider provider(String providerName) {
        String normalizedProviderName = normalizeProvider(providerName);
        return paymentProviders.stream()
                .filter(paymentProvider -> paymentProvider.providerName().equals(normalizedProviderName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported payment provider"));
    }

    private String generateTransactionReference() {
        for (int attempt = 0; attempt < MAX_REFERENCE_ATTEMPTS; attempt++) {
            String reference = "TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
            if (!transactionRepository.existsByReference(reference)) {
                return reference;
            }
        }

        throw new IllegalStateException("Could not generate a unique transaction reference");
    }

    private String transactionIdempotencyKey(String paymentIdempotencyKey) {
        return "PAY-" + UUID.nameUUIDFromBytes(paymentIdempotencyKey.getBytes(StandardCharsets.UTF_8));
    }

    private void auditTerminalStatus(PaymentRequest paymentRequest) {
        if (paymentRequest.getStatus() == PaymentStatus.SUCCESSFUL) {
            auditService.record(paymentRequest.getTransaction().getInitiatedByUserId(), "PAYMENT_SUCCESSFUL", "PAYMENT", paymentRequest.getId().toString(), paymentMetadata(paymentRequest));
        } else if (paymentRequest.getStatus() == PaymentStatus.FAILED) {
            auditService.record(paymentRequest.getTransaction().getInitiatedByUserId(), "PAYMENT_FAILED", "PAYMENT", paymentRequest.getId().toString(), paymentMetadata(paymentRequest));
        }
    }

    private String safeRequestPayload(InitiatePaymentRequest request) {
        return "{\"provider\":\"" + normalizeProvider(request.provider())
                + "\",\"amount\":\"" + request.amount()
                + "\",\"currency\":\"" + request.currency().trim().toUpperCase(Locale.ROOT) + "\"}";
    }

    private String sanitizePayload(String payload) {
        if (!StringUtils.hasText(payload)) {
            return null;
        }

        String lowerPayload = payload.toLowerCase(Locale.ROOT);
        if (lowerPayload.contains("pin") || lowerPayload.contains("cvv") || lowerPayload.contains("secret")
                || lowerPayload.contains("token") || lowerPayload.contains("authorization")) {
            return "[REDACTED_SENSITIVE_PAYLOAD]";
        }

        return payload.length() > 2000 ? payload.substring(0, 2000) : payload;
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
    }

    private String normalizeProvider(String providerName) {
        return requireText(providerName, "Provider is required").toUpperCase(Locale.ROOT);
    }

    private String requireText(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(message);
        }

        return value.trim();
    }

    private String paymentMetadata(PaymentRequest paymentRequest) {
        return "{\"provider\":\"" + paymentRequest.getProvider()
                + "\",\"providerReference\":\"" + paymentRequest.getProviderReference()
                + "\",\"status\":\"" + paymentRequest.getStatus().name() + "\"}";
    }

    private PaymentResponse toResponse(PaymentRequest paymentRequest) {
        Transaction transaction = paymentRequest.getTransaction();
        return new PaymentResponse(
                paymentRequest.getId(),
                transaction.getId(),
                transaction.getReference(),
                paymentRequest.getIdempotencyKey(),
                paymentRequest.getProvider(),
                paymentRequest.getProviderReference(),
                paymentRequest.getAmount(),
                paymentRequest.getCurrency(),
                paymentRequest.getStatus(),
                paymentRequest.getCreatedAt(),
                paymentRequest.getUpdatedAt()
        );
    }
}
