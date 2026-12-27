# RecipeHub — Phase 1: System Architecture Design

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Technical design only. No application code, schemas, migrations, Docker, or CI/CD were created.

Related documents: `microservices-design.md`, `authentication-design.md`, `database-design.md`, `api-contracts.md`, `frontend-architecture.md`, `service-communication.md`, `testing-architecture.md`, `project-structure.md`, `technical-decisions.md`, and `docs/phase-1-review.md`.

---

## 1. Purpose

This document defines the implementation-ready logical architecture for RecipeHub, based on:

- The confirmed decisions in the Phase 1 brief.
- `plan.md` and `AGENTS.md`.
- `docs/phase-0-review.md` (requirements, risks, and recommendations).
- The visual design in `design/RecipeHub redesign.html`.

Where this document proposes something that is not yet an explicitly confirmed requirement or does not appear in the approved stack, it is marked **Proposed — approval required** and tracked in `technical-decisions.md`.

---

## 2. Confirmed Architectural Decisions

| Area | Confirmed decision |
|---|---|
| Frontend | React + TypeScript + Vite; follows `design/RecipeHub redesign.html` |
| Backend | Java + Spring Boot, microservices |
| Authentication | Spring Security; email + password only; no Google login; no external auth provider for MVP |
| Database | PostgreSQL; one separate database per service; initially one local PostgreSQL server instance; no shared application database; no direct cross-service DB access; no cross-service foreign keys |
| Databases | `auth_db`, `recipe_db`, `interaction_db` |
| Infrastructure | Docker, CI/CD, and deployment are later phases and are **not** part of this design implementation |

---

## 3. System Context

```text
                         ┌──────────────────────────────┐
                         │        React SPA             │
                         │  TypeScript + Vite (browser) │
                         └──────────────┬───────────────┘
                                        │ HTTPS, JSON, REST
                                        │ /api/v1/**
                                        │ credentials: refresh cookie only
                                        ▼
                         ┌──────────────────────────────┐
                         │        API Gateway           │
                         │           (Nginx)            │
                         │  routing · CORS · request ID │
                         │  edge JWT TBD · no business  │
                         └───┬───────────┬───────────┬──┘
                             │           │           │
             /api/v1/auth/** │           │           │ /api/v1/favorites/**
             /api/v1/users/**│           │           │
             /.well-known/   │           │           │
                             ▼           ▼           ▼
                 ┌───────────────┐ ┌───────────────┐ ┌───────────────────┐
                 │ Auth & User   │ │ Recipe        │ │ Interaction       │
                 │ Service       │ │ Service       │ │ Service           │
                 │ auth-service  │ │ recipe-service│ │ interaction-service│
                 └──────┬────────┘ └──────┬────────┘ └─────────┬─────────┘
                        │                 │   internal REST     │
                        │                 │◄────────────────────┤
                        │◄────────────────┘                     │
                        ▼                 ▼                       ▼
                 ┌────────────┐    ┌────────────┐        ┌─────────────────┐
                 │  auth_db   │    │ recipe_db  │        │ interaction_db  │
                 │ owned by   │    │ owned by   │        │ owned by        │
                 │ auth-svc   │    │ recipe-svc │        │ interaction-svc │
                 └────────────┘    └────────────┘        └─────────────────┘
                    (one local PostgreSQL server instance; separate databases, roles and Flyway histories)
```

An `internal REST` arrow means a synchronous service-to-service HTTP call to an `/internal/**` endpoint. It never means direct database access.

---

## 4. Component Responsibilities

| Component | Owns | Does not own |
|---|---|---|
| React SPA | Presentation, client-side routing, forms, client validation, UI state, access token in memory | Authorization decisions, business rules, persistent state |
| API Gateway | Single external entry point, path routing, CORS, edge JWT validation, request correlation ID, blocking `/internal/**`, uniform edge error responses | Business logic, data storage, user/recipe domain decisions |
| Auth & User Service | Credentials, password hashing, token issuance/refresh/revocation, user profiles, roles, JWKS | Recipes, favorites, interaction data |
| Recipe Service | Recipes, drafts/publish lifecycle, categories, ingredients, steps, discovery/search/filter/sort/pagination, home lists, ownership of recipe data | User credentials/profiles, favorites/interactions |
| Interaction Service | User-scoped favorites (MVP), and later approved interactions | Recipe content, user credentials/profiles |
| PostgreSQL | Durable storage, constraints, indexes, per-service Flyway schema history | Cross-service integration logic |

