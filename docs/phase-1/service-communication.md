# RecipeHub — Phase 1: Service Communication Design

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Design only. No client code, gateway routes, or infrastructure were created.

Related: `system-architecture.md`, `authentication-design.md`, `microservices-design.md`, `api-contracts.md`.

---

## 1. Communication Principles

- All MVP communication is **synchronous REST/JSON over HTTP(S)**.
- No message broker (Kafka, RabbitMQ, etc.) is introduced for MVP: no approved asynchronous use case exists yet.
- The browser communicates **only** with the API Gateway.
- Each service owns its data; cross-service needs are met with explicit internal APIs, never direct database access.
- Every call has explicit timeouts; failures degrade predictably and never leak internals.

---

## 2. Frontend → Gateway

| Aspect | Design |
|---|---|
| Protocol | HTTPS in deployed environments; HTTP locally |
| Base path | `/api/v1` (configurable via `VITE_API_BASE_URL`) |
| Auth | `Authorization: Bearer <access JWT>` for protected endpoints; `recipehub_refresh` cookie only for `/auth/refresh` and `/auth/logout` |
| Credentials | `withCredentials` only on auth endpoints that use the cookie |
| Cookies | `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`; custom `X-CSRF-Header: 1` on cookie-authenticated calls |
| CORS | Gateway allows only configured frontend origin(s), with credentials |
| Correlation | Gateway generates/propagates `X-Request-Id`; response echoes it |
| Errors | Standard error envelope; frontend normalizes to `ApiError` |
| Refresh | On access-token 401, single-flight refresh then retry original request once |

---

## 3. Gateway → Service Routing

| External path | Service | Public? | Notes |
|---|---|---|---|
| `POST /api/v1/auth/register` | auth-service | Yes | |
| `POST /api/v1/auth/login` | auth-service | Yes | |
| `POST /api/v1/auth/refresh` | auth-service | Cookie + CSRF | Cookie path restriction |
| `POST /api/v1/auth/logout` | auth-service | Cookie + CSRF | |
| `POST /api/v1/auth/logout-all` | auth-service | No (Bearer) | |
| `/api/v1/users/**` | auth-service | No (Bearer) | |
| `GET /.well-known/jwks.json` | auth-service | Yes | |
| `/api/v1/home` | recipe-service | Yes | OPTIONAL bearer |
| `/api/v1/categories` | recipe-service | Yes | |
| `GET /api/v1/recipes` | recipe-service | Yes | OPTIONAL bearer |
| `GET /api/v1/recipes/mine` | recipe-service | No (Bearer) | Route rule matched before `/recipes/{id}` |
| `GET /api/v1/recipes/{id}` | recipe-service | Yes (optional bearer) | Owner draft access |
| `POST/PUT/DELETE /api/v1/recipes/**` | recipe-service | No (Bearer) | Ownership enforced in service |
| `/api/v1/favorites/**` | interaction-service | No (Bearer) | |
| `/internal/**` | **blocked** | — | Gateway returns 404; header `X-Internal-Api-Key` stripped |

Gateway routing implementation details (route predicates/filters) are finalized in foundation implementation; this table is the contract.

---

## 4. Authentication Propagation

1. Gateway receives request.
2. If an `Authorization: Bearer` header is present, the gateway validates it (signature, issuer, audience, expiry, algorithm). Invalid → `401` error envelope; not forwarded.
3. On protected routes, missing token → `401 AUTHENTICATION_REQUIRED`.
4. Gateway forwards the original `Authorization` header unchanged to the target service.
5. The target service independently validates the JWT with Spring Security resource-server support (defense in depth), maps roles, and enforces role/ownership rules.
6. Gateway **never** trusts or forwards client-supplied identity headers as authentication. Any inbound `X-Internal-Api-Key`, `X-User-Id`, `X-User-Roles` headers from clients are stripped/ignored.
7. Public routes accept anonymous requests; if a token is supplied it is validated (invalid token → 401). Services may accept anonymous access for those endpoints.
8. `/internal/**` endpoints are never routable through the gateway.

**Internal service calls (service → service)** are authenticated separately with `X-Internal-Api-Key` (MVP proposal), not with end-user tokens, so that guest-triggered public flows (e.g. recipe list author enrichment) can still work. The API key is an environment secret, compared in constant time, never logged. Hardening via mTLS/network isolation comes with infrastructure phases.

---

## 5. Service-to-Service REST Calls

| # | Caller | Callee | Method & Path | Purpose | Timeout (proposed) | On failure |
|---|---|---|---|---|---|---|
| 1 | recipe-service | auth-service | `GET /internal/users?ids=...` | Batch author summaries for recipe responses | connect 1s / read 2s | Fallback author (`Unknown cook`, `avatarUrl: null`); page still returns; log warning |
| 2 | interaction-service | recipe-service | `POST /internal/recipes/summaries` | Validate recipe visibility on favorite add; enrich favorites list | connect 1s / read 2s | Add → `503 DEPENDENCY_UNAVAILABLE`; List → `503 DEPENDENCY_UNAVAILABLE` |
| 3 | interaction-service | recipe-service | `POST /internal/recipes/{id}/favorite-count` | Maintain denormalized favorite count (`+1`/`-1`) | connect 1s / read 2s | Best effort: log warning, do not fail the favorite operation; count may drift until reconciliation |

