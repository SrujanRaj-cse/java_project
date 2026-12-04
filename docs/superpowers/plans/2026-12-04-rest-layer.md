# REST Layer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement the Phase 2 `/api/v1` REST surface with validation, reservations, idempotent order placement, cancellation, consistent errors, and OpenAPI.

**Architecture:** Controllers bind and validate request DTOs; services own transactions and business rules; repositories persist entities; mappers create response DTOs. Matching is explicitly excluded, so accepted orders remain `NEW`.

**Tech Stack:** Java 17, Spring Boot 3.5, Spring MVC, Bean Validation, Spring Data JPA, PostgreSQL, MockMvc, JUnit 5, Mockito, springdoc OpenAPI.

**Spec:** User's Phase 2 request in this conversation.

## Global Constraints

- Base path is `/api/v1`; authentication is not included.
- Keep DTOs separate from JPA entities and place code by feature.
- The `Idempotency-Key` header is mandatory; same account/key replays return HTTP 200 and new orders return HTTP 201.
- Orders do not match in Phase 2 and are persisted as `NEW`.
- Money/prices use `BigDecimal`; reject scale greater than four, non-positive amounts/prices, and non-positive/non-integral quantities.
- BUY orders reserve limit-price times quantity; SELL orders reserve shares; cancellation releases only the unfilled remainder.
- Map validation to 400, missing resources to 404, business conflicts and optimistic locking to 409.

## Review Focus

- Decimal price scale beyond four: request returns 400 before PostgreSQL can round it.
- Fractional, zero, or negative quantities: request returns 400.
- Replayed account-scoped key: original order is returned without a second reservation.
- Insufficient BUY funds or SELL shares: 409 with no partial persistence.
- Cancelling a partially filled order: only the unfilled reservation is released.

---

### Task 1: Complete Phase 1 constraint tests

**Files:** Modify `src/test/java/com/example/tradeorder/persistence/PersistenceRepositoryTest.java`.

- [ ] Test negative and over-reserved holdings.
- [ ] Test non-positive order price/quantity, overfilled order, and null idempotency key against PostgreSQL.
- [ ] Run the targeted Testcontainers test class.

### Task 2: Implement API contracts and validation

**Files:** Create request/response records and mappers in `user`, `account`, `stock`, `order`, `portfolio`, and `trade`; modify `pom.xml` for springdoc.

- [ ] Define validation tests for user, deposit, order precision, and integral quantity input.
- [ ] Add DTOs and mapping code with exact field names and bounds.
- [ ] Add OpenAPI dependency and API metadata.

### Task 3: Implement transactional services and domain operations

**Files:** Create feature services and common exceptions; modify `Account`, `Holding`, `Order` with reservation/deposit/cancel operations.

- [ ] Test BUY reservation, insufficient funds, SELL reservation, insufficient shares, idempotent replay, and unfilled-remainder cancellation.
- [ ] Implement repository-backed `@Transactional` service operations.
- [ ] Run service unit tests.

### Task 4: Implement controllers and error contract

**Files:** Create feature controllers, `common/ErrorResponse`, `GlobalExceptionHandler`, and correlation ID filter.

- [ ] Add MockMvc tests for each endpoint's happy path, required header/body validation, 404/409 errors, and 200/201 replay behavior.
- [ ] Implement endpoint mappings under `/api/v1` and consistent exception-to-status mapping.
- [ ] Run MockMvc tests.

### Task 5: Full verification

- [ ] Run `mvn clean verify` with Testcontainers PostgreSQL available.
- [ ] Confirm migrations and Hibernate validation still pass and all tests are green.
