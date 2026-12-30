# Authentication Phase — Implementation Notes

**Date:** 2026-12-30  
**Scope:** Authentication Phase (Steps 1–15)  
**Authority:** `docs/authentication/auth-plan.md` and `docs/authentication/decision-register.md`.

## 1. Implemented surface

### Auth-service public endpoints

| Method and path | Auth | Success | Notes |
|---|---|---|---|
| `POST /api/v1/auth/register` | Public, exact Origin, JSON | `201 AuthResponse` + refresh cookie | Normalized email, BCrypt 12, `ROLE_USER`, auto-login, `409 EMAIL_ALREADY_EXISTS` |
| `POST /api/v1/auth/login` | Public, exact Origin, JSON, throttled | `200 AuthResponse` + refresh cookie | Generic `401 INVALID_CREDENTIALS` for unknown/wrong/disabled; `429 RATE_LIMITED` with `Retry-After` |
| `POST /api/v1/auth/refresh` | Refresh cookie + exact Origin + `X-CSRF-Header: 1` | `200 AuthResponse` + rotated refresh cookie | `401 INVALID_REFRESH_TOKEN`, `401 REFRESH_TOKEN_REUSED`, `409 REFRESH_CONFLICT`; auth failures clear cookie, conflict/CSRF do not |
| `POST /api/v1/auth/logout` | Refresh cookie + exact Origin + `X-CSRF-Header: 1` | `204` + clearing cookie | Idempotent for missing/invalid cookie; never revokes a family merely due to a predecessor |
| `GET /.well-known/jwks.json` | Public | `200` public JWKS | Current signing key plus any accepted previous public keys; no private members |

### Auth-service bearer endpoints

| Method and path | Success | Notes |
|---|---|---|
| `POST /api/v1/auth/logout-all` | `204` | Identity from JWT `sub` only; revokes every family for that user. If refresh cookie is also sent, `X-CSRF-Header: 1` is required; Origin required for all unsafe requests |
| `GET /api/v1/users/me` | `200 UserProfile` | Identity from JWT `sub` only; `Cache-Control: no-store` |
| `PATCH /api/v1/users/me` | `200 UserProfile` | Partial update of `displayName` and `avatarUrl` with presence semantics; `avatarUrl: null` explicitly clears; empty patch rejected; unknown/immutable fields (`email`, `id`, `roles`, `password`, etc.) rejected |
| `PUT /api/v1/users/me/password` | `204` | Verifies current password, enforces password policy, revokes every refresh family including the caller's. Bearer-only; no refresh-cookie dependency |

### Models

- `UserProfile`: `id`, `email`, `displayName`, `avatarUrl` (nullable), `roles`, `createdAt`.
- `AuthResponse`: `accessToken`, `tokenType` (`Bearer`), `expiresIn` (seconds; 900 by default), `user`. Refresh tokens are never returned in JSON.
- Write requests use strict JSON deserialization (`fail-on-unknown-properties: true`).

### Error codes implemented

Canonical envelope fields: `timestamp`, `status`, `code`, `message`, `details` (present as empty/omitted according to handler), `path`, `requestId`.

- `400 VALIDATION_FAILED`, `400 MALFORMED_REQUEST`
- `401 AUTHENTICATION_REQUIRED`, `401 INVALID_TOKEN`, `401 TOKEN_EXPIRED`, `401 INVALID_CREDENTIALS`, `401 INVALID_REFRESH_TOKEN`, `401 REFRESH_TOKEN_REUSED`
- `403 FORBIDDEN`, `403 CSRF_HEADER_MISSING`, `403 CSRF_ORIGIN_INVALID`
- `404 RESOURCE_NOT_FOUND`
- `405 METHOD_NOT_ALLOWED`, `406 NOT_ACCEPTABLE`
- `409 EMAIL_ALREADY_EXISTS`, `409 REFRESH_CONFLICT`
- `415 UNSUPPORTED_MEDIA_TYPE`
- `429 RATE_LIMITED` (with `Retry-After`)
- `500 INTERNAL_ERROR` (safe generic message; no stack traces/internal details)
- Gateway-produced `503 DEPENDENCY_UNAVAILABLE`, `504 GATEWAY_TIMEOUT` (and `404 RESOURCE_NOT_FOUND` for blocked/unknown routes)

## 2. Refresh cookie rules

- Name: `recipehub_refresh`; value is an opaque random token; only its SHA-256 hash is stored.
- Attributes: `HttpOnly`, `Secure` (configurable via `AUTH_REFRESH_COOKIE_SECURE`), `SameSite=Strict`, `Path=/api/v1/auth`, no `Domain`.
- Per-token TTL: 7 days; absolute family cap: 30 days; new token expiry is the earlier of seven days and family expiry; `Max-Age` matches remaining lifetime.
- Cookie is only sent by browser frontend to auth callback endpoints with `credentials: include`; it is never readable by JavaScript or returned in JSON.
- Auth failures on refresh/logout clear the cookie; CSRF/Origin rejection does not clear it.

## 3. Origin, CSRF, and ownership statements

- Active Origin and CSRF checks live in auth-service (`AuthRequestGuardFilter`), not Nginx.
- All unsafe auth-service requests require an exact configured Origin. `POST /register` and `POST /login` additionally require JSON content type (non-JSON is `415 UNSUPPORTED_MEDIA_TYPE`).
- `POST /refresh`, `POST /logout`, and `POST /logout-all` when accompanied by a refresh cookie require exactly one `X-CSRF-Header: 1`.
- Other unsafe auth-service methods require the CSRF header only when authenticated by a refresh cookie; bearer-only requests do not require it.
- Safe methods and `OPTIONS` are exempt. Token-based Spring Security CSRF is explicitly disabled and covered by bypass tests. The supported header is a layered SameSite/Origin/non-simple-header guard, not a synchronizer token.
- Nginx handles CORS response headers/preflight and proxies requests; it does not duplicate active Origin/CSRF/JSON rejection. Nginx strips inbound `X-Internal-Api-Key` and blocks `/internal/**`.

