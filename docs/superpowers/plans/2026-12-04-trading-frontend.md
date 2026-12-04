# Trade Desk Frontend Implementation Plan

> **For agentic workers:** Use `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Add a responsive React + Vite trading dashboard that uses the Trade Order Management & Portfolio Service API and follows the approved Figma brief, with a development-only holding seed operation for SELL-order demos.

**Architecture:** Keep the frontend under `frontend/`, separate from the Spring Boot application. A focused API client will call `/api/v1` through the Vite proxy; page components will manage authentication, account selection, order entry, book depth, portfolio and trade/order activity. A Spring `dev`-profile-only endpoint will seed holdings for demos.

**Tech Stack:** React, TypeScript, Vite, CSS, existing Spring Boot REST API.

**Spec:** User-approved Trade desk dashboard brief in the current conversation.

## Global Constraints

- Use the professional trading-desk visual direction approved by the user.
- Keep the Spring backend as the source of business behavior; do not reimplement matching or settlement in the browser.
- Use existing auth and trading endpoints; do not invent endpoints silently.
- Represent money/prices as strings end to end, validate at most four decimal places, and never use `parseFloat` for money.
- Keep JWT in memory and `sessionStorage`, send it as a Bearer token, and clear it plus redirect on HTTP 401.
- Poll book, open orders and portfolio every four seconds and refresh after order submission.
- Generate a UUID `Idempotency-Key` for each order submission.
- Use the Vite proxy to `http://localhost:8080`; no frontend test suite, but the production build must pass.

## Review Focus

- Backend/API route drift: verify endpoint paths and request/response contracts from controllers/DTOs before wiring calls.
- Authentication persistence and 401 recovery: avoid exposing/storing credentials beyond the chosen backend contract.
- Missing account or empty data: provide clear empty/loading/error states.
- Order input precision and positive quantity: validate user input before submission and surface server validation errors.
- Small-screen layout: order entry, book and account summary remain usable when stacked.

---

### Task 1: Add demo holdings seed operation and verify API contracts/Figma

**Files:**
- Create a development-only controller and service for seeding holdings.
- Add service tests for creating a holding and rejecting duplicate seed attempts.
- Read existing Spring controllers, DTOs, security configuration and CORS configuration.
- Create Figma Design file and session; build the approved dashboard design and capture its screen context.

- [x] Add `POST /api/v1/accounts/{accountId}/holdings/seed`, accepting `{ "symbol": string, "quantity": positive integer, "averageCost": decimal string }`; require ownership, create only when no holding exists, and return 409 for duplicates.
- [x] Record exact auth, account, stock, order, portfolio, and trade request/response contracts.
- [x] Create Figma design artifact and verify the dashboard design context before implementation.

### Task 2: Bootstrap frontend

**Files:**
- Create `frontend/package.json`, `frontend/tsconfig.json`, `frontend/vite.config.ts`, and `frontend/index.html`.
- Create `frontend/src/main.tsx`, `frontend/src/App.tsx`, `frontend/src/api/client.ts`, and app-level styles.

- [x] Add a Vite dev proxy to `http://localhost:8080`.
- [x] Run the frontend production build and verify the app shell responds at the local Vite URL.

### Task 3: Implement auth and dashboard workflows

**Files:**
- Create focused auth, dashboard, order ticket, order-book, account, holdings, and activity components under `frontend/src/`.
- Add request/response types and API functions under `frontend/src/api/`.

- [x] Implement login/register using verified backend contracts.
- [x] Implement account selection, deposit, order placement (UUID idempotency key), book depth, portfolio, open orders, recent trades, and demo holding seeding.
- [x] Poll book, open orders, and portfolio every four seconds and refresh them immediately after each order.
- [x] Keep prices and money as strings throughout input, API payloads, and display formatting; reject more than four decimal places and do not use `parseFloat`.
- [x] Keep JWT in memory and `sessionStorage`, send Bearer authorization, and clear/redirect on 401.
- [x] Add loading, empty, validation, API error, and session-expiry states.

### Task 4: Match Figma and verify

**Files:**
- Modify frontend component styles and README frontend instructions.

- [x] Compare implementation against Figma screen context and adjust layout, typography, color, and responsive behavior.
- [x] Run frontend production build; document exact startup steps and backend requirements. Do not add a frontend test suite.

**Verification:** `mvn clean verify` passed (65 tests); `cd frontend && npm run build` passed. Docker Compose API health returned `UP`; Vite returned HTTP 200 at `http://localhost:5174` in this workspace.
