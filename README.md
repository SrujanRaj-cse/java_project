# Trade Order Management & Portfolio Service

A Java 17 / Spring Boot service for account cash, limit orders, price-time matching, atomic settlement, portfolio holdings, and audit history.

## Architecture

```text
REST controllers -> feature services -> Spring Data repositories -> PostgreSQL
                         |                       |
                         +--> matching engine <--+ (recovery input)
                              in-memory index
```

Controllers validate DTOs and apply ownership rules. Services coordinate transactions. PostgreSQL is the source of truth; the plain Java matching engine is a per-stock in-memory index rebuilt from open DB orders after every commit. Matching, trades, order changes, cash, holdings, last-traded price, and audit rows commit atomically. A per-stock `ReentrantLock` is acquired before the transaction and held through the after-commit rebuild. Account locks are acquired in ascending ID order. The transaction uses PostgreSQL `READ_COMMITTED` plus optimistic versions and pessimistic row locks for settlement.

## Run locally

Requirements: Docker Compose and (for local Maven runs) Java 17 + Maven.

```bash
docker compose up --build
```

Compose waits for PostgreSQL's healthy check before starting the app. App health is `http://localhost:8080/actuator/health`; Swagger UI is `http://localhost:8080/swagger-ui.html` and OpenAPI JSON is `/v3/api-docs`. The default credentials/secrets are for local development only. Set `DB_PASSWORD` and a strong `JWT_SECRET` (at least 32 bytes) in the environment for any shared deployment. `JWT_EXPIRY_SECONDS` defaults to 3600.

If host port 5432 is already used, start with `POSTGRES_PORT=55432 docker compose up --build`; the application connects to PostgreSQL over the Compose network either way.

## Frontend

The React + Vite trading desk is a separate app. Start the backend first, then run:

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` requests to `http://localhost:8080`, so keep the Spring API running. Register or sign in, create a USD account if needed, then deposit cash. The Portfolio panel has a development-only **Seed demo shares** action for trying SELL orders. It is available only with Spring's `dev` profile (the local default).

Validate the frontend bundle with `npm run build` from `frontend/`.

Figma dashboard: [Trade Desk Dashboard](https://www.figma.com/design/sxpbPxJVsxAlIL8qjiLQGP).

Run all unit and PostgreSQL Testcontainers checks with `mvn clean verify` (Docker must be available). To run just the app outside Compose, first start the `postgres` service, then run `mvn spring-boot:run`.

## Sample API flow

Register and retain the returned access token:

```bash
curl -X POST http://localhost:8080/api/v1/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"dev@example.com","fullName":"Dev User","password":"a-long-local-password-123"}'
```

Login if the user already exists:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"dev@example.com","password":"a-long-local-password-123"}' | jq -r .accessToken)
```

Then use that Bearer token:

```bash
curl -X POST http://localhost:8080/api/v1/users/1/accounts -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"currency":"USD"}'
curl -X POST http://localhost:8080/api/v1/accounts/1/deposits -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"amount":"10000.0000"}'
curl -X POST http://localhost:8080/api/v1/accounts/1/orders -H "Authorization: Bearer $TOKEN" \
  -H 'Idempotency-Key: order-001' -H 'Content-Type: application/json' \
  -d '{"symbol":"AAPL","side":"BUY","price":"190.0000","quantity":"2"}'
curl -X POST http://localhost:8080/api/v1/accounts/1/holdings/seed -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"symbol":"AAPL","quantity":"25","averageCost":"180.0000"}'
curl http://localhost:8080/api/v1/stocks/AAPL/orderbook -H "Authorization: Bearer $TOKEN"
curl http://localhost:8080/api/v1/accounts/1/portfolio -H "Authorization: Bearer $TOKEN"
```

The first registered user gets `USER`; `POST /api/v1/users` is restricted to admins. Promote an account through a controlled operator/database process by setting `users.role='ADMIN'`; do not expose role selection during public registration. Stock fixtures are seeded by Flyway.

## Design choices and tradeoffs

- `BigDecimal` with `NUMERIC(19,4)` protects monetary arithmetic; input with more than four decimal places is rejected.
- Full limit notional is reserved for BUY and shares are reserved for SELL; partial fills consume the executed reserve and release price improvement.
- `TreeMap` orders prices and FIFO queues order equal-price entries; the resting order sets execution price. Self-trades are skipped while the resting order remains.
- JWT is stateless and signed with HS256. BCrypt stores password hashes. Ownership is checked against account ownership; audit reads require ADMIN.
- Flyway owns schema evolution; Hibernate validates the mapped schema instead of generating it.
- The order book is rebuilt from the DB after every commit: simple and safe, at the cost of one extra query per order. A production system could apply incremental book updates.

## Future improvements

Kafka trade events via an outbox, market orders, a real market data feed, sharding order books across workers, and a stronger distributed idempotency store are natural next steps. Other production work includes account recovery/admin bootstrap flows, key rotation, rate limiting, richer monitoring, and incremental order-book application.
