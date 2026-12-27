# Mini Shop

A small online shop API built with Java and Spring Boot.
The goal is to learn how an order works from start to end: reserve stock, pay, and send events
without overselling or losing anything.

> **Note:** This is a personal learning project, not a real shop.
> Please do not use it with real money or real user data.

## Status

Work in progress. Users can register, log in, see products, fill a cart, place an order and pay for it. Admins can manage products and deliver orders. Customers get emails about their orders.

## Tech stack

Java 21, Spring Boot 4, Spring Security, Spring Data JPA, PostgreSQL 17, Redis, Kafka, Flyway, Swagger,
Docker, Mailpit, JUnit, Testcontainers

## Database

| Table | What it stores |
|---|---|
| `users` | Customers and admins |
| `products` | Name, price, stock and sold count |
| `orders` | Status, payment method, recipient, total, expiry time and idempotency key |
| `order_items` | Quantity and the price at the time of the order |
| `shipments` | Where the goods of an order are |
| `payments` | Money that arrived, including money that needs a refund |
| `outbox_events` | Events for Kafka. `sent_at` is empty until Kafka has them |
| `processed_events` | Events that each consumer already handled |

Money is stored as whole numbers of VND.

## Getting started

You need Docker. Java 21 is only needed for development.

1. Copy `.env.example` to `.env`.
2. Set `POSTGRES_PASSWORD`, `ADMIN_PASSWORD`, `JWT_SECRET` and `PAYMENT_WEBHOOK_SECRET`. You can create a secret with:

   ```bash
   openssl rand -base64 32
   ```

3. Start everything:

   ```bash
   docker compose --profile app up -d --build
   ```

4. Open Swagger at `http://localhost:8082/swagger-ui.html` and read the emails at `http://localhost:8026`.

### Development

Run PostgreSQL, Redis, Kafka and Mailpit in Docker, and the app on your machine:

```bash
docker compose up -d
./mvnw spring-boot:run
```

## Demo data

Start the app with the `demo` profile to create users and products to try.
It is safe to start it more than once.

```bash
./mvnw spring-boot:run "-Dspring-boot.run.profiles=demo"
```

If the app runs in Docker, add `SPRING_PROFILES_ACTIVE=demo` to `.env` before you start it.

| Email | Password | Role |
|---|---|---|
| `alice@example.com` | `password123` | Customer |
| `bob@example.com` | `password123` | Customer |
| `manager@example.com` | `password123` | Admin |

Never use this profile in production, because everyone can read these passwords.

## Try it with Postman

The `postman/collections/Mini Shop API` folder has a request for every endpoint, with tests.

