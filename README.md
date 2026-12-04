# Trade Order Management & Portfolio Service

A Spring Boot service for account cash, stock orders, price-time-priority matching,
trade settlement, portfolio holdings, and audit history.

## Architecture

Layered request flow: controller -> service -> repository. DTOs separate the REST
contract from JPA entities. Code is organized by feature (`user`, `account`, `stock`,
`order`, `trade`, `portfolio`, `audit`, and `common`). PostgreSQL is the source of
truth; the matching book is an in-memory index rebuilt from open orders. Order and
settlement operations will be transactional, and every action will be audited.

## Domain design

- A user can own multiple accounts. Cash and holdings belong to an account.
- Open BUY orders reserve cash; open SELL orders reserve shares.
- Orders use LIMIT prices and a mandatory idempotency key.
- Trade prices use the resting order's price. Money and prices use `BigDecimal`;
  share quantities use `long`.
- Authentication is deferred to a later phase.

## Local development

Requirements: Java 17, Maven, and Docker Compose.

```bash
docker compose up -d
mvn spring-boot:run
```

The development profile connects to the PostgreSQL service in `docker-compose.yml`.
Check application health at `http://localhost:8080/actuator/health`.

## API

Base path: `/api/v1`. Swagger UI is available at `http://localhost:8080/swagger-ui.html`; the OpenAPI document is at `/v3/api-docs`.

- `POST /users`, `GET /users/{id}`
- `POST /users/{userId}/accounts`, `GET /users/{userId}/accounts`
- `GET /accounts/{id}`, `POST /accounts/{id}/deposits`
- `GET /stocks`, `GET /stocks/{symbol}`
- `POST /accounts/{id}/orders` (requires `Idempotency-Key`), `GET /accounts/{id}/orders`
- `GET /orders/{orderId}`, `DELETE /orders/{orderId}`
- `GET /accounts/{id}/portfolio`, `GET /accounts/{id}/trades`

Order placement reserves the full limit notional for BUY orders or available shares for SELL orders. Orders remain `NEW` until the matching-engine phase. Repeating an idempotency key within an account returns the original order. Successful user/account/deposit/order state changes and idempotency replays append audit records in the same transaction. Error responses use the common JSON contract and include `X-Correlation-Id`.
