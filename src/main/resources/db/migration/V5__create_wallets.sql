CREATE TABLE wallets (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE,
    available_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    ledger_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_wallets_account FOREIGN KEY (account_id) REFERENCES accounts (id),
    CONSTRAINT chk_wallets_available_balance_non_negative CHECK (available_balance >= 0),
    CONSTRAINT chk_wallets_ledger_balance_non_negative CHECK (ledger_balance >= 0)
);