Implementation notes:

- Clients use Spring's synchronous `RestClient` with configured base URLs (no service discovery in MVP; URLs via config/environment).
- Batch calls are used to avoid N+1 requests (one call per page/request).
- Retries: only idempotent GET calls may be retried once on connection failure with a short backoff; no automatic retry on POST mutations (`favorite-count` delta could double-apply). The caller ensures deltas are sent once per actual insert/delete.
- No circuit-breaker library is introduced (not in approved stack); timeouts + fallback + logging are the MVP resilience mechanism. A resilience library can be evaluated later with approval.
- Requests propagate `X-Request-Id` for traceability and include `X-Internal-Api-Key`.

### 5.1 Author enrichment flow

```text
GET /recipes (browser)
  → gateway → recipe-service
      → query recipes from recipe_db
      → collect authorIds
      → cache lookup; miss → GET auth-service /internal/users?ids=... (batch)
      → map author summaries into RecipeSummary
  ← 200 response
```

- Cache TTL proposed 60 s; not a source of truth.
- If auth-service is down, recipe content still renders with fallback author.
- Profile display-name changes appear after the cache expires (eventual consistency).

### 5.2 Favorites flow

```text
PUT /favorites/{recipeId} (browser, Bearer)
  → gateway → interaction-service
      → POST recipe-service /internal/recipes/summaries {recipeIds:[id]}
          → if not returned: 404 RECIPE_NOT_FOUND
      → INSERT favorite if not exists (PK prevents duplicates)
      → if inserted: POST recipe-service /internal/recipes/{id}/favorite-count {delta:+1} (best effort)
  ← 204
```

- `DELETE` removes the row (if present) and sends `delta:-1` best effort.
- `GET /favorites` pages over interaction rows, calls summaries for that page, filters/removes orphaned rows lazily.
- No distributed transaction spans the two services; favorites are authoritative in `interaction_db`, recipe existence is authoritative in `recipe_db`.

---

## 6. Error Propagation

- Each service maps its domain/validation/security exceptions to the standard error envelope (`timestamp`, `status`, `code`, `message`, `details`, `path`, `requestId`).
- Internal downstream errors are **not** passed through verbatim:
  - Interaction/Recipe collapse downstream transport failures into `503 DEPENDENCY_UNAVAILABLE` (or fallback where non-fatal, as with author enrichment).
  - Gateway maps unreachable/timed-out services to `503` / `504`.
- No stack traces, internal URLs, SQL, or secrets in any response.
- Validation errors from a service pass through to the client with field details.
- `X-Request-Id` is preserved end-to-end for log correlation.

---

## 7. Timeouts and Failure Handling

| Layer | Connect timeout | Read/response timeout | Behavior |
|---|---|---|---|
| Gateway → service (proposed) | 1 s | 5 s (configurable) | 503 if unreachable, 504 on timeout |
| Service → service (proposed) | 1 s | 2 s | fallback or 503 as per §5 |
| Browser → gateway | browser default | per Axios config (proposed 10 s) | UI error state + retry |

- Timeout values are configuration properties, not hardcoded.
- Fallback hierarchy: optional enrichment (author) degrades gracefully; required validation (favorite add, favorites list) fails with 503 rather than returning incorrect data.
- Health endpoints (Actuator) are used by operators; gateway does not perform start-up service discovery in MVP.

---

## 8. Cross-Service Data Ownership and Consistency

| Data | Owner | Consumer | Consistency model |
|---|---|---|---|
| User credentials/roles/profile | auth-service (`auth_db`) | gateway/services via JWT; recipe-service via internal batch API | Strong for auth at token issuance; profile display names eventually consistent (cache) |
| Recipes/categories | recipe-service (`recipe_db`) | interaction-service via internal API | Recipe changes effective immediately on next call |
| Favorites | interaction-service (`interaction_db`) | interaction-service only | Strong within interaction_db |
| `favorite_count` | recipe-service (`recipe_db`, denormalized) | recipe-service queries | Eventually consistent; best-effort deltas |
| Author ID on recipes | recipe-service (opaque) | — | Never validated by DB FK; display enrichment best effort |

- No distributed transactions.
- No cross-database FKs or database links.
- Orphaned favorites handled lazily; recipe delete does not synchronously delete favorites.
- No shared tables or views.

---

## 9. Why No Message Broker (MVP)

- The only cross-service interactions in MVP are request/response (author enrichment, recipe validation, favorite count) and are bounded to the user request path.
- Notifications, async moderation, search indexing, and analytics are deferred/unapproved and have no requirements yet.
- Introducing Kafka/RabbitMQ now would add operational complexity and an unapproved dependency without a documented business need. It remains a future option once asynchronous requirements are approved.
