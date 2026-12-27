# RecipeHub — Phase 1: Authentication and Authorization Design

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Design only. Authentication is not implemented in this phase.

Related: `system-architecture.md`, `microservices-design.md`, `service-communication.md`, `api-contracts.md`, `database-design.md`, `technical-decisions.md`.

---

## 1. Assessment of the Phase 0 Recommendation

Phase 0 recommended:

- Access token: 15 minutes.
- Refresh token: 7 days.
- Rotating refresh tokens.
- HttpOnly refresh cookie.
- Server-side hashed refresh-token storage.

**Verdict: validated and accepted**, with the following clarifications finalized in this document:

| Item | Phase 0 recommendation | Phase 1 validation / finalization |
|---|---|---|
| Auth mechanism | Stateless JWT access + server-side rotating refresh | Confirmed. Fits independent services without a shared session store (no Redis approved). |
| Signing | RS256 asymmetric | Confirmed. Private key only in auth-service; public key/JWKS distributed to verifiers. |
| Access lifetime | 15 min | Confirmed. |
| Refresh lifetime | 7 days | Confirmed per token; proposed absolute token-family cap of 30 days to bound sliding sessions (approval item). |
| Rotation | On every refresh | Confirmed. Old token revoked/replaced; reuse of a rotated/revoked token revokes the whole family. |
| Refresh storage | HttpOnly cookie; hashed server-side | Confirmed: opaque 256-bit token, SHA-256 hash stored; cookie `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`. |
| CSRF | Explicitly addressed | Cookie-authenticated endpoints require a custom header + Origin allow-list + SameSite=Strict. |
| Password hashing | BCrypt or Argon2id | Selected **BCrypt strength 12** (Spring Security `PasswordEncoder`). |
| Email/Google features | Defer / not MVP | No Google login (confirmed). Password reset, email verification deferred (no email provider approved). |

---

## 2. Confirmed Authentication Decisions

- Spring Security for authentication and authorization.
- Email and password only.
- **No Google login** and no external authentication provider for MVP. The design's "Continue with Google" button is omitted/hidden in the React implementation (recorded as an approved deviation from the visual reference).
- Stateless JWT access tokens + server-side refresh tokens.
- Roles: `ROLE_USER` (all registered users), `ROLE_ADMIN` (bootstrapped, future admin scope).

---

## 3. Final Proposed Token Configuration

| Parameter | Proposed value | Notes |
|---|---|---|
| Access token format | JWT (compact JWS) | `typ: JWT`, `alg: RS256`, `kid` header |
| Access token lifetime | **15 minutes** | Configurable; service clock skew tolerance 60 s |
| Access token transport | `Authorization: Bearer <token>` | Stored in memory only on the frontend |
| Access token claims | `sub` (user UUID), `roles` (array), `iss`, `aud`, `iat`, `exp`, `jti` | No email/name/PII in token |
| Issuer (`iss`) | `recipehub-auth` | Configurable |
| Audience (`aud`) | `recipehub-api` | Validated by all services |
| Signing key | RSA 2048-bit (or stronger), RS256 | Private key in auth-service only; `kid` supports rotation |
| Refresh token format | Opaque random 256-bit value, base64url (not JWT) | No claims readable by client |
| Refresh token lifetime | **7 days** per token | New token on each rotation |
| Refresh token family absolute lifetime | Proposed 30 days (configurable) | Requires approval; bounds sliding sessions |
| Refresh storage (server) | SHA-256 hash only in `auth_db.refresh_tokens` | Raw token never stored/logged |
| Refresh cookie name | `recipehub_refresh` | Configurable |
| Cookie attributes | `HttpOnly`, `Secure` (production), `SameSite=Strict`, `Path=/api/v1/auth`, `Max-Age=604800`, no `Domain` | `Secure` may be disabled only in local HTTP development via explicit profile/config |
| Logout | Revoke current refresh token + clear cookie; `logout-all` revokes all user refresh tokens | Access tokens expire naturally |
| Password hashing | BCrypt, strength 12 (`BCryptPasswordEncoder(12)`) | Upgrade/migrate on login if parameters change |
| Password policy | 8–72 bytes (UTF-8); not blank; no arbitrary composition rules | 72-byte limit avoids BCrypt truncation surprises |
| Access-token revocation | None in MVP (stateless) | Accepted ≤ 15 min residual validity; see §9 |

