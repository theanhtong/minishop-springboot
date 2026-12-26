# Mini Shop

A small online shop API built with Java and Spring Boot.
The goal is to learn how an order works from start to end: reserve stock, pay, and send events
without overselling or losing anything.

> **Note:** This is a personal learning project, not a real shop.
> Please do not use it with real money or real user data.

## Status

Work in progress. Users can register, log in, see products, fill a cart, place an order and pay for it. Admins can manage products and cash on delivery orders. Events are saved but not sent yet.

## Tech stack

Java 21, Spring Boot 4, Spring Security, Spring Data JPA, PostgreSQL 17, Redis, Flyway, Swagger,
Docker, JUnit, Testcontainers

## Database

| Table | What it stores |
|---|---|
| `users` | Customers and admins |
| `products` | Name, price, stock and sold count |
| `orders` | Status, payment method, total, expiry time and idempotency key |
| `order_items` | Quantity and the price at the time of the order |
| `payments` | Money that arrived, including money that needs a refund |
| `outbox_events` | Events that wait to be sent |
| `processed_events` | Events that were already handled |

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

4. Open Swagger at `http://localhost:8082/swagger-ui.html`.

### Development

Run only PostgreSQL and Redis in Docker, and the app on your machine:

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
| GET | `/orders/{id}/payment` | Logged in | How to pay: amount, transfer content and QR code |
| POST | `/payments/webhook` | Signature | The payment gateway reports money here |
| POST | `/simulator/transfers` | Logged in | Pretend to pay. Only with `PAYMENT_PROVIDER=simulator` |
| POST | `/admin/products` | Admin | Add a product with no stock |
| PUT | `/admin/products/{id}` | Admin | Change the name and price |
| POST | `/admin/products/{id}/stock` | Admin | Add stock |
| POST | `/admin/orders/{id}/confirm-cash` | Admin | The customer paid cash for a COD order |
| POST | `/admin/orders/{id}/cancel` | Admin | Cancel a COD order and return its stock |

Send the access token in the `Authorization: Bearer <token>` header.
The only admin is created from `ADMIN_EMAIL` and `ADMIN_PASSWORD` when the app starts.

## How placing an order works

`POST /orders` needs a `paymentMethod` (`BANK_TRANSFER` or `COD`) and an `Idempotency-Key` header with a UUID. Sending the same key again returns the same order.

Everything happens in one transaction, so it all succeeds or nothing changes:

1. Lock the user, so two clicks run one after the other.
2. Take the stock with `UPDATE ... SET stock = stock - n WHERE id = ? AND stock >= n`.
   Products are always updated in ascending id order to avoid deadlocks.
3. Save the order as `PENDING` with the current prices. A bank transfer order expires after 15 minutes.
4. Save an `ORDER_CREATED` event in `outbox_events`.

After the commit, the ordered items are removed from the cart. A user can have at most 3 unpaid orders.

## How payment works

An order leaves `PENDING` only once. Every change locks the order first, so when a payment and the
expiry happen at the same moment, only one of them wins.

| Method | `PAID` when | `CANCELLED` when |
|---|---|---|
| `BANK_TRANSFER` | The webhook reports the exact amount | 15 minutes passed, checked every 10 seconds |
| `COD` | An admin confirms the cash | An admin cancels it |

Cancelling an order returns its stock.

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

## Run the tests

Docker must be running. The tests use a temporary database and Redis.

```bash
./mvnw test
```
