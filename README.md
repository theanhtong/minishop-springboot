# Mini Shop

A small online shop: a REST API built with Java and Spring Boot, and a web app built with React.
I built it to learn how an order works from start to end, without overselling or losing events.

> **Note:** This is a personal learning project, not a real shop.
> Please do not use it with real money or real user data.

## Features

- Customers register, fill a cart, order, and pay by bank transfer (QR code) or cash on delivery
- Admins manage products, stock, orders and deliveries
- Kafka sends the emails and counts the sold products
- Grafana shows how the app is doing

## Tech stack

Java 21, Spring Boot 4, Spring Security, Spring Data JPA, PostgreSQL 17, Redis, Kafka, Flyway, Swagger,
Docker, Mailpit, JUnit, Testcontainers, Prometheus, Grafana, k6

Web app: React, TypeScript, Vite, Tailwind CSS

## Getting started

You need Docker.

1. Copy `.env.example` to `.env`.
2. Set `POSTGRES_PASSWORD`, `ADMIN_PASSWORD`, `JWT_SECRET` and `PAYMENT_WEBHOOK_SECRET`.
   You can create a secret with `openssl rand -base64 32`.
3. Start everything:

   ```bash
   docker compose --profile app up -d --build
   ```

| URL | What it is |
|---|---|
| `http://localhost:3001` | Web app |
| `http://localhost:8082/swagger-ui.html` | API docs |
| `http://localhost:8026` | Emails that the shop sent |

### Development

You also need Java 21 and Node.js. This starts Docker, the API and the web app in one terminal:

```bash
npm install --prefix web
npm run dev:all --prefix web
```

## Demo data

To get some products and users, add `SPRING_PROFILES_ACTIVE=demo` to `.env` before you start the app in Docker.
Without Docker, run `./mvnw spring-boot:run "-Dspring-boot.run.profiles=demo"`.

| Email | Password | Role |
|---|---|---|
| `alice@example.com` | `password123` | Customer |
| `bob@example.com` | `password123` | Customer |
| `manager@example.com` | `password123` | Admin |

Never use this in production, because everyone can read these passwords.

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
| GET | `/cart` | Customer | My cart with the current prices |
| PUT | `/cart/items/{productId}` | Customer | Add an item or change its quantity |
| DELETE | `/cart/items/{productId}` | Customer | Remove an item |
| POST | `/orders` | Customer | Order everything in my cart |
| GET | `/orders?page=0&size=20` | Customer | My orders, newest first |
| GET | `/orders/{id}` | Customer | One of my orders with its items |
| POST | `/orders/{id}/cancel` | Customer | Cancel my order before it is shipped |
| GET | `/orders/{id}/payment` | Customer | How to pay: amount, transfer content and QR code |
| POST | `/payments/webhook` | Signature | The payment gateway reports money here |
| POST | `/simulator/transfers` | Customer | Pretend to pay. Only with `PAYMENT_PROVIDER=simulator` |
| POST | `/admin/products` | Admin | Add a product with no stock |
| PUT | `/admin/products/{id}` | Admin | Change the name and price |
| POST | `/admin/products/{id}/stock` | Admin | Change the stock: `5` adds 5, `-3` removes 3. It cannot go below 0 |
| GET | `/admin/orders?page=0&size=20` | Admin | All orders, newest first |
| POST | `/admin/orders/{id}/cancel` | Admin | Cancel any order before it is shipped |
| POST | `/admin/orders/{id}/ship` | Admin | The goods left the warehouse |
| POST | `/admin/orders/{id}/delivered` | Admin | The customer has the goods. A COD order becomes `PAID` |
| POST | `/admin/orders/{id}/delivery-failed` | Admin | The goods are on the way back |
| POST | `/admin/orders/{id}/returned` | Admin | The goods are back. Say how many can be sold again |
| GET | `/admin/events?page=0&size=20` | Admin | Outbox events: waiting, sent to Kafka, handled by which consumer |

Send the access token in the `Authorization: Bearer <token>` header.
Admins manage the shop and cannot buy, so the cart and order endpoints are for customers only.
The only admin is created from `ADMIN_EMAIL` and `ADMIN_PASSWORD` when the app starts.

## How it works

### Placing an order

When a customer places an order, the app takes the products out of stock, saves the order and saves an event.
All of this is one transaction, so either everything is saved or nothing is.

The stock only goes down if there is enough left, so two customers can never buy the same last item.
Each order request also has an `Idempotency-Key`. If the customer clicks twice, they still get only one order.

A customer can have at most 3 unpaid orders.

### Payment

With a bank transfer, the customer scans a QR code and has 15 minutes to pay. The payment gateway then tells the app
that the money arrived. If nobody pays, the order is cancelled and the products go back in stock.
With cash on delivery, the order is paid when the goods arrive.

If the amount is wrong or the order is already cancelled, the payment is marked `REFUND_REQUIRED`.
Sending the money back is manual.

`PAYMENT_PROVIDER` chooses the gateway: `simulator` uses no real money, and `sepay` uses a real bank account.
SePay is only tested with sample data so far.

### Delivery

```text
PREPARING --> SHIPPING --> DELIVERED
    |             |
    |             +--> RETURNING --> RETURNED
    +--> CANCELLED
```

An order can be cancelled until it is shipped. If a delivery fails, the products go back in stock
only after an admin has checked them.

With `SHIPMENT_SIMULATOR_ENABLED=true`, the app plays the delivery company. Never use it in production.

### Events

An order should still work when Kafka is down. So the app first saves each event in the `outbox_events` table,
together with the order. A job sends the waiting events to Kafka every second:

```text
order + event --> outbox_events --> Kafka --> email
                                         --> sold count
```

If Kafka is down, the events wait in the table and are sent later. An event can arrive twice,
so each consumer remembers which events it already handled.

## Load tests

Measured with k6 on my laptop (Intel i5-11400H), with 300,000 old orders in the database
and 2 CPUs and 1 GB of memory for the API:

| Test | Result |
|---|---|
| 200 customers want the last 50 products at the same moment | Exactly 50 orders, never oversold |
| 50 customers order without a break | 105 orders per second, 95% under 180 ms |
| 100 visitors look at products | 2,585 requests per second, 95% under 135 ms |
| Kafka is down for 25 seconds | All 7,665 orders worked, all events were sent later |

To run them yourself, start a separate shop with its own database, fill it, and run a test:

```bash
docker compose -f compose.yaml -f load-test/compose.yaml up -d --build app
docker compose -f compose.yaml -f load-test/compose.yaml exec postgres sh -c 'psql -v ON_ERROR_STOP=1 -U $POSTGRES_USER -d $POSTGRES_DB -f /seed.sql'
docker compose -f compose.yaml -f load-test/compose.yaml run --rm k6 run flash-sale.js
```

If the second command says that a table does not exist, wait a few seconds and try again.
The other tests are `checkout.js` and `browse.js`. Delete everything with:

```bash
docker compose -f compose.yaml -f load-test/compose.yaml --profile "*" down -v
```

## Monitoring

```bash
docker compose --profile monitoring up -d
```

## Run the tests

Docker must be running for the API tests.

```bash
./mvnw test
npm test --prefix web
```