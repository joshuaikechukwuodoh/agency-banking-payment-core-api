package com.portfolio.agencybanking.webhook.service;

import com.portfolio.agencybanking.audit.service.AuditService;
import com.portfolio.agencybanking.payment.entity.PaymentRequest;
import com.portfolio.agencybanking.payment.entity.PaymentStatus;
import com.portfolio.agencybanking.payment.service.PaymentService;
import com.portfolio.agencybanking.webhook.entity.WebhookEvent;
import com.portfolio.agencybanking.webhook.entity.WebhookProcessingStatus;
import com.portfolio.agencybanking.webhook.repository.WebhookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WebhookService {

    private final WebhookRepository webhookRepository;
    private final PaymentService paymentService;
    private final AuditService auditService;

    @Value("${payment.simulator.webhook-secret:}")
    private String simulatorWebhookSecret;

    @Transactional
    public WebhookResult processPaymentWebhook(String signature, Map<String, Object> payload) {
        String provider = normalizeProvider(value(payload, "provider"));
        String eventId = requireText(value(payload, "eventId"), "eventId is required");
        String eventType = requireText(value(payload, "eventType"), "eventType is required");

        validateSignature(provider, eventId, signature);

        if (webhookRepository.existsByProviderAndEventId(provider, eventId)) {
            return new WebhookResult(eventId, WebhookProcessingStatus.IGNORED);
        }

        WebhookEvent webhookEvent = WebhookEvent.builder()
                .provider(provider)
                .eventId(eventId)
                .eventType(eventType)
                .payload(sanitizePayload(payload.toString()))
                .processingStatus(WebhookProcessingStatus.RECEIVED)
                .build();
        WebhookEvent savedWebhookEvent = webhookRepository.save(webhookEvent);
        auditService.record(null, "WEBHOOK_RECEIVED", "WEBHOOK", savedWebhookEvent.getEventId(), "{\"provider\":\"" + provider + "\"}");

        try {
            savedWebhookEvent.setProcessingStatus(WebhookProcessingStatus.PROCESSING);
            String providerReference = requireText(value(payload, "providerReference"), "providerReference is required");
            PaymentStatus paymentStatus = parsePaymentStatus(requireText(value(payload, "status"), "status is required"));
            PaymentRequest paymentRequest = paymentService.applyWebhookUpdate(providerReference, paymentStatus);

            savedWebhookEvent.setProcessingStatus(WebhookProcessingStatus.PROCESSED);
            savedWebhookEvent.setProcessedAt(Instant.now());
            webhookRepository.save(savedWebhookEvent);
            auditService.record(
                    paymentRequest.getTransaction().getInitiatedByUserId(),
                    "WEBHOOK_PROCESSED",
                    "WEBHOOK",
                    savedWebhookEvent.getEventId(),
                    "{\"provider\":\"" + provider + "\",\"paymentId\":\"" + paymentRequest.getId() + "\"}"
            );
            return new WebhookResult(eventId, WebhookProcessingStatus.PROCESSED);
        } catch (RuntimeException exception) {
            savedWebhookEvent.setProcessingStatus(WebhookProcessingStatus.FAILED);
            savedWebhookEvent.setProcessedAt(Instant.now());
            webhookRepository.save(savedWebhookEvent);
            auditService.record(null, "WEBHOOK_FAILED", "WEBHOOK", savedWebhookEvent.getEventId(), "{\"reason\":\"" + exception.getMessage() + "\"}");
            throw exception;
        }
    }

    private void validateSignature(String provider, String eventId, String signature) {
        if (!"SIMULATOR".equals(provider)) {
            throw new IllegalArgumentException("Unsupported webhook provider");
        }

        if (!StringUtils.hasText(simulatorWebhookSecret)) {
            throw new IllegalArgumentException("Webhook signature secret is not configured");
        }

        String expectedSignature = simulatorWebhookSecret + ":" + provider + ":" + eventId;
        if (!expectedSignature.equals(signature)) {
            throw new IllegalArgumentException("Invalid webhook signature");
        }
    }

    private PaymentStatus parsePaymentStatus(String status) {
        try {
            return PaymentStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Unsupported payment status");
        }
    }

    private String normalizeProvider(String provider) {
        return requireText(provider, "provider is required").toUpperCase(Locale.ROOT);
    }

    private String value(Map<String, Object> payload, String key) {
        if (payload == null || payload.get(key) == null) {
            return null;
        }

        return payload.get(key).toString();
    }

    private String requireText(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(message);
        }

        return value.trim();
    }

    private String sanitizePayload(String payload) {
        if (!StringUtils.hasText(payload)) {
            return "{}";
        }

        String lowerPayload = payload.toLowerCase(Locale.ROOT);
        if (lowerPayload.contains("pin") || lowerPayload.contains("cvv") || lowerPayload.contains("secret")
                || lowerPayload.contains("token") || lowerPayload.contains("authorization")) {
            return "[REDACTED_SENSITIVE_PAYLOAD]";
        }

        return payload.length() > 4000 ? payload.substring(0, 4000) : payload;
    }
}
