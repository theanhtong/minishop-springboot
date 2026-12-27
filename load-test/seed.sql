-- Creates a big shop: 10,000 products, 2,000 customers and 300,000 old orders.
-- Only for the empty load test database.
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- Every customer has the password "password123". The hash is the slow part, so all share one.
INSERT INTO users (email, hashed_password, full_name)
SELECT 'load' || n || '@example.com', hash, 'Load ' || n
FROM generate_series(1, 2000) n,
     (SELECT crypt('password123', gen_salt('bf', 10)) AS hash) h;

INSERT INTO products (name, price, stock)
SELECT 'Product ' || n, (10 + n % 990) * 1000, 100000
FROM generate_series(1, 10000) n;

INSERT INTO orders (user_id, status, payment_method, total_amount, idempotency_key, created_at,
                    recipient_name, recipient_phone, recipient_address)
SELECT u.first_id + n % 2000, 'PAID', 'COD', 200000, gen_random_uuid(), now() - (300001 - n) * interval '1 minute',
       'Load Test', '0901234567', '1 Test Street'
FROM generate_series(1, 300000) n,
     (SELECT min(id) AS first_id FROM users WHERE email LIKE 'load%') u;

INSERT INTO order_items (order_id, product_id, quantity, unit_price)
SELECT o.id, p.first_id + (o.id * 7 + i * 13) % 10000, 1, 100000
FROM orders o, generate_series(0, 1) i,
     (SELECT min(id) AS first_id FROM products WHERE name LIKE 'Product %') p;

INSERT INTO shipments (order_id, status, created_at, shipped_at, delivered_at)
SELECT id, 'DELIVERED', created_at, created_at, created_at FROM orders;

INSERT INTO outbox_events (order_id, type, payload, created_at, sent_at)
SELECT id, type, '{}', created_at, created_at
FROM orders, unnest(ARRAY['ORDER_CREATED', 'ORDER_PAID', 'ORDER_DELIVERED']) type;

INSERT INTO processed_events (consumer, event_id, processed_at)
SELECT 'email', id, created_at FROM outbox_events
UNION ALL
SELECT 'sold-count', id, created_at FROM outbox_events WHERE type = 'ORDER_DELIVERED';

ANALYZE;
