CREATE TABLE settlement_batches (
    id UUID PRIMARY KEY,
    batch_reference VARCHAR(40) NOT NULL UNIQUE,
    settlement_date DATE NOT NULL,
    gross_amount NUMERIC(19, 2) NOT NULL,
    fees_amount NUMERIC(19, 2) NOT NULL,
    net_amount NUMERIC(19, 2) NOT NULL,
    status VARCHAR(30) NOT NULL,
    transaction_count INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT chk_settlement_batches_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_settlement_batches_amounts_non_negative CHECK (gross_amount >= 0 AND fees_amount >= 0 AND net_amount >= 0)
);

CREATE TABLE settlement_entries (
    id UUID PRIMARY KEY,
    batch_id UUID NOT NULL,
    transaction_id UUID NOT NULL UNIQUE,
    transaction_reference VARCHAR(40) NOT NULL,
    party_id UUID NOT NULL,
    gross_amount NUMERIC(19, 2) NOT NULL,
    fee_amount NUMERIC(19, 2) NOT NULL,
    net_amount NUMERIC(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_settlement_entries_batch FOREIGN KEY (batch_id) REFERENCES settlement_batches (id),
    CONSTRAINT fk_settlement_entries_transaction FOREIGN KEY (transaction_id) REFERENCES transactions (id),
    CONSTRAINT chk_settlement_entries_amounts_non_negative CHECK (gross_amount >= 0 AND fee_amount >= 0 AND net_amount >= 0),
    CONSTRAINT chk_settlement_entries_currency CHECK (LENGTH(currency) = 3 AND currency = UPPER(currency))
);

CREATE INDEX idx_settlement_batches_created_at ON settlement_batches (created_at);
CREATE INDEX idx_settlement_batches_settlement_date ON settlement_batches (settlement_date);
CREATE INDEX idx_settlement_entries_batch_id ON settlement_entries (batch_id);
CREATE INDEX idx_settlement_entries_party_id ON settlement_entries (party_id);
