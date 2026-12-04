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

Base path: `/api/v1`. Endpoint details will be added as the API phase is implemented.
