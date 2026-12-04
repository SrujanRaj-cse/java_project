# Remaining Phases Implementation Plan

**Goal:** Complete Phases 4–8 for the trade service with atomic settlement, serialized matching, JWT ownership security, packaging, and an interview kit.

**Architecture:** Use PostgreSQL READ COMMITTED transactions, pessimistic account-row locks acquired in ascending account ID order, and optimistic retries at a non-transactional per-stock coordinator. The coordinator holds the stock lock while a separate transactional worker persists and commits; the worker rebuilds the book after commit, and only then returns so the coordinator releases the lock. Add JWT authentication at the HTTP boundary and enforce ownership in services.

**Tech Stack:** Java 17, Spring Boot 3, Spring Data JPA, PostgreSQL, Flyway, Spring Security Resource Server, Nimbus JOSE, BCrypt, Testcontainers, Docker Compose, GitHub Actions.

**Spec:** `/home/srujan-raj/.codex/attachments/83eac8e2-2917-4722-a9c5-f45ddceba45b/Pasted text.txt`

## Global Constraints

- Complete Phases 4, 5, 6, 7, then 8; commit each phase separately.
- Run `mvn clean verify` after each phase and repair failures before continuing.
- Add exactly two test methods: settlement rollback leaves cash/holdings unchanged, and 50 parallel orders preserve invariants.
- Preserve existing tests; update them where the security boundary or transaction structure requires it.
- Acquire the stock lock before a DB transaction and release it after the after-commit book rebuild finishes.
- Add the requested book rebuild limitation verbatim to `INTERVIEW_PREP.md`.

## Review Focus

- Price improvement releases excess reserved BUY cash; partial fills retain only the unfilled reservation.
- Multi-account settlement acquires account locks globally in ascending ID order to avoid cross-trade lock inversion.
- Each optimistic retry runs in a fresh transaction while stock serialization remains active.
- Security ownership checks use authenticated user IDs for accounts, orders, portfolios, and trades; audit reads require ADMIN.
- Docker defaults must work from a clean checkout without a committed secret.

## Tasks

### Phase 4 — Atomic settlement

Replace `NoopSettlementService` with a transaction-aware settlement service, add deterministic pessimistic account/holding repository locks, account and holding settlement methods, and explicit READ COMMITTED isolation. Add the first required integration test for rollback atomicity. Commit `feat: settle trades atomically`.

### Phase 5 — Concurrency and idempotency

Split `OrderService` into a non-transactional lock/retry coordinator and a transactional worker. Preserve lock ownership across commit callbacks, retry optimistic lock failures at most three times with bounded backoff, and add the required 50-order integration test. Commit `feat: serialize matching and retry optimistic conflicts`.

### Phase 6 — Audit, security, observability

Add V3 user auth columns; BCrypt registration/login and signed JWT support; protect endpoints and enforce ownership; make audit reads ADMIN-only and audit persistence append-only; record user and correlation IDs. Update MockMvc tests to authenticate. Commit `feat: add jwt security and audit controls`.

### Phase 7 — Packaging and docs

Add multi-stage non-root Dockerfile, app/Postgres Compose healthchecks and dependency, GitHub Actions verification, secret-safe ignore rules, and complete README. Commit `build: package service with compose and CI`.

### Phase 8 — Interview kit

Write `INTERVIEW_PREP.md` with summaries, walkthrough, 25 Q&A pairs, break-it answers, Java fundamentals, accurate resume bullets, and limitations including full post-commit DB rebuild. Commit `docs: add interview preparation guide`.

