package com.portfolio.agencybanking.webhook.service;

import com.portfolio.agencybanking.webhook.entity.WebhookProcessingStatus;

public record WebhookResult(
        String eventId,
        WebhookProcessingStatus status
) {
}
