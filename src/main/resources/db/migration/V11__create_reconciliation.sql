CREATE TABLE reconciliation_runs (
    id UUID PRIMARY KEY,
    run_reference VARCHAR(40) NOT NULL UNIQUE,
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(30) NOT NULL,
    total_records INTEGER NOT NULL,
    matched_records INTEGER NOT NULL,
    mismatched_records INTEGER NOT NULL,
    missing_internal_records INTEGER NOT NULL,
    missing_external_records INTEGER NOT NULL,
    CONSTRAINT chk_reconciliation_runs_status CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETED', 'FAILED'))
);

CREATE TABLE reconciliation_entries (
    id UUID PRIMARY KEY,
    run_id UUID NOT NULL,
    transaction_id UUID,
    internal_reference VARCHAR(40),
    external_reference VARCHAR(80),
    internal_amount NUMERIC(19, 2),
    external_amount NUMERIC(19, 2),
    internal_status VARCHAR(30),
    external_status VARCHAR(30),
    status VARCHAR(30) NOT NULL,
    mismatch_reason VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_reconciliation_entries_run FOREIGN KEY (run_id) REFERENCES reconciliation_runs (id),
    CONSTRAINT fk_reconciliation_entries_transaction FOREIGN KEY (transaction_id) REFERENCES transactions (id),
    CONSTRAINT chk_reconciliation_entries_status CHECK (status IN ('MATCHED', 'MISMATCHED', 'MISSING_INTERNAL', 'MISSING_EXTERNAL'))
);

CREATE INDEX idx_reconciliation_entries_run_id ON reconciliation_entries (run_id);
CREATE INDEX idx_reconciliation_entries_status ON reconciliation_entries (status);
CREATE INDEX idx_reconciliation_entries_internal_reference ON reconciliation_entries (internal_reference);
CREATE INDEX idx_reconciliation_entries_external_reference ON reconciliation_entries (external_reference);
