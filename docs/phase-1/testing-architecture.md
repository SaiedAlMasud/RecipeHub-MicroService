# RecipeHub — Phase 1: Testing Architecture

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Testing strategy only. No test code, tool installation, or execution occurred in Phase 1.

Related: `microservices-design.md`, `api-contracts.md`, `database-design.md`, `authentication-design.md`, `frontend-architecture.md`.

---

## 1. Testing Principles

- Every implemented feature ships with automated tests; backend validation/authorization is tested at multiple levels.
- Do not claim a test passed without executing it; do not weaken assertions or remove tests to make builds pass.
- Prefer real PostgreSQL behavior (constraints, indexes, triggers, Flyway) over H2; H2 is not approved as a PostgreSQL substitute.
- Tests use synthetic data only; never real credentials or secrets.
- Tests are deterministic, isolated (transaction rollback or clean schemas), and fast enough for routine runs.

---

## 2. Tools

| Layer | Proposed tools (purpose) | Approval status |
|---|---|---|
| Backend unit | JUnit 5, AssertJ, Mockito — pure business logic, mappers, validators, JWT/key utilities | Standard Spring stack |
| Backend web/API | Spring Boot Test, MockMvc, `@WebMvcTest` — controllers, validation, error envelope, status codes | Standard |
| Backend security | spring-security-test (`@WithMockUser`, JWT test helpers) — authN/authZ, ownership, CSRF/headers | Standard Spring Security |
| Backend integration | Spring Boot Test with real PostgreSQL + Flyway | Testcontainers **requires Docker (Phase 8)**; early phases use local PostgreSQL test database |
| Migration tests | Flyway + PostgreSQL — apply all migrations on a clean database and validate schema | Flyway already in stack |
| HTTP client stubs | MockRestServiceServer (Spring Test) or Mockito for internal clients | Standard |
| Cross-service contracts | OpenAPI schema validation + Spring Cloud Contract or Pact consumer-driven contracts | **Requires approval** (additional dependency); OpenAPI validation can start without new deps |
| Frontend component/unit | Vitest, React Testing Library, `@testing-library/jest-dom`, `@testing-library/user-event`, jsdom | Approved stack (Vitest for Vite) |
| Frontend API mocking | MSW (Mock Service Worker) **or** module-level API mocks | MSW requires approval (not in `plan.md`); can start with simple module mocks |
| E2E | Playwright (browser workflows across real frontend + services) | **Requires approval**; introduce when workflows exist |
| Performance (later) | `EXPLAIN ANALYZE`, seed-data query checks | No new tool required |

Version pinning happens in the foundation phase with compatibility verification.

---

## 3. Testing Layers

### 3.1 Unit testing

- Pure domain/service logic with mocked repositories/clients.
- Auth: password policy, token claims/lifetime, refresh rotation/reuse logic, hashing, normalization.
- Recipe: validation, status transitions, scaling calculations, sorting/filter mapping, ownership rules.
- Interaction: idempotent add/remove logic, delta calculation (only on actual insert/delete), status mapping.

### 3.2 Integration testing

- Service + real PostgreSQL (`auth_db`/`recipe_db`/`interaction_db` test instances), Flyway migrations applied.
- Repository tests: JPA mappings, constraints, unique violations, cascade behavior, indexes indirectly via query correctness.
- Transaction boundaries and rollback behavior.
- Internal client integration with stubbed HTTP server or MockRestServiceServer.
- Local PostgreSQL strategy until Docker/Testcontainers is approved (see `technical-decisions.md`).

### 3.3 Repository testing

- Spring Data JPA tests (`@DataJpaTest` with PostgreSQL, not embedded H2).
- Verify:
  - duplicate email rejected,
  - composite favorite PK prevents duplicates,
  - recipe/category FK restrict, ingredient/step cascade on delete,
  - soft-delete filtering queries,
  - search/filter/sort/pagination queries return correct results with seeded data,
  - trigram search behavior and case-insensitivity.