---

## 4. JWT Details

### 4.1 Signing and keys

- Auth Service generates/holds an RSA key pair supplied via configuration/secrets (no committed keys). A development key may be generated locally by the developer and supplied via environment variables; `.env.example` contains placeholders only.
- JWT header includes `kid`. Key rotation is supported by holding a current signing key plus previous public keys during transition.
- Public keys are exposed as JWK Set at `GET /.well-known/jwks.json` on auth-service (routed read-only by the gateway) with cache headers.
- Verifiers (gateway and each service) validate using the JWKS or a configured public key (PEM) as a fallback/bootstrap. They cache keys and refresh on unknown `kid`. Startup must not hard-fail permanently if JWKS is temporarily unavailable when a valid configured public key exists; final operational detail decided in implementation.
- Algorithms allowed: `RS256` only. `none` and HMAC algorithms are rejected.

### 4.2 Claims

```json
{
  "sub": "2f1c8a0e-...",
  "roles": ["ROLE_USER"],
  "iss": "recipehub-auth",
  "aud": "recipehub-api",
  "iat": 1798280000,
  "exp": 1798280900,
  "jti": "c0a8..."
}
```

- `sub` = user UUID. It is the authoritative identity for ownership checks.
- `roles` = granted role authorities. Services map them to Spring Security authorities.
- No password, email, display name, or other PII in the token.

### 4.3 Validation rules (gateway and every service)

- Signature valid, `alg = RS256`, `kid` resolvable.
- `iss` equals expected issuer; `aud` contains expected audience.
- `exp` in the future (with small clock skew, ≤ 60 s); `nbf` not in future if present.
- `sub` present and valid UUID; `roles` a valid list of known roles.
- Failure → `401` with error envelope (`TOKEN_EXPIRED` for expiry, `INVALID_TOKEN` otherwise, or `AUTHENTICATION_REQUIRED` when no token).

---

## 5. Refresh Token Design

### 5.1 Generation and storage

- Generate ≥ 256 bits from a cryptographically secure RNG; encode base64url.
- Store only `SHA-256(token)` (hex) in `auth_db.refresh_tokens.token_hash`; a unique index enforces uniqueness.
- Store `user_id`, `family_id` (UUID, constant across rotations of one login session), `expires_at`, `created_at`, `revoked_at`, `replaced_by_id`, optional `user_agent` (truncated, optional) and `ip_hash` (optional; privacy-aware).
- Never log the raw token or cookie.

### 5.2 Rotation and reuse detection

1. Client sends refresh cookie to `POST /api/v1/auth/refresh`.
2. Server hashes the cookie value and looks up the token row.
3. If not found or expired → `401`, clear cookie.
4. If found but `revoked_at` is set (already rotated/revoked) → **reuse detected**: revoke all tokens in that `family_id`, clear cookie, `401`.
5. If family absolute lifetime (30 days proposed) exceeded → revoke family, `401`, clear cookie.
6. Otherwise: mark current token `revoked_at = now()`, insert new token with same `family_id` and `expires_at = now() + 7 days`, set `replaced_by_id`, update `last_login_at` (optional on refresh), issue new access token, set new refresh cookie.

### 5.3 Cookie configuration

```text
Set-Cookie: recipehub_refresh=<opaque>;
  Path=/api/v1/auth;
  HttpOnly;
  Secure;            (production; local dev only via explicit config)
  SameSite=Strict;
  Max-Age=604800
```

- `Path=/api/v1/auth` limits the cookie to auth endpoints (refresh/logout/password change if needed).
- No `Domain` attribute (host-only cookie).
- The frontend sends requests with `credentials: 'include'` (or Axios `withCredentials: true`) only as needed for auth calls; normal API requests use the Bearer token.
- Frontend never reads the cookie (it cannot; `HttpOnly`).