1. Start the app with the [demo data](#demo-data).
2. Open this project folder in Postman 12.
3. Run the whole collection, or run both login requests first. They save the tokens for the other requests.

## API

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/auth/register` | Public | Create a customer |
| POST | `/auth/login` | Public | Get an access token (15 minutes) and a refresh token (7 days) |
| POST | `/auth/refresh` | Refresh token | Get a new access token |
| POST | `/auth/logout` | Refresh token | Delete the refresh token |
| GET | `/users/me` | Logged in | My profile |
| GET | `/products?page=0&size=20` | Public | List products |
| GET | `/products/{id}` | Public | One product, cached in Redis for 5 minutes |
| GET | `/cart` | Logged in | My cart with the current prices |
| PUT | `/cart/items/{productId}` | Logged in | Add an item or change its quantity |
| DELETE | `/cart/items/{productId}` | Logged in | Remove an item |
| POST | `/orders` | Logged in | Order everything in my cart |
| GET | `/orders?page=0&size=20` | Logged in | My orders, newest first |
| GET | `/orders/{id}` | Logged in | One of my orders with its items |
| POST | `/orders/{id}/cancel` | Logged in | Cancel my order before it is shipped |
| GET | `/orders/{id}/payment` | Logged in | How to pay: amount, transfer content and QR code |
| POST | `/payments/webhook` | Signature | The payment gateway reports money here |
| POST | `/simulator/transfers` | Logged in | Pretend to pay. Only with `PAYMENT_PROVIDER=simulator` |
| POST | `/admin/products` | Admin | Add a product with no stock |
| PUT | `/admin/products/{id}` | Admin | Change the name and price |
| POST | `/admin/products/{id}/stock` | Admin | Add stock |
| POST | `/admin/orders/{id}/cancel` | Admin | Cancel any order before it is shipped |
| POST | `/admin/orders/{id}/ship` | Admin | The goods left the warehouse |
| POST | `/admin/orders/{id}/delivered` | Admin | The customer has the goods. A COD order becomes `PAID` |
| POST | `/admin/orders/{id}/delivery-failed` | Admin | The goods are on the way back |
| POST | `/admin/orders/{id}/returned` | Admin | The goods are back. Say how many can be sold again |

Send the access token in the `Authorization: Bearer <token>` header.
The only admin is created from `ADMIN_EMAIL` and `ADMIN_PASSWORD` when the app starts.

## How placing an order works

`POST /orders` needs a `paymentMethod` (`BANK_TRANSFER` or `COD`), a `recipient` and an `Idempotency-Key` header with a UUID. Sending the same key again returns the same order.

Everything happens in one transaction, so it all succeeds or nothing changes:

1. Lock the user, so two clicks run one after the other.
2. Take the stock with `UPDATE ... SET stock = stock - n WHERE id = ? AND stock >= n`.
   Products are always updated in ascending id order to avoid deadlocks.
3. Save the order as `PENDING` with the current prices. A bank transfer order expires after 15 minutes.
4. Save an `ORDER_CREATED` event in `outbox_events`.

After the commit, the ordered items are removed from the cart. A user can have at most 3 unpaid orders.

## How payment works

An order can be paid only while it is `PENDING`. Every change locks the order first, so when a payment
and the expiry happen at the same moment, only one of them wins.

| Method | `PAID` when | Expires |
|---|---|---|
| `BANK_TRANSFER` | The webhook reports the exact amount | After 15 minutes, checked every 10 seconds |
| `COD` | The goods are delivered | Never |

The webhook checks the HMAC signature first. Then:

| Money that arrives | Result |
|---|---|
| Exact amount for a `PENDING` order | Payment `PAID`, order `PAID`, `ORDER_PAID` event |
| Wrong amount, paid twice, order cancelled or unknown | Payment `REFUND_REQUIRED`, the order does not change |
| The same transaction again | Ignored |

Refunds are only marked. Sending the money back is manual.

### Payment gateways

Each gateway is one class that implements `PaymentGateway`. `PAYMENT_PROVIDER` chooses which one runs.

- `simulator`: no real money. Any logged-in user can mark an order as paid, so never use it in production.
- `sepay`: shows a VietQR code. Set `SEPAY_BANK` and `SEPAY_ACCOUNT`, then create a SePay webhook to
  `https://<your-domain>/payments/webhook` with HMAC-SHA256 and put its key in `PAYMENT_WEBHOOK_SECRET`.
  It is tested with sample data from the SePay docs, not with a real account.

## How delivery and stock work

The order status is about the money. The shipment status is about the goods.

```text
PREPARING --> SHIPPING --> DELIVERED
    |             |
    |             +--> RETURNING --> RETURNED
    +--> CANCELLED
```

A `COD` order gets a shipment at once. A `BANK_TRANSFER` order gets one after the payment.

Stock is taken when the order is placed. It comes back only when the goods are really in the warehouse:

| What happens | Stock | Money that was paid |
|---|---|---|
| Expired, or cancelled before shipping | All of it comes back at once | `REFUND_REQUIRED` |
| Delivery failed, goods on the way back | Does not change yet | Does not change yet |
| Goods returned | Only the good items come back | `REFUND_REQUIRED` |

A shipped order cannot be cancelled. Returns after a delivery are not supported.

### Delivery simulator

With `SHIPMENT_SIMULATOR_ENABLED=true`, a job plays the delivery company. An order ships after 1 minute
and arrives 1 minute later. About 20% of the deliveries fail and go to `RETURNING`.
Then an admin checks the goods and calls `returned`. Never use it in production,
because it marks `COD` orders as paid.

## How events work

An email must not slow down an order, and an order must not fail because Kafka is down.
So the order only saves an event in its own transaction (the outbox pattern):

```text
order + outbox_events (one transaction)
      |
      |  job, every second
      v
Kafka topic order-events
      |
      +--> group "email"       sends an email
      +--> group "sold-count"  adds to sold_count when the order is delivered
```

| Problem | What happens |
|---|---|
| Kafka is down | Orders still work. The events wait in the table and are sent later |
| The app stops before it saves `sent_at` | The event is sent again, so it can arrive twice |
| An event arrives twice | `processed_events` already has its id, so it is skipped |
| A consumer fails | It tries 5 more times in about 30 seconds, then moves the message to `order-events-dlt` |

- `sold_count` and `processed_events` change in one transaction, so nothing is counted twice.
- An email cannot be part of a transaction. If the app stops right after sending one, it can be sent again.
- Events of the same order use the same key, so they stay in order.
- Messages in `order-events-dlt` are kept but not sent again automatically.

A `COD` order gets no payment email, because it is paid at the moment of the delivery.

## Run the tests

Docker must be running. The tests use a temporary database, Redis and Kafka.

```bash
./mvnw test
```