### 3.4 API / controller testing

- Every endpoint in `api-contracts.md` gets tests for:
  - success status/body shape,
  - authentication required (401),
  - role/ownership (403/404) including cross-user IDOR attempts,
  - validation failures (400 with field details),
  - not-found and conflict cases,
  - error envelope format and request ID presence.
- OpenAPI contract assertions where practical (generated spec matches implemented paths/schemas).

### 3.5 Security testing

- Password never returned/logged; BCrypt hash verified.
- JWT: tampered signature, wrong issuer/audience, wrong algorithm (`none`, HS256), expired token, unknown `kid` → rejected.
- Refresh: rotation works; replay of old token revokes family; logout removes session; logout-all revokes all; password change revokes others.
- CSRF: cookie endpoints reject missing `X-CSRF-Header`; CORS disallowed origin blocked at gateway.
- Authorization matrix: guest vs user vs admin placeholder; ownership enforcement on recipes/favorites/profile.
- Gateway: `/internal/**` blocked; forged `X-Internal-Api-Key` stripped; internal endpoints reject missing/wrong key.
- Validation: oversized/blank/invalid input; unknown fields rejected.
- Error leakage: no stack traces/SQL/internal hosts in responses.
- Header checks: `Cache-Control: no-store` on auth responses; security headers.

### 3.6 Database migration testing

- Apply all Flyway migrations to a fresh empty database per service and verify success.
- Verify seed data (categories).
- Verify schema constraints/indexes via behavior tests (e.g. duplicate inserts fail, FK restrict/cascade works).
- Never modify applied migrations; tests run against the same migration files shipped.
- Test upgrade path when a new migration is added.

### 3.7 Cross-service contract testing

- Each service's OpenAPI spec is the contract source; validate implemented controllers against it.
- Consumer-driven contract tests between:
  - recipe-service ↔ auth-service (`/internal/users`),
  - interaction-service ↔ recipe-service (`/internal/recipes/summaries`, `/favorite-count`).
- Proposed tool: Spring Cloud Contract (producer contracts in callee, consumer tests in caller) or Pact; **requires dependency approval**. Until approved, use contract tests that assert request/response JSON fixtures shared from OpenAPI examples.
- Stub downstream calls in service tests with fixed fixtures matching the documented contract.

### 3.8 Frontend component/unit testing

- Vitest + React Testing Library:
  - shared UI components render/interaction/accessibility basics (labels, disabled, keyboard),
  - form validation (Zod/RHF: login, register, recipe form, dynamic ingredient/step rows, server error mapping),
  - API client: attaches Bearer, single-flight refresh + retry once, no refresh loop, error normalization, no token persistence in storage,
  - auth state transitions and route guards (RequireAuth, GuestOnly),
  - pages with mocked API: loading, success, empty, error states; filter query sync; pagination; favorites toggle; serving scaling display,
  - header guest vs authenticated states per design.
- Test design-critical behaviors (tokens, conditional nav, stepper scaling, draft/publish submit values).

### 3.9 End-to-end testing

- Playwright (pending approval) against running frontend + gateway + services + PostgreSQL:
  - register → auto-login → create draft → edit → publish → browse/search/filter → detail → favorite → dashboard/saved → logout.
  - Verify guest restrictions, protected-route redirect, session refresh.
  - Authorization: user A cannot edit/delete user B's recipe.
  - Error paths: invalid login, duplicate email, validation errors, 404 recipe.
- Run in CI at Phase 8 when Docker/CI is approved.
- Manual exploratory + visual comparison against the design reference is also required (desktop/tablet/mobile, keyboard/focus, reduced motion).

---

## 4. Per-Service Test Matrix

### 4.1 auth-service

