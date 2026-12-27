# ADR-0001: Nginx API Gateway

- **Status:** Accepted (Foundation implementation); edge JWT validation remains open for the Authentication Phase
- **Date:** 2026-12-26
- **Decision ID:** D1
- **Related:** `docs/phase-1/system-architecture.md`, `docs/phase-1/service-communication.md`, `docs/phase-1/technical-decisions.md`, `docs/foundation/phase-plan.md`, `infrastructure/nginx/README.md`

## Context

RecipeHub uses a microservices architecture with three business services:
`auth-service`, `recipe-service`, and `interaction-service`. The browser must
communicate through a single API entry point so that routing, CORS, request
correlation, request-size limits, and internal-endpoint isolation are applied
consistently without putting business logic in the gateway.

The project stack is Java/Spring Boot, but the approved gateway decision is an
Nginx reverse proxy rather than an additional Spring Cloud Gateway service
(D1). Nginx Open Source does not provide built-in JWT validation equivalent to
Spring Cloud Gateway, so edge JWT validation cannot be claimed until an
approved, configured, and tested mechanism exists.

## Decision

Use **Nginx Open Source (pinned locally at 1.28.3)** as the API Gateway and
reverse proxy. Do **not** add Spring Cloud Gateway or another Java gateway
module.

The gateway is implemented in `infrastructure/nginx/`:

- `nginx.conf`: worker settings, request-ID and CORS origin maps, local temp
  paths, and inclusion of `conf.d/*.conf`.
- `conf.d/recipehub.conf`: upstream definitions, routing, health endpoint,
  blocking rules, error mapping, request-size limit, and timeouts.
- `snippets/`: proxy headers, CORS, preflight, and timeout configuration.
- `tests/smoke.sh` and `tests/stub_upstream.py`: local smoke tests using stub
  upstreams on ports 8081–8083.

No business logic, data storage, token issuance, or database access belongs in
Nginx.

## Gateway design

### Listen address and upstreams

The local gateway listens on `127.0.0.1:8080` and proxies to:

| Upstream | Address |
|---|---|
| `auth-service` | `127.0.0.1:8081` |
| `recipe-service` | `127.0.0.1:8082` |
| `interaction-service` | `127.0.0.1:8083` |

### Routing table

The path-prefix routing is implemented provisionally because the final API base
prefix and error envelope depend on the open P3 API contract decision:

| Public path prefix | Destination |
|---|---|
| `/api/v1/auth/`, `/api/v1/users/`, `/.well-known/` | `auth-service` |
| `/api/v1/home`, `/api/v1/categories`, `/api/v1/recipes/**` | `recipe-service` |
| `/api/v1/favorites/**` | `interaction-service` |
| `/healthz` | Served by Nginx (`{"status":"UP"}`) |
| `/internal/**` | Blocked with JSON 404 |
| `/actuator/**` | Blocked with JSON 404 |
| `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` | Blocked with JSON 404 |
| Unknown/deferred paths | JSON 404 |

The route mechanics are tested against stub upstreams, not against final
business API contracts.

### Headers, CORS, limits, and timeouts

- **Proxy headers:** `Host`, `X-Real-IP`, `X-Forwarded-For`,
  `X-Forwarded-Proto`, and `X-Request-Id`. `X-Request-Id` propagates an inbound
  value when present and otherwise generates one with Nginx `$request_id`.
- **Identity/internal headers:** client-supplied `X-Internal-Api-Key` is stripped
  before proxying as defense in depth. Future internal headers must also be
  stripped. The gateway does not trust client-supplied identity headers.
- **CORS:** centralized at Nginx only. The local allow-list permits
  `http://localhost:5173` with credentials, methods
  `GET, POST, PUT, PATCH, DELETE, OPTIONS`, and headers `Authorization`,
  `Content-Type`, `X-CSRF-Header`, `X-Request-Id`. No wildcard is used with
  credentials. Preflight requests return `204`.
- **Request size:** `client_max_body_size 1m`; image uploads are not part of the
  Foundation scope.
- **Timeouts:** proxy connect, send, and read timeouts default to `30s`, with
  final service timeout alignment deferred to later phases.
- **Gateway error responses:** upstream-unavailable and timeout paths return
  `503 DEPENDENCY_UNAVAILABLE` and `504 GATEWAY_TIMEOUT`; unknown/blocked
  routes return `404 RESOURCE_NOT_FOUND`. These JSON envelopes are provisional
  pending approval of the final API error contract (P3).

### `/internal/**` protection

`/internal` and `/internal/**` always return JSON 404 at the gateway and are
never proxied to a service. Client-supplied `X-Internal-Api-Key` is removed at
the edge. Service-side internal authentication (D3) remains an open decision
for a later phase; Foundation does not implement internal endpoints or an
internal API key.

### Local operation and verification

Run Nginx as a normal user from `infrastructure/nginx/`:

```bash
nginx -t -p "$PWD/" -c nginx.conf
nginx -p "$PWD/" -c nginx.conf
./tests/smoke.sh
```

The full repository check is `./scripts/verify.sh`. The gateway smoke test
validates configuration, health, routing, blocking, header forwarding/request
ID propagation, internal-header stripping, CORS allowed/disallowed origins, and
503 mapping. Ports 8080–8083 must be free.

## JWT validation investigation

Nginx Open Source is a reverse proxy, not an identity server. It supports
standard request controls but has no built-in JWKS/JWT validation comparable to
Spring Cloud Gateway. The following options were evaluated for the
Authentication Phase:

| Approach | Description | Advantages | Costs / risks / approval needs |
|---|---|---|---|
| `auth_request` | Nginx sends a subrequest to an auth-service validation endpoint before proxying | Standard Nginx module; no new Nginx modules; centralized edge check | Adds auth-service dependency and per-request latency; needs validation endpoint and caching/failure design; must fail closed; failure behavior must be tested |
| `njs` | Nginx JavaScript module validates JWT signature/JWKS locally | Local validation; no per-request auth-service call if JWKS is cached | Requires `njs` availability and custom crypto/key-rotation code; maintenance and testing burden; must verify installed package support |
| Third-party module | External native JWT module | Potential native performance | Not approved; introduces an unapproved dependency/infrastructure and maintenance risk |
| No edge validation | Services independently validate access JWTs | Simplest; no extra edge complexity or coupling | Gateway cannot reject invalid tokens early; service-level security still applies |

### Current Foundation decision

- **No JWT validation is configured or claimed in Foundation.** The gateway
  forwards requests without validating tokens.
- Backend services will independently validate access JWTs as Spring Security
  resource servers in the Authentication Phase (P2); there is no shared session
  store.
- Any edge validation mechanism (`auth_request`, `njs`, or another approach)
  requires explicit approval during the Authentication Phase and must be
  configured and tested before documentation claims Nginx validates JWTs.
- Nginx Plus, OpenResty, Lua, and third-party modules are not introduced without
  approval.

## Consequences

- One public entry point with centralized CORS, request IDs, routing, and
  basic abuse/edge controls.
- No extra Java gateway service or Spring Cloud dependency.
- The gateway is intentionally thin; services remain authoritative for
  authentication and authorization.
- Final public API routes, error envelopes, and edge JWT validation remain
  subject to later phase approval.
