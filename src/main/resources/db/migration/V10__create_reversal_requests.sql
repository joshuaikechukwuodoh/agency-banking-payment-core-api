CREATE TABLE reversal_requests (
    id UUID PRIMARY KEY,
    original_transaction_id UUID NOT NULL,
    reversal_reference VARCHAR(40) NOT NULL UNIQUE,
    status VARCHAR(30) NOT NULL,
    reason VARCHAR(255),
    switch_response_code VARCHAR(10),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_reversal_requests_transaction FOREIGN KEY (original_transaction_id) REFERENCES transactions (id),
    CONSTRAINT uq_reversal_requests_original_transaction UNIQUE (original_transaction_id),
    CONSTRAINT chk_reversal_requests_status CHECK (status IN ('PENDING', 'SUCCESSFUL', 'FAILED'))
);

CREATE INDEX idx_reversal_requests_status ON reversal_requests (status);
CREATE INDEX idx_reversal_requests_created_at ON reversal_requests (created_at);