| Area | Tests |
|---|---|
| Unit | password policy, BCrypt encode/match, email normalization, JWT claims/signing/expiry, refresh hashing/rotation/reuse detection |
| Repository | users unique email, user_roles cascade, refresh_tokens hash unique, family index queries, replaced_by self-FK |
| API | register 201/400/409, login 200/401 generic, refresh 200/401/403, logout 204, logout-all 204, users/me GET/PATCH, password change, JWKS |
| Security | no hash/password/token leaks, token validation failures, CSRF header, enumeration resistance |
| Migration | fresh `auth_db` migrations + constraints |

### 4.2 recipe-service

| Area | Tests |
|---|---|
| Unit | validation, state transitions, ownership checks, scaling calculation, sorting/filter mapping, author fallback |
| Repository | category restrict, ingredient/step cascade, unique positions, soft-delete filtering, trigram search, filters/sorts/pagination |
| API | home, categories, recipes browse/detail/mine/create/update/delete, status and ownership cases, internal summaries/favorite-count |
| Security | owner vs non-owner, draft visibility, internal key, gateway-independent JWT validation |
| Integration | auth client success/failure fallback, cache behavior |
| Migration | fresh `recipe_db` migrations, pg_trgm extension/index, category seed |

### 4.3 interaction-service

| Area | Tests |
|---|---|
| Unit | add/remove idempotency, delta only on actual change, ownership scoping, status batch |
| Repository | composite PK duplicate prevention, list ordering, index-driven queries |
| API | favorites list/add/remove/status, 401/404/503 cases |
| Integration | recipe client validation success/not-found/down, lazy orphan cleanup, delta call best effort |
| Migration | fresh `interaction_db` migration + PK |

### 4.4 nginx-gateway

| Area | Tests |
|---|---|
| Routing | each route prefix forwards to correct service (stub/health upstream or integration) |
| Security | `/internal/**` blocked, internal headers stripped, forwarded headers preserved; edge JWT validation tested only after an approved mechanism is configured |
| CORS | allowed origin preflight success; disallowed origin rejected; credentials header |
| Errors | 404 unknown path, 503 unreachable, 504 timeout, error envelope + request ID |
| Config | route definitions load; no business logic |

### 4.5 frontend

Covered in §3.8; plus build/type-check (`tsc --noEmit`), lint, and production build must pass in CI/foundation phase.

---

## 5. Test Environments and Data

- Local development: locally installed PostgreSQL with separate test databases/schemas per service (never shared with dev data).
- Test data: builders/factories creating synthetic users/recipes; no production-like real credentials.
- Integration tests clean state via transaction rollback or schema recreate + Flyway migrate.
- Docker/Testcontainers and CI execution arrive in Phase 8 (requires approval); until then tests run locally with documented commands.
- No secrets in test fixtures or config; example placeholders only.

---

## 6. Phase Mapping

| Phase (per `plan.md`) | Testing introduced |
|---|---|
| Foundation | Backend context/smoke tests, gateway route/error tests, frontend token/design-shell smoke tests, build/lint |
| Auth & User | Auth unit/repository/API/security/migration tests; frontend auth forms/state/guard tests |
| Core Recipe | Recipe domain/repository/API/ownership/migration tests; recipe form/detail integration tests |
| Discovery & Favorites | Search/filter/sort/pagination query tests; favorites idempotency/cross-service failure tests; frontend browse/favorites tests |
| Future optional features | Only after approval; tests defined with feature |
| Frontend completion | Responsive/accessibility checks, derived-state component tests |
| System testing | Full suites, cross-service integration, E2E workflows (tool approved), security review |
| Docker/CI/CD | Testcontainers, CI pipeline runs all suites, container smoke tests |

---

## 7. Quality Gates (Definition of Done for Tests)

- All unit/integration/API/security/migration tests for the feature pass.
- No critical authorization/validation gaps uncovered.
- Frontend type-check, lint, build, tests pass; component tests cover loading/error/empty states.
- API implementation matches `api-contracts.md` (OpenAPI updated).
- Failing tests are fixed, never deleted/weakened to pass.
