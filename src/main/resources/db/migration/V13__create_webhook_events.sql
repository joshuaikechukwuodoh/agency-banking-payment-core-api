CREATE TABLE webhook_events (
    id UUID PRIMARY KEY,
    provider VARCHAR(40) NOT NULL,
    event_id VARCHAR(100) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload VARCHAR(4000) NOT NULL,
    processing_status VARCHAR(30) NOT NULL,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_webhook_events_provider_event UNIQUE (provider, event_id),
    CONSTRAINT chk_webhook_events_processing_status CHECK (processing_status IN ('RECEIVED', 'PROCESSING', 'PROCESSED', 'FAILED', 'IGNORED'))
);

CREATE INDEX idx_webhook_events_provider_event_id ON webhook_events (provider, event_id);
CREATE INDEX idx_webhook_events_received_at ON webhook_events (received_at);
