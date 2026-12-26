CREATE TABLE users (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email           varchar(255) NOT NULL UNIQUE CHECK (email = lower(email)),
    hashed_password varchar(255) NOT NULL,
    full_name       varchar(100) NOT NULL,
    role            varchar(20)  NOT NULL DEFAULT 'CUSTOMER' CHECK (role IN ('CUSTOMER', 'ADMIN')),
    created_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE products (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       varchar(200) NOT NULL,
    price      bigint       NOT NULL CHECK (price > 0),
    stock      integer      NOT NULL CHECK (stock >= 0),
    sold_count bigint       NOT NULL DEFAULT 0 CHECK (sold_count >= 0),
    created_at timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE orders (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id         bigint      NOT NULL REFERENCES users (id),
    status          varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'CANCELLED')),
    total_amount    bigint      NOT NULL CHECK (total_amount > 0),
    idempotency_key uuid        NOT NULL,
    expires_at      timestamptz NOT NULL,
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, idempotency_key)
);

CREATE INDEX idx_orders_pending_expires_at ON orders (expires_at) WHERE status = 'PENDING';

CREATE TABLE order_items (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id   bigint  NOT NULL REFERENCES orders (id),
    product_id bigint  NOT NULL REFERENCES products (id),
    quantity   integer NOT NULL CHECK (quantity > 0),
    unit_price bigint  NOT NULL CHECK (unit_price > 0),
    UNIQUE (order_id, product_id)
);

CREATE TABLE payments (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id       bigint REFERENCES orders (id),
    transaction_id varchar(100) NOT NULL UNIQUE,
    amount         bigint       NOT NULL CHECK (amount > 0),
    status         varchar(20)  NOT NULL CHECK (status IN ('PAID', 'REFUND_REQUIRED')),
    created_at     timestamptz  NOT NULL DEFAULT now(),
    CHECK (status = 'REFUND_REQUIRED' OR order_id IS NOT NULL)
);

CREATE UNIQUE INDEX idx_payments_one_paid_per_order ON payments (order_id) WHERE status = 'PAID';

CREATE TABLE outbox_events (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id   bigint      NOT NULL REFERENCES orders (id),
    type       varchar(50) NOT NULL,
    payload    jsonb       NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    sent_at    timestamptz
);

CREATE INDEX idx_outbox_events_unsent ON outbox_events (id) WHERE sent_at IS NULL;

CREATE TABLE processed_events (
    consumer     varchar(50) NOT NULL,
    event_id     bigint      NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (consumer, event_id)
);
