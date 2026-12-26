# Mini Shop

A small online shop API built with Java and Spring Boot.
The goal is to learn how an order works from start to end: reserve stock, pay, and send events
without overselling or losing anything.

> **Note:** This is a personal learning project, not a real shop.
> Please do not use it with real money or real user data.

## Status

Work in progress. The project setup and the database schema are ready. There are no shop features yet.

## Tech stack

Java 21, Spring Boot 4, Spring Data JPA, PostgreSQL 17, Redis, Flyway, Swagger,
Docker, JUnit, Testcontainers

## Database

| Table | What it stores |
|---|---|
| `users` | Customers and admins |
| `products` | Name, price, stock and sold count |
| `orders` | Status, total, expiry time and idempotency key |
| `order_items` | Quantity and the price at the time of the order |
| `payments` | Money that arrived, including money that needs a refund |
| `outbox_events` | Events that wait to be sent |
| `processed_events` | Events that were already handled |

Money is stored as whole numbers of VND.

## Getting started

You need Docker. Java 21 is only needed for development.

1. Copy `.env.example` to `.env` and set `POSTGRES_PASSWORD`.
2. Start everything:

   ```bash
   docker compose --profile app up -d --build
   ```

3. Open Swagger at `http://localhost:8082/swagger-ui.html`.

### Development

Run only PostgreSQL and Redis in Docker, and the app on your machine:

```bash
docker compose up -d
./mvnw spring-boot:run
```

## Run the tests

Docker must be running. The tests use a temporary database and Redis.

```bash
./mvnw test
```
