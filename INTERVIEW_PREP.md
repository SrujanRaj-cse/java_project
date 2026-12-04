# Interview prep: Trade Order Management & Portfolio Service

## 60-second summary

I built a Java 17 and Spring Boot service for stock limit orders and account portfolios. Users own accounts with cash and holdings. The REST layer validates requests, authenticates users with stateless JWT, enforces account ownership, and records audit entries. A plain Java matching engine maintains a price-time-priority book per stock using a `TreeMap` of prices and FIFO queues at each level. PostgreSQL is the source of truth: orders, trades, cash, holdings, last price, and audit events update in one transaction. BUY cash and SELL shares are reserved at order placement. A per-stock lock serializes matching, while JPA versions and row locks protect persisted balances. Flyway manages the schema, Testcontainers runs the PostgreSQL tests, and Docker Compose starts the service and database.

## 2-minute summary

The project models users, accounts, stocks, orders, trades, holdings, and append-only audit logs. A user may have multiple accounts; all money and securities are accounted for at the account level. Orders are LIMIT-only and require an idempotency key. A BUY reserves its full limit notional, and a SELL reserves shares, so concurrent orders cannot spend or sell the same available amount twice.

When an order arrives, validation and ownership checks run before the order transaction. An external per-stock `ReentrantLock` is taken before entering the transactional service. The service locks relevant accounts in ascending ID order, persists the incoming order, matches against best opposing prices, and records all fills. A trade executes at the resting order's price. Settlement changes buyer/seller cash and holdings, releases the correct reserve, calculates weighted-average cost, updates order states and last traded price, and writes audits in the same PostgreSQL transaction. The book is rebuilt from committed open orders in an `afterCommit` callback; the outer coordinator releases the stock lock only after that proxied call returns, so another request for that stock cannot enter between commit and rebuild.

The engine itself has no Spring or database dependency. PostgreSQL plus Flyway remain authoritative, and startup recovery rebuilds the in-memory index. Spring Security validates HS256 JWTs, BCrypt stores password hashes, and account ownership is checked before a user reads or changes account resources. The service uses Bean Validation, DTOs, a global error contract, correlation IDs in logs and audit rows, and an admin-only audit endpoint. Tests include 18 engine unit tests, Testcontainers repository/integration coverage, and the two explicit additional integration checks for settlement rollback and fifty concurrent orders.

## Placing an order that matches and settles

1. `CorrelationIdFilter` accepts or creates a request correlation ID, places it in MDC, and returns it in `X-Correlation-Id`.
2. Spring Security validates the bearer JWT and sets the authenticated user identity and role.
3. `OrderController` checks the account's owner through `OwnershipGuard`, validates the required `Idempotency-Key`, and binds the request DTO.
4. `OrderService` looks up the stock and takes that stock's `ReentrantLock` before opening a transaction.
5. The transactional proxy invokes `OrderTransactionService.placeOrder` at `READ_COMMITTED`.
6. The service checks the idempotency replay and verifies the request body matches the original request.
7. It loads the active stock and account, registers an after-commit rebuild callback, and ensures the current book is loaded.
8. `AtomicSettlementService` locks impacted accounts in ascending ID order; the worker reserves BUY cash or SELL shares.
9. `OrderRepository` saves the new order, and `MatchingEngine` compares incoming quantity against best opposing prices and FIFO resting orders.
10. A resting order determines each fill price; partial fills update filled quantity and status.
11. `TradeRepository` saves trades; settlement transfers cash, releases reservation amounts, and changes holdings/average cost.
12. The worker updates stock last-traded price and records order/trade audit rows in the same database transaction.
13. On failure, the database transaction rolls back and no in-memory match mutation has been committed.
14. On success, `OrderBookRecovery` reloads open orders in `afterCommit` while `OrderService` still holds the stock lock.
15. The transactional call returns, the coordinator unlocks, and the controller returns 201 (or 200 for a matching idempotent replay).

## 25 interview questions and model answers