### 5.4 Logout and revocation

| Action | Behavior |
|---|---|
| `POST /api/v1/auth/logout` | Revoke the refresh token identified by the cookie (if valid), clear cookie, `204`. Idempotent. |
| `POST /api/v1/auth/logout-all` | Authenticated; revoke all active refresh-token families for `sub`, `204`. |
| Password change | Revoke all refresh-token families for the user except the caller's current family when identifiable by the refresh cookie. |
| Role/account disabled | Refresh rejected; access token runs out within 15 minutes. |
| Access-token revocation | Not provided in MVP. Residual validity ≤ 15 minutes. |
| Immediate revocation need | Future option: `jti` denylist or token-version claim backed by shared store; not MVP (requires additional infrastructure). |

---

## 6. Authentication Flows

### 6.1 Register

- `POST /api/v1/auth/register` with `displayName`, `email`, `password`, optional `avatarUrl`.
- Email normalized lowercase; duplicate → `409 EMAIL_ALREADY_EXISTS`.
- User created with `ROLE_USER`, `enabled=true`.
- Access token returned; refresh cookie set (auto-login).
- Password confirmation is client-side only.

### 6.2 Login

- `POST /api/v1/auth/login` with `email`, `password`.
- Any failure (unknown email, wrong password, disabled account) → generic `401 INVALID_CREDENTIALS`.
- Success → access token + refresh cookie + user profile.

### 6.3 Refresh on app load / on 401

- On app start, frontend attempts a single silent `POST /api/v1/auth/refresh` (if it may have a cookie); failure means guest state, no error shown.
- On a `401` for an API call, the API client performs a single-flight refresh; concurrent requests wait on the same refresh promise; on success the original request is retried once; on failure auth state is cleared and protected routes redirect to `/login`.
- Refresh endpoint and auth endpoints are never retried automatically after a failed refresh loop.

---

## 7. Authorization Model

### 7.1 Roles

| Role | Granted | Capabilities (MVP) |
|---|---|---|
| Anonymous guest | — | Home, browse/search, public recipe detail, categories, register, login |
| `ROLE_USER` | registration | All guest capabilities + profile, create/edit/delete own recipes, draft/publish own recipes, favorites |
| `ROLE_ADMIN` | bootstrapped only | Reserved for future admin scope; no admin endpoints in MVP |

- No `ROLE_PREMIUM` until premium requirements are approved.
- Admin bootstrap: no self-registration path, no default credentials. Proposed operator mechanism (startup property with an email to promote, or controlled migration/CLI) requires approval; details in `technical-decisions.md`.

### 7.2 Resource ownership validation

| Resource | Owner check |
|---|---|
| Recipe update/delete | `recipe.authorId == jwt.sub` (lookup by id; never trust `author_id` from body) |
| Draft recipe view | `recipe.authorId == jwt.sub`; otherwise `404` |
| Favorites | Every query/mutation scoped by `user_id = jwt.sub`; `user_id` never read from request |
| Profile | `/users/me` always resolves from `jwt.sub`; no endpoint accepts a target user id in MVP |
| Change password | Requires current password + authenticated `sub` |

- Ownership and visibility are enforced in the service layer, not only controllers or gateway.
- Hiding buttons in the frontend is UX only.

### 7.3 Admin paths

- Reserved prefix `/api/v1/admin/**` not routed in MVP (gateway returns 404). When admin features are approved, they are protected at gateway and service levels.

---

## 8. CORS, CSRF, and Cookie Security

### 8.1 CORS

- Configured at the API Gateway only.
- Allowed origin(s): configured frontend origin (`http://localhost:5173` for dev; production origin later via environment config). No wildcard with credentials.
- Allowed methods: `GET, POST, PUT, PATCH, DELETE, OPTIONS`.
- Allowed headers: `Authorization`, `Content-Type`, `X-CSRF-Header`, `X-Request-Id`.
- Allow credentials: `true` (needed for refresh cookie on auth endpoints).
- Exposed headers: `X-Request-Id`.
- Services are not directly reachable from browsers in deployed environments; they do not need permissive CORS.

