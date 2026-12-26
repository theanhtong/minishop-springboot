ALTER TABLE orders
    ADD COLUMN payment_method varchar(20) NOT NULL DEFAULT 'BANK_TRANSFER'
        CHECK (payment_method IN ('COD', 'BANK_TRANSFER')),
    ALTER COLUMN expires_at DROP NOT NULL,
    ADD CHECK ((payment_method = 'COD') = (expires_at IS NULL));

ALTER TABLE payments
    ADD COLUMN provider varchar(20),
    DROP CONSTRAINT payments_transaction_id_key,
    ADD UNIQUE (provider, transaction_id);
