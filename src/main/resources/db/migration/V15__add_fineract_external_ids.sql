ALTER TABLE customers
    ADD COLUMN fineract_customer_id BIGINT UNIQUE;

ALTER TABLE accounts
    ADD COLUMN fineract_account_id BIGINT UNIQUE;
