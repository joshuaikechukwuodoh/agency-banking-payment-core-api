CREATE TABLE payment_requests (
    id UUID PRIMARY KEY,
    transaction_id UUID NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    provider VARCHAR(40) NOT NULL,
    provider_reference VARCHAR(80) UNIQUE,
    amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(30) NOT NULL,
    request_payload VARCHAR(2000),
    response_payload VARCHAR(2000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_payment_requests_transaction FOREIGN KEY (transaction_id) REFERENCES transactions (id),
    CONSTRAINT chk_payment_requests_status CHECK (status IN ('PENDING', 'SUCCESSFUL', 'FAILED')),
    CONSTRAINT chk_payment_requests_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_payment_requests_currency CHECK (LENGTH(currency) = 3 AND currency = UPPER(currency))
);

CREATE INDEX idx_payment_requests_transaction_id ON payment_requests (transaction_id);
CREATE INDEX idx_payment_requests_provider_reference ON payment_requests (provider_reference);
CREATE INDEX idx_payment_requests_created_at ON payment_requests (created_at);