1. **How does the matching engine choose an order?** It chooses the best price on the opposite side first, then the oldest order at that price (created time, then ID). It continues until quantity is filled or no compatible price remains.
2. **What are add, cancel, and match complexities?** With `TreeMap` price levels, adding is `O(log P)` plus FIFO insertion; cancel is `O(log P + Q)` in this implementation because it searches the level queues; matching is proportional to consumed resting orders, with price-level transitions costing `O(log P)` each. `P` is price levels and `Q` is queue length searched for cancellation.
3. **Why `TreeMap` instead of `PriorityQueue`?** `TreeMap` exposes the best level and supports ordered depth snapshots and arbitrary price-level removal. A heap is efficient for the top but does not naturally provide ordered aggregated depth or convenient removal of arbitrary canceled entries.
4. **How is FIFO preserved at one price?** Each price level stores a queue sorted by `createdAt` and then order ID, so ties are deterministic and earlier resting orders fill first.
5. **What happens on a self-trade?** The engine skips a resting order belonging to the incoming account and leaves it resting. This documented prevention policy avoids a buyer and seller being the same beneficial account; other exchanges may cancel one side instead.
6. **What does ACID mean here?** Atomicity keeps all fill, trade, cash, holding, stock-price, and audit writes together. Consistency relies on domain checks and database constraints. Isolation uses PostgreSQL `READ_COMMITTED` plus row locks/versions. Durability comes from the committed database.
7. **Why can `@Transactional` fail when called from the same class?** Spring commonly applies transactions through a proxy. A self-invocation bypasses that proxy, so the annotation may not create a transaction. Here the non-transactional coordinator calls a separate transactional Spring bean.
8. **What rolls a transaction back by default?** Unchecked exceptions and errors do. Checked exceptions generally do not unless `rollbackFor` is specified. The matching and settlement failures used here are unchecked.
9. **Why `READ_COMMITTED`?** Each statement sees committed data, and the service additionally serializes a stock and locks account/holding rows. This is adequate for these transactions without the contention and retry complexity of serializable isolation; database-specific behavior still needs production load testing.
10. **What race does the stock lock prevent?** Two requests for one stock cannot independently read the same book state and both match against the same resting quantity. It is acquired before transaction start and released after commit/rebuild.
11. **Optimistic versus pessimistic locking?** Optimistic locking checks a version at write time and suits occasional conflicts; pessimistic locking blocks competing writers and suits short critical balance updates. Account/Order/Holding versions catch stale writes; settlement also takes row locks around sensitive rows.
12. **How can lock ordering prevent deadlocks?** If two transactions need the same account rows, both request the lower ID first, then the higher. This removes the circular-wait pattern caused by opposite ordering.
13. **How does idempotency work?** `(account_id, idempotency_key)` is unique. A retry returns the original order when symbol, side, price, and quantity match; reusing the key for a different request conflicts. Database uniqueness also closes the concurrent duplicate race.
14. **How does the database and in-memory book stay consistent?** PostgreSQL is authoritative. Book updates are rebuilt from committed open orders in an after-commit synchronization; a rollback never publishes an uncommitted order. Startup recovery uses the same open-order query.
15. **Why `BigDecimal`, and why scale 4?** Binary floating point cannot represent many decimal fractions exactly. `BigDecimal` represents decimal money exactly, while `NUMERIC(19,4)` sets a storage precision/scale; API validation rejects excess fractional digits instead of silently rounding.
16. **Why reserve cash and shares?** Reservation makes available cash `balance - reservedCash` and available shares `quantity - reservedQuantity`. It prevents multiple open orders from consuming the same funds or securities.
17. **What is LAZY loading and how do you avoid N+1?** LAZY defers relationship reads. Iterating orders and then reading each account can issue one query per order; fetch joins or `@EntityGraph` load needed relationships in a bounded query count.
18. **What does `@Version` do?** Hibernate includes the observed version in an update predicate and increments it. If another writer changed the row, zero rows match and Spring translates the stale update to an optimistic-locking failure; the service retries a bounded number of times then returns conflict.
19. **How are JWT and BCrypt used?** Login/register hashes raw passwords with BCrypt. Successful authentication issues a short-lived HS256 token with subject and roles; Spring Resource Server verifies the signature and expiry on protected requests. Production must supply and rotate a high-entropy secret.
20. **Why Flyway?** Versioned migrations make schema changes ordered, repeatable across environments, and reviewable. Hibernate runs `validate`, so application startup catches entity/schema drift without silently creating production schema.
21. **What does Docker Compose provide?** It starts PostgreSQL and the app with a persistent DB volume; the app waits for the database health check. The multi-stage image builds with Maven/JDK but runs with a JRE as a non-root user.
22. **How is cancellation safe?** The service serializes on the stock lock, then in a transaction marks the open order canceled and releases only the unfilled cash/share remainder. It rejects already filled or canceled orders.
23. **How are partial fills accounted for?** The filled quantity increments per execution. Buyer reserve reduction uses the BUY order's limit notional for the filled amount, while cash transfer uses execution price; any price improvement becomes available cash.
24. **What does the audit trail capture?** It appends actor, entity type/ID, action, before/after JSON, correlation ID, and timestamp. Repository API omits update/delete and the entity is marked immutable. Admin role is required to query it.
25. **Why keep matching engine plain Java?** It isolates deterministic market rules from Spring and persistence, making it easier to reason about and unit test without a database. The service layer handles transaction boundaries and integration.

