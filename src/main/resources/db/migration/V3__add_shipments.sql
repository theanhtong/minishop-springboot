ALTER TABLE orders
    ADD COLUMN recipient_name    varchar(100) NOT NULL DEFAULT 'Unknown',
    ADD COLUMN recipient_phone   varchar(20)  NOT NULL DEFAULT 'Unknown',
    ADD COLUMN recipient_address varchar(300) NOT NULL DEFAULT 'Unknown';

-- The defaults were only for orders that already exist.
ALTER TABLE orders
    ALTER COLUMN recipient_name DROP DEFAULT,
    ALTER COLUMN recipient_phone DROP DEFAULT,
    ALTER COLUMN recipient_address DROP DEFAULT;

CREATE TABLE shipments (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id     bigint      NOT NULL UNIQUE REFERENCES orders (id),
    status       varchar(20) NOT NULL DEFAULT 'PREPARING' CHECK (status IN
        ('PREPARING', 'SHIPPING', 'DELIVERED', 'RETURNING', 'RETURNED', 'CANCELLED')),
    created_at   timestamptz NOT NULL DEFAULT now(),
    shipped_at   timestamptz,
    delivered_at timestamptz,
    returned_at  timestamptz
);

-- Old COD orders became PAID when the cash arrived, so they were already delivered.
INSERT INTO shipments (order_id, status, shipped_at, delivered_at)
SELECT id, 'DELIVERED', now(), now() FROM orders WHERE status = 'PAID' AND payment_method = 'COD';

INSERT INTO shipments (order_id)
SELECT id FROM orders
WHERE (status = 'PAID' AND payment_method = 'BANK_TRANSFER')
   OR (status = 'PENDING' AND payment_method = 'COD');