### 4.1 Evaluation of the proposed three-service architecture

The Phase 0 plan listed up to seven proposed backend components. The recommendation to start with **three business services plus one gateway** is accepted and validated here:

| Proposed component | Phase 1 verdict | Business and technical justification |
|---|---|---|
| API Gateway | **Keep** | Provides one stable public contract for the SPA, centralizes CORS and edge token checks, hides internal topology, and lets services remain independently deployable. No business logic. |
| Authentication and User Service (`auth-service`) | **Keep** | Cohesive identity boundary: credentials, tokens, roles, profiles. Everything else depends on it. |
| Recipe Service (`recipe-service`) | **Keep** | Core domain: recipe lifecycle, structured recipe content, categories, discovery. Owns the largest dataset and query surface. |
| Interaction Service (`interaction-service`) | **Keep, MVP scope = favorites** | User-scoped interaction data has a different access pattern and lifecycle from recipe content. Keeping it separate preserves the approved microservice boundary without adding speculative features. Likes/comments are extension points only. |
| Notification Service | **Do not create now** | No approved channels, templates, delivery requirements, or async infrastructure. Creating it would be speculative. |
| Reporting and Moderation Service | **Do not create now** | No approved workflow, design, or statuses. Deferred (Phase 5). |
| Payment and Subscription Service | **Do not create now** | Premium/payment requirements are explicitly conditional and unapproved. |

**No additional microservices are introduced by this design.** Future services are added only when their requirements and designs are approved.

### 4.2 API Gateway technology

**Selected: Nginx (approved D1). Spring Cloud Gateway is not used.**

- Nginx provides reverse-proxy routing, header propagation, CORS configuration, request-size/timeout controls, and blocking of `/internal/**` without business logic.
- Nginx Open Source does not provide built-in JWT validation equivalent to Spring Cloud Gateway. The exact edge JWT validation approach (e.g., `auth_request`, njs, or no edge validation) remains a technical design item to document and validate before authentication implementation.
- Every backend service independently validates access JWTs as a resource server (P2); the gateway must not be described as validating JWTs unless the chosen mechanism is configured and tested.
- Nginx and remaining dependency versions are verified and pinned during foundation work, not guessed here. Spring Boot 4.2.1 is approved.

**Gateway responsibilities**

1. Route external requests by path prefix to the owning service.
2. Apply CORS: allow only the configured frontend origin(s), the required methods and headers, and credentials (needed for the refresh cookie).
3. Edge JWT validation only if an approved, documented, tested mechanism is configured; otherwise services independently validate access JWTs and reject malformed/expired tokens.
4. Forward the original `Authorization` header to services; do **not** invent trusted identity headers that clients could spoof.
5. Generate/propagate `X-Request-Id` (correlation ID) and return it in error responses.
6. Strip/deny client-supplied internal headers (`X-Internal-Api-Key`) and reject any request to `/internal/**` (404) so internal APIs are never publicly routable.
7. Return a consistent error envelope for edge-level failures (401, 403, 404, 502/503/504).
8. Optionally apply rate limiting in a later phase (not MVP; may require additional infrastructure approval).

**Gateway non-responsibilities**

- No business rules, no database access, no aggregation/composition of business responses, no token issuance, no user/recipe decisions.

**Gateway requirements**

| Requirement | Purpose |
|---|---|
| Nginx Open Source (pinned version) | Reverse proxy, routing, headers, CORS, `/internal/**` blocking |
| Gateway-level JWT validation mechanism (TBD before authentication phase) | Edge validation only if documented, approved, configured, and tested |
| No Spring Cloud Gateway or Spring Cloud dependency | D1 approved architecture |

No Redis, rate limiter, or service-discovery dependency is required for MVP. Services are addressed by configured static URLs/ports locally and by configuration later.

---

## 5. Data Ownership

| Database | Owning service | Data |
|---|---|---|
| `auth_db` | Auth & User Service | users, user roles, refresh tokens (and future approved auth data) |
| `recipe_db` | Recipe Service | categories, recipes, recipe ingredients, recipe steps |
| `interaction_db` | Interaction Service | favorites (and future approved interactions) |

Rules enforced by design:

- Each service connects only to its own database with its own credentials/role.
- No JPA entity, repository, or SQL in one service references another service's tables.
- No foreign keys across databases. Cross-service identifiers (`author_id`, `user_id`, `recipe_id`) are stored as opaque UUID columns and validated through APIs.
- Each service owns its Flyway migration history and versioned migrations under its own resources.
- The shared `database/migrations/` directory is not used for new migrations (see `project-structure.md`).

---

## 6. Service Communication Overview

- **Synchronous REST/JSON over HTTP(S)** is used for all MVP communication. No message broker (Kafka, RabbitMQ, etc.) is introduced; there is no approved asynchronous requirement for MVP.
- Frontend calls only the gateway. Services are not called directly by the browser.
- Gateway routes synchronously to services.
- Services make internal synchronous REST calls only where cross-service data is genuinely required:

| Caller | Callee | Internal endpoint | Purpose |
|---|---|---|---|
| Recipe Service | Auth Service | `GET /internal/users?ids=...` | Batch author display name/avatar enrichment (cached briefly) |
| Interaction Service | Recipe Service | `POST /internal/recipes/summaries` | Validate recipe existence/visibility and enrich favorites list with recipe summaries |
| Interaction Service | Recipe Service | `POST /internal/recipes/{id}/favorite-count` | Maintain Recipe Service's denormalized `favorite_count` on add/remove |

Details, timeouts, and failure behavior are in `service-communication.md`.

---

## 7. Authentication Flow (Summary)

Full design is in `authentication-design.md`.

### 7.1 Registration / Login

```text
Browser → Gateway → Auth Service
POST /api/v1/auth/register | POST /api/v1/auth/login
Auth Service:
  - validate request, verify/hash password (BCrypt)
  - create/load user + roles
  - issue RS256 access JWT (15 min) in response body
  - create opaque refresh token, store only its SHA-256 hash in auth_db
  - set HttpOnly, Secure, SameSite=Strict, Path=/api/v1/auth refresh cookie (7 days)
Response: access token + user profile in JSON; refresh token only in cookie
```

### 7.2 Authenticated request

```text
Browser --Authorization: Bearer <access JWT>--> Gateway
Gateway: validate signature/issuer/audience/expiry (RS256 public key/JWKS), reject invalid
         route to service with Authorization header unchanged
Service: Spring Security resource server validates the JWT again; applies role + ownership rules
```

Every service validates tokens independently (defense in depth). There is no shared session store.

### 7.3 Refresh / rotation

```text
Browser --POST /api/v1/auth/refresh (refresh cookie + CSRF header)--> Gateway → Auth Service
Auth Service: hash presented token, look up in auth_db
  - if unknown/expired/revoked → 401, clear cookie, (if reused) revoke token family
  - if valid → revoke old token, issue new refresh token in same family, set new cookie,
               return new access JWT
```

### 7.4 Logout

```text
POST /api/v1/auth/logout (refresh cookie) → revoke current refresh token, clear cookie, 204
POST /api/v1/auth/logout-all (Bearer)     → revoke all active refresh tokens for user, 204
```

Access tokens are stateless and expire within 15 minutes; no access-token denylist is introduced in MVP (documented limitation, see `technical-decisions.md`).

---

## 8. Authorization Flow

1. **Authentication**: valid access JWT with `sub` (user UUID) and `roles` (`ROLE_USER`, `ROLE_ADMIN`).
2. **Role checks**: method/endpoint-level rules in each service (`@PreAuthorize` or security matchers). Admin routes are future scope and not implemented in MVP.
3. **Resource ownership**:
   - Recipe: `author_id` must equal authenticated `sub` for update/delete and for viewing own drafts.
   - Favorites: `user_id` is always taken from the JWT `sub`, never from the request body.
   - Profile: a user may only read/modify their own `/users/me`.
4. **Visibility**:
   - Only `PUBLISHED`, non-deleted recipes appear in public discovery/detail.
   - A `DRAFT` recipe is visible only to its owner through authorized endpoints/detail.
   - Requests for inaccessible draft/private IDs return 404 to avoid leaking existence.
5. **Backend is authoritative**: the frontend hides/disables actions as UX only.

---

## 9. Request Routing

Base public API prefix: `/api/v1`. Public response format: JSON.

