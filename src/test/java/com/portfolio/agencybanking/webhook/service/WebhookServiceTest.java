package com.portfolio.agencybanking.webhook.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.payment.entity.PaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentStatus;
import com.portfolio.agencybanking.payment.service.PaymentService;
import com.portfolio.agencybanking.transaction.entity.Transaction;
import com.portfolio.agencybanking.transaction.entity.TransactionStatus;
import com.portfolio.agencybanking.webhook.entity.WebhookEvent;
import com.portfolio.agencybanking.webhook.entity.WebhookProcessingStatus;
import com.portfolio.agencybanking.webhook.repository.WebhookRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookServiceTest {

    @Mock
    private WebhookRepository webhookRepository;

    @Mock
    private PaymentService paymentService;

    @Mock
    private AuditService auditService;

    private WebhookService webhookService;

    @BeforeEach
    void setUp() {
        webhookService = new WebhookService(webhookRepository, paymentService, auditService);
        ReflectionTestUtils.setField(webhookService, "simulatorWebhookSecret", "test-secret");
    }

    @Test
    void webhookProcessedSuccessfully() {
        PaymentRequest paymentRequest = paymentRequest(PaymentStatus.SUCCESSFUL);
        when(webhookRepository.existsByProviderAndEventId("SIMULATOR", "evt-1")).thenReturn(false);
        when(webhookRepository.save(any(WebhookEvent.class))).thenAnswer(invocation -> persistedWebhook(invocation.getArgument(0)));
        when(paymentService.applyWebhookUpdate("PAY-123", PaymentStatus.SUCCESSFUL)).thenReturn(paymentRequest);

        WebhookResult result = webhookService.processPaymentWebhook(signature("evt-1"), payload("evt-1", "SUCCESSFUL"));

        assertThat(result.status()).isEqualTo(WebhookProcessingStatus.PROCESSED);
        ArgumentCaptor<WebhookEvent> eventCaptor = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(webhookRepository, atLeastOnce()).save(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getProcessingStatus()).isEqualTo(WebhookProcessingStatus.PROCESSED);
        verify(auditService).record(paymentRequest.getTransaction().getInitiatedByUserId(), "WEBHOOK_PROCESSED", "WEBHOOK", "evt-1", "{\"provider\":\"SIMULATOR\",\"paymentId\":\"" + paymentRequest.getId() + "\"}");
    }

    @Test
    void duplicateWebhookIgnoredSafely() {
        when(webhookRepository.existsByProviderAndEventId("SIMULATOR", "evt-duplicate")).thenReturn(true);

        WebhookResult result = webhookService.processPaymentWebhook(signature("evt-duplicate"), payload("evt-duplicate", "SUCCESSFUL"));

        assertThat(result.status()).isEqualTo(WebhookProcessingStatus.IGNORED);
        verify(paymentService, never()).applyWebhookUpdate(any(String.class), any(PaymentStatus.class));
        verify(webhookRepository, never()).save(any(WebhookEvent.class));
    }

    @Test
    void oldWebhookCannotOverwriteTerminalStateIncorrectly() {
        PaymentRequest paymentRequest = paymentRequest(PaymentStatus.SUCCESSFUL);
        paymentRequest.getTransaction().setStatus(TransactionStatus.SUCCESSFUL);
        when(webhookRepository.existsByProviderAndEventId("SIMULATOR", "evt-old")).thenReturn(false);
        when(webhookRepository.save(any(WebhookEvent.class))).thenAnswer(invocation -> persistedWebhook(invocation.getArgument(0)));
        when(paymentService.applyWebhookUpdate("PAY-123", PaymentStatus.FAILED)).thenReturn(paymentRequest);

        WebhookResult result = webhookService.processPaymentWebhook(signature("evt-old"), payload("evt-old", "FAILED"));

        assertThat(result.status()).isEqualTo(WebhookProcessingStatus.PROCESSED);
        assertThat(paymentRequest.getStatus()).isEqualTo(PaymentStatus.SUCCESSFUL);
        assertThat(paymentRequest.getTransaction().getStatus()).isEqualTo(TransactionStatus.SUCCESSFUL);
    }

    @Test
    void invalidWebhookSignatureRejected() {
        assertThatThrownBy(() -> webhookService.processPaymentWebhook("bad-signature", payload("evt-bad", "SUCCESSFUL")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid webhook signature");

        verify(webhookRepository, never()).save(any(WebhookEvent.class));
        verify(paymentService, never()).applyWebhookUpdate(any(String.class), any(PaymentStatus.class));
    }

    @Test
    void webhookFailureIsAuditedAndMarkedFailed() {
        when(webhookRepository.existsByProviderAndEventId("SIMULATOR", "evt-fail")).thenReturn(false);
        when(webhookRepository.save(any(WebhookEvent.class))).thenAnswer(invocation -> persistedWebhook(invocation.getArgument(0)));
        when(paymentService.applyWebhookUpdate("PAY-123", PaymentStatus.SUCCESSFUL))
                .thenThrow(new IllegalArgumentException("Payment not found"));

        assertThatThrownBy(() -> webhookService.processPaymentWebhook(signature("evt-fail"), payload("evt-fail", "SUCCESSFUL")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Payment not found");

        ArgumentCaptor<WebhookEvent> eventCaptor = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(webhookRepository, org.mockito.Mockito.atLeastOnce()).save(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getProcessingStatus()).isEqualTo(WebhookProcessingStatus.FAILED);
        verify(auditService).record(null, "WEBHOOK_FAILED", "WEBHOOK", "evt-fail", "{\"reason\":\"Payment not found\"}");
    }

    private Map<String, Object> payload(String eventId, String status) {
        return Map.of(
                "provider", "SIMULATOR",
                "eventId", eventId,
                "eventType", "payment.status",
                "providerReference", "PAY-123",
                "status", status
        );
    }

    private String signature(String eventId) {
        return "test-secret:SIMULATOR:" + eventId;
    }

    private WebhookEvent persistedWebhook(WebhookEvent webhookEvent) {
        if (webhookEvent.getId() == null) {
            webhookEvent.setId(UUID.randomUUID());
        }
        if (webhookEvent.getReceivedAt() == null) {
            webhookEvent.setReceivedAt(Instant.now());
        }
        return webhookEvent;
    }

    private PaymentRequest paymentRequest(PaymentStatus status) {
        Transaction transaction = Transaction.builder()
                .id(UUID.randomUUID())
                .reference("TXN-WEBHOOK")
                .idempotencyKey("PAYMENT-WEBHOOK")
                .status(status == PaymentStatus.SUCCESSFUL ? TransactionStatus.SUCCESSFUL : TransactionStatus.PENDING)
                .amount(new BigDecimal("100.00"))
                .currency("NGN")
                .initiatedByUserId(UUID.randomUUID())
                .build();
        return PaymentRequest.builder()
                .id(UUID.randomUUID())
                .transaction(transaction)
                .idempotencyKey("idem-webhook")
                .provider("SIMULATOR")
                .providerReference("PAY-123")
                .amount(new BigDecimal("100.00"))
                .currency("NGN")
                .status(status)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }
}