## 4. Edge JWT and key handling

- Nginx performs no JWT validation and makes no authentication claim.
- Each service independently validates RS256 access JWTs from local public JWKS/key material using the same Spring Security `NimbusJwtDecoder` validation path: explicit non-empty `exp`, 60-second clock skew, issuer, audience, UUID subject, non-empty valid unique roles. No runtime JWKS fetch or startup call to auth-service.
- Private signing keys and private JWK fields are runtime-only and never tracked or placed in JAR/resources. `scripts/generate-auth-keys.sh` writes to ignored paths only, prints no private material, derives `kid` as the RFC 7638 thumbprint, and supports overlapping public-key rotation with `--rotate`.
- Auth-service fails startup when private/public key material is missing, invalid, mismatched, or when the public JWKS contains private fields. Verification fails if private-key markers appear in tracked files.

## 5. Login throttling

- Fixed 15-minute windows from first counted failure: 5 per email+IP, 30 per email, 20 per IP. Blocked requests do not extend windows.
- Thresholds are checked before password verification. Unknown, disabled, and wrong-password failures count identically.
- Successful login resets email and email+IP buckets; IP bucket is retained.
- Bucket keys are HMAC-SHA-256 values using `AUTH_THROTTLE_HMAC_SECRET`; raw email/IP are not stored.
- Client IP is taken only from gateway-overwritten trusted proxy headers (`X-Real-IP`/`X-Forwarded-For` handling implemented in `ClientIpResolver`); client-forged chains are ignored.

## 6. Frontend authentication

- Access token is kept in memory only; no localStorage/sessionStorage or URL persistence.
- Startup performs one silent single-flight refresh; terminal 401 clears auth state silently; refresh conflict (`409`) retries once.
- Original requests retry exactly once after refresh; no loop on repeated 401; 403 is not refreshed.
- Login/Register use controlled forms and allowlisted error mapping; no Google button/divider per approved deviation.
- Protected routes `/dashboard`, `/dashboard/profile`, `/dashboard/profile/edit` use `RequireAuth`; `/login` and `/register` use `GuestOnly` and preserve only validated internal return paths.
- Profile/Edit Profile support display name + avatar URL with explicit clear, read-only email, password-change form that clears auth state and redirects to login, and logout/logout-all confirm dialogs.
- Header shows guest controls (Log in/Register) while unauthenticated and authenticated controls (New recipe, My kitchen, account avatar/profile) after auth, updating immediately on login/logout/profile update.
- No email verification, password reset, Google login, admin surface, session list, or stored refresh-token user-agent/IP metadata (explicitly deferred by decisions H/D16/D17).

## 7. Reconciliation with Phase 1 baseline

`docs/phase-1/api-contracts.md` remains a historical design snapshot. Authentication decisions A–H supersede or refine it as follows:

- **Password change:** decision G revokes **all** refresh families including the caller's; Phase 1 text permitting preservation of the current family is superseded. Wrong current password returns `400 VALIDATION_FAILED` with field `currentPassword` and does not revoke sessions.
- **Refresh conflict:** decision B adds `409 REFRESH_CONFLICT` and `Retry-After`; it issues no token and does not modify the cookie/family.
- **Origin errors:** decision D adds `403 CSRF_ORIGIN_INVALID`; the approved check is a custom filter, not Spring Security's token CSRF mechanism.
- **Throttling:** decision E makes `429 RATE_LIMITED` active MVP behavior (not future).
- **Additional error codes:** `406 NOT_ACCEPTABLE` and `415 UNSUPPORTED_MEDIA_TYPE` are emitted for unsupported response/content types.
- **Logout-all CSRF:** `logout-all` is bearer-authenticated; when a refresh cookie is also sent, the approved cookie-endpoint CSRF rule applies.
- **Profile update:** empty patch rejected; immutable/unknown fields rejected; `avatarUrl: null` clear supported; identity always from `jwt.sub`.
- **Registration surface:** `409 EMAIL_ALREADY_EXISTS` retained; no Google/external login; profile fields are display name, read-only email, avatar URL only.
- **Internal `/internal/users` batch endpoint:** belongs to the upcoming recipe-phase author enrichment integration (decision D3/P9) and is not implemented in the authentication-only phase; `/internal/**` is already blocked at Nginx and recipe/interaction services have local JWT validation foundation.
- **Recipe/interaction domain APIs:** not implemented in the authentication phase; services currently provide JWT validation foundation, health, error envelope, and Flyway/migration smoke coverage. Recipe/favorites endpoints will be implemented in the next approved scope.

## 8. Configuration and verification

Environment variables are documented in `.env.example` only (database URLs/credentials for `*_db` and `*_db_test`, JWT key paths, allowed origins, throttle HMAC secret, refresh-cookie secure flag path). No secrets are committed.

`scripts/verify.sh` runs:

1. Secret-hygiene checks (`.env`/secret files not tracked; private-key markers absent from tracked files).
2. Backend Maven test suites for auth, recipe, and interaction services against local PostgreSQL test databases.
3. Frontend lint, typecheck, Vitest suite, and production build.
4. Nginx gateway smoke tests.

Known MVP limitations: access-token revocation is not immediate (residual validity up to 15 minutes); no password reset/email verification; no image upload (URL only in later recipe phase); no admin/moderation features; no cross-service contract tests beyond OpenAPI/gateway/integration tests until the recipe phase.