| External path | Routed to | Notes |
|---|---|---|
| `POST /api/v1/auth/register` | auth-service | public |
| `POST /api/v1/auth/login` | auth-service | public |
| `POST /api/v1/auth/refresh` | auth-service | refresh cookie + CSRF header |
| `POST /api/v1/auth/logout` | auth-service | refresh cookie + CSRF header |
| `POST /api/v1/auth/logout-all` | auth-service | Bearer required |
| `GET /api/v1/users/me`, `PATCH /api/v1/users/me`, `PUT /api/v1/users/me/password` | auth-service | Bearer required |
| `GET /.well-known/jwks.json` | auth-service | public key set (when JWKS approach is enabled) |
| `GET /api/v1/home` | recipe-service | public |
| `GET /api/v1/categories` | recipe-service | public |
| `GET /api/v1/recipes` | recipe-service | public discovery |
| `GET /api/v1/recipes/mine` | recipe-service | Bearer required |
| `GET /api/v1/recipes/{id}` | recipe-service | public for published; owner for draft |
| `POST /api/v1/recipes`, `PUT /api/v1/recipes/{id}`, `DELETE /api/v1/recipes/{id}` | recipe-service | Bearer + ownership |
| `GET/PUT/DELETE /api/v1/favorites/**` | interaction-service | Bearer required |
| `/internal/**` | **blocked by gateway (404)** | service-to-service only |
| Everything else | gateway | 404 error envelope |

Service-specific `GET /actuator/health` is for local operations and is not exposed through the public gateway route table (only gateway health may be exposed by the deployment layer later).

---

## 10. Error Handling

All components return the same error envelope:

```json
{
  "timestamp": "2026-12-26T10:00:00Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Request validation failed",
  "details": [
    { "field": "title", "message": "must be between 3 and 120 characters" }
  ],
  "path": "/api/v1/recipes",
  "requestId": "7f0c3c2e-..."
}
```

- `details` is optional (present for validation errors).
- `requestId` comes from `X-Request-Id` (generated by the gateway if absent).
- No stack traces, class names, SQL, secrets, or internal hostnames are exposed.
- Auth failures return 401 with a generic message.
- Downstream failures are mapped: dependency unavailable → 503 `DEPENDENCY_UNAVAILABLE`; downstream timeout at the gateway → 504 `GATEWAY_TIMEOUT`.
- Error codes and endpoint-specific scenarios are defined in `api-contracts.md`.

---

## 11. Cross-Cutting Concerns

| Concern | Design |
|---|---|
| Configuration | Environment variables / externalized config per service; `.env.example` placeholders only; no committed secrets |
| Secrets/keys | JWT private key, DB credentials, internal API key supplied via environment/secret store; never logged or committed |
| Logging | Structured logs with request ID; never log passwords, tokens, cookies, password hashes, or private keys |
| Validation | Bean Validation on backend DTOs; Zod on frontend (additive only) |
| Observability | Spring Boot Actuator health/info per service; no Prometheus/Grafana stack introduced in MVP |
| Database migrations | Per-service Flyway; Hibernate `ddl-auto=validate` |
| API documentation | OpenAPI per service, generated/validated with springdoc; see `api-contracts.md` |

---

## 12. Proposed Local Runtime Topology (Design Only)

For development after foundation work (ports are proposals, configurable):

| Component | Proposed local port | Database |
|---|---|---|
| Frontend (Vite dev server) | 5173 | — |
| API Gateway | 8080 | — |
| Auth & User Service | 8081 | `auth_db` on local PostgreSQL 5432 |
| Recipe Service | 8082 | `recipe_db` on local PostgreSQL 5432 |
| Interaction Service | 8083 | `interaction_db` on local PostgreSQL 5432 |

This is a logical/local topology only. No containers, scripts, or databases are created in Phase 1.

---

## 13. Architectural Risks (Summary)

Detailed risks and open decisions are in `technical-decisions.md`. Key architectural risks:

1. **Operational complexity of four runtimes** — mitigated by three lean services, shared conventions, static local configuration, and deferred containerization.
2. **Gateway edge-validation approach** — Nginx is approved as the gateway; the edge JWT validation approach and Nginx version must be documented/validated before authentication implementation.
3. **Cross-service consistency** — `favorite_count`, author display data, and orphaned favorites are eventually consistent and handled without distributed transactions.
4. **Missing async infrastructure** — acceptable for MVP; notifications/moderation/reporting deferred rather than building a broker without requirements.
5. **Stateless access-token revocation window** — up to 15 minutes; accepted for MVP and documented.
