package com.portfolio.agencybanking.webhook.controller;

import com.portfolio.agencybanking.common.dto.ApiResponse;
import com.portfolio.agencybanking.webhook.service.WebhookResult;
import com.portfolio.agencybanking.webhook.service.WebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@Tag(name = "Webhook", description = "Provider callback APIs protected by provider signature validation")
public class WebhookController {

    private final WebhookService webhookService;

    @PostMapping("/api/webhooks/payment")
    @Operation(summary = "Receive payment webhook", description = "Public provider callback. Uses simulator signature validation instead of user JWT authentication.")
    public ResponseEntity<ApiResponse<WebhookResult>> paymentWebhook(
            @RequestHeader(name = "X-Simulator-Signature", required = false) String signature,
            @RequestBody Map<String, Object> payload
    ) {
        WebhookResult result = webhookService.processPaymentWebhook(signature, payload);
        return ResponseEntity.ok(ApiResponse.success("Webhook processed", result));
    }
}