### 8.2 CSRF

- Bearer-token endpoints are not cookie-authenticated; CSRF does not apply to them.
- Cookie-authenticated endpoints (`/api/v1/auth/refresh`, `/api/v1/auth/logout`):
  - Cookie has `SameSite=Strict`.
  - Require custom header `X-CSRF-Header: 1`; the gateway/auth-service rejects cookie-authenticated state-changing requests without it.
  - Origin allow-list validated at the gateway (custom headers on cross-origin requests also force CORS preflight).
- `POST /api/v1/auth/login` and `/register` are unauthenticated JSON POSTs; enforce `Content-Type: application/json` and Origin check at the gateway; they do not rely on an existing session.
- Deployment assumption: frontend and API are same-site (same registrable domain) so `SameSite=Strict` cookies work; different-site deployment would require revisiting SameSite/cookie setup.

### 8.3 Security headers

- Gateway adds baseline responses headers where applicable (e.g. `X-Content-Type-Options: nosniff`, `Referrer-Policy`), and disables caching on auth responses.
- Auth responses with tokens/cookies: `Cache-Control: no-store`.

---

## 9. Authentication Failure Handling

| Scenario | HTTP | Code | Notes |
|---|---|---|---|
| Missing token on protected endpoint | 401 | `AUTHENTICATION_REQUIRED` | `WWW-Authenticate: Bearer` |
| Malformed/invalid signature token | 401 | `INVALID_TOKEN` | No details about key/signature |
| Expired access token | 401 | `TOKEN_EXPIRED` | Frontend attempts one refresh |
| Wrong credentials / unknown email / disabled | 401 | `INVALID_CREDENTIALS` | Generic message, no enumeration |
| Missing/invalid refresh cookie | 401 | `INVALID_REFRESH_TOKEN` | Auth clears cookie |
| Reused/revoked refresh token | 401 | `REFRESH_TOKEN_REUSED` | Revoke family, clear cookie (generic message to client) |
| Missing CSRF header on cookie endpoint | 403 | `CSRF_HEADER_MISSING` | Or gateway-level 403 |
| Valid identity but insufficient role | 403 | `FORBIDDEN` | |
| Ownership violation | 403 / 404 | `FORBIDDEN` / `RESOURCE_NOT_FOUND` | Draft/non-visible resources use 404 |
| Invalid request fields | 400 | `VALIDATION_FAILED` | Field details |
| Duplicate email on register | 409 | `EMAIL_ALREADY_EXISTS` | |

- Never include stack traces, token contents, SQL, or dependency hostnames.
- Never log passwords, raw tokens, hashes, or cookies.

---

## 10. Cross-Service Token Validation

- Each business service is an OAuth2 resource server validating the JWT locally (Spring Security + Nimbus). No call to auth-service is needed per request.
- Gateway also validates tokens as an edge defense; it forwards the original `Authorization` header so services validate independently.
- Services do not trust client-provided identity headers. Gateway strips inbound `X-Internal-*` headers.
- **Internal service-to-service calls** use a separate mechanism from end-user JWTs:
  - MVP proposed: `X-Internal-Api-Key` header (value from environment secret, compared in constant time) on `/internal/**`, with `/internal/**` blocked at the gateway.
  - This key is shared between calling service and receiving service (or a single internal key for simplicity) and is never exposed to the browser.
  - Future hardening (with container/network phase): mTLS, network isolation, or service identity tokens. Tracked as an approval item.
- Authorization (roles/ownership) is always enforced by the owning service; internal endpoints return only data needed for the calling service's function.

---

## 11. Deferred Authentication Features (Not MVP)

- Google or any external identity provider (excluded by confirmed decision).
- Password reset ("forgot password") — needs email provider, templates, token table.
- Email verification — needs email provider.
- Account deletion/export.
- Multi-factor authentication.
- Immediate access-token revocation / denylist.
- Refresh-token/browser-session management UI.
- Admin user management UI.

Each requires requirements, design, and approval before implementation.