## Break-it scenarios

- **Two orders arrive at once:** Requests for the same stock wait on its lock; after the first transaction commits and rebuilds the book, the next sees the new resting state. Different stocks can proceed independently. Account-level writes are additionally protected by row locks and versions.
- **The database fails during settlement:** The transaction rolls back every persisted change. The book remains at its prior committed state because the after-commit callback is not invoked. After recovery, retry from the client with the same idempotency key.
- **The app restarts with open orders:** `OrderBookRecovery` loads NEW/PARTIALLY_FILLED orders by created time and rebuilds the in-memory index from PostgreSQL.
- **How would you scale to 1,000 stocks?** Keep books partitioned by stock ID across workers; use a durable partition assignment/lease so one active matcher owns each stock; persist state and recover from orders. This in-process lock/map alone is single-instance and not distributed coordination.
- **How would you add Kafka?** Write an outbox event in the same transaction as the trade, then asynchronously publish it with an idempotent consumer. Avoid publishing directly before commit, which could announce a rolled-back fill.

## Java fundamentals in this code

- **HashMap:** Uses a hash to choose a bucket and equality to find a key. Collisions are handled within the bucket; keys should be immutable and implement consistent `equals`/`hashCode`. The matching engine uses maps keyed by stock/price or order ID; `BigDecimal` key scale needs normalization if numerical equality is intended.
- **Entity equality:** Generated database IDs are unavailable before persistence and mutable entity fields change. Avoid broad Lombok-generated equality over relationships; use stable identity carefully or object identity in persistence contexts. Current matching uses explicit primitive IDs for orders and accounts.
- **Streams:** Mapping an order list to account IDs (`stream().map(...).toList()`) expresses a read-only transformation. Avoid hiding transaction-sensitive side effects inside stream operations.
- **Exceptions:** Domain conflicts such as insufficient funds are explicit unchecked exceptions mapped centrally to 409; malformed inputs map to 400 and missing records to 404. Preserve causes in logs while keeping error messages safe for API clients.
- **Garbage collection:** The JVM reclaims unreachable objects. The in-memory order book and lock registry hold reachable state; a production lock registry may need safe cleanup for inactive stocks to avoid unbounded growth.
- **Spring bean lifecycle and DI:** Spring creates singleton services, injects repository/proxy dependencies, applies lifecycle callbacks, and closes them with the context. Constructor injection makes required dependencies explicit; the transaction proxy around `OrderTransactionService` is essential to the commit callback behavior.

## Resume bullets

- Built a Spring Boot order and portfolio API with price-time matching, partial fills, idempotent order placement, JWT authentication, and account ownership checks.
- Implemented transactional trade settlement for cash, reserved balances, holdings, audit records, and order status with PostgreSQL, Flyway, optimistic versions, and ordered row locks.
- Added a pure Java `TreeMap`/FIFO matching engine with recovery from PostgreSQL, Docker Compose packaging, and Testcontainers verification including rollback and 50-request concurrency invariants.

## Known limitations

- book is rebuilt from the DB after every commit (simple and safe, one extra query per order; production would apply incremental updates)
- The in-memory book and stock locks coordinate only within one application instance; multi-instance deployment needs distributed ownership/partitioning.
- Only LIMIT orders exist; there is no external market data feed, exchange connectivity, or asynchronous Kafka/outbox event pipeline.
- Local Compose defaults are development credentials; production secret management, key rotation, admin provisioning, rate limiting, and operational monitoring need deployment-specific work.
- The verification suite tests the specified flows but is not a full exchange certification or a production performance/load benchmark.
