# Authentication Decision Register

**Status:** Approved  
**Date:** 2026-12-27  
**Scope:** Authentication Phase only  
**Authority:** Project-owner approval of decisions A–H, including the qualifications recorded below. This register is the current authentication decision record; the historical Phase 1 decision register remains a snapshot.

## Approved decisions

### A — Edge JWT validation

**Approved:** Each backend service validates access JWTs independently. Nginx does not validate JWTs and has no authentication claim. No Nginx `auth_request`, `njs`, or third-party JWT module is introduced.

**Consequences:** The gateway is not a security boundary for token validity. Every protected service must validate signature, key, algorithm, issuer, audience, time, subject, roles, and authorization before acting. Gateway documentation and tests must not claim JWT validation.

**Supersedes:** The D1/ADR-0001 open edge-validation item is resolved by not adding edge validation in this phase. P2's service-validation requirement remains.

### B — Concurrent refresh and reuse detection

**Approved:** Strict reuse detection applies except for a 10-second concurrent-rotation grace. The grace covers only a token revoked by rotation that has an immediate successor. Its response is `409 REFRESH_CONFLICT`, with no token issued and no cookie or family change; the client retries once. Any other revoked/rotated/reused token returns `401 REFRESH_TOKEN_REUSED`, revokes the whole family, and clears the cookie.

**Consequences:** Concurrent legitimate rotations no longer log out the user. An attacker replaying a predecessor during the grace still receives no token. The error contract gains `REFRESH_CONFLICT`. Revocation on reuse must be committed before the 401 is returned.

### C — Refresh family model and absolute cap

**Approved:** A 30-day absolute refresh-family lifetime. A `refresh_token_families` record holds immutable creation/expiry and family revocation; tokens reference that family.

**Consequences:** Rotation locks one family row. Family expiry and revocation do not depend on retaining the earliest token. Revoked token rows needed for reuse detection are retained until the family expiry; cleanup cannot extend the cap. New refresh tokens expire at the earlier of seven days and the family expiry.

### D — Origin and CSRF enforcement

**Approved:** Active Origin and CSRF checks are enforced in auth-service only. Nginx retains CORS, preflight handling, routing, proxy headers, and error responses; it does not duplicate the checks. All unsafe requests handled by auth-service require an exact allow-listed Origin. Refresh and logout additionally require `X-CSRF-Header: 1`. Login and registration require JSON. Missing/invalid Origin is `403 CSRF_ORIGIN_INVALID`; missing/wrong CSRF header is `403 CSRF_HEADER_MISSING`.

**Consequences:** A request reaching auth-service is checked even if it bypassed Nginx. Nginx forwards Origin, CSRF header, and Authorization unchanged; CORS headers are not treated as a server-side rejection. The checks run before authentication/controller work and do not clear the refresh cookie. The approved static header is not a synchronizer token; the built-in token-based CSRF filter is explicitly disabled and a dedicated guard is tested for bypasses. Safe methods and `OPTIONS` are exempt. Non-browser clients must send an allowed Origin.

### E — Login throttling

**Approved:** Per 15-minute fixed window: 5 failures per email+IP, 30 per email, and 20 per IP. Any blocked bucket returns `429 RATE_LIMITED` with `Retry-After` before password verification. A successful login resets the email and email+IP counters; it does not reset the IP counter. Unknown, disabled, and wrong-password failures count identically.

**Consequences:** The throttle is database-backed and keyed by HMAC-SHA-256 values with a separate secret; raw emails and IPs are not stored. A blocked attempt does not extend the fixed window. The IP count is cross-account and cannot be reset by one successful login. A client cannot choose its bucket with a forged forwarding header. `429 RATE_LIMITED` is active MVP behaviour. There is no permanent account lockout and no registration throttle.

### F — Public-key distribution and rotation

**Approved:** Verifiers load a locally configured public key set. Auth-service publishes `/.well-known/jwks.json`, but no service fetches JWKS at startup or per request. Use RS256, deterministic public-key thumbprints for `kid`, fail-closed startup, and an overlapping public-key rotation.

**Consequences:** A new public key reaches all verifiers before auth-service signs with it; the old key remains accepted until old access tokens and deployments have drained. A compromised signing key is removed from verifiers immediately and rotated. Private keys are runtime-only, never tracked or built into artifacts.

### G — Password change

**Approved:** Include the password-change backend and UI form. A successful change revokes all refresh families, including the caller's. The frontend clears its in-memory access token and requires login again.

**Consequences:** The endpoint remains a bearer-authenticated `/users/me/password` operation and does not depend on the refresh cookie. Refresh-cookie path `/api/v1/auth` is unchanged. Existing access tokens retain their documented residual lifetime. Password reset and recovery remain deferred.

### H — MVP user surface

**Confirmed:** Profile fields are display name, read-only email, and avatar URL. Profile/Edit Profile use derived patterns from the design system. Registration keeps `409 EMAIL_ALREADY_EXISTS`. No email verification, password reset, Google/external login, admin bootstrap, admin APIs, admin UI, session list, or refresh user-agent/IP metadata. Access-token revocation remains non-immediate.

**Consequences:** No deferred tables, endpoints, or screens are created. The duplicate-email enumeration trade-off remains accepted. Session metadata needed for throttling is separate from refresh-token records and stores only keyed hashes.

## Related approved constraints

- The access token is held in frontend memory only; the refresh token is an HttpOnly cookie and is never readable by JavaScript or returned in JSON.
- Password hashing is BCrypt strength 12; password length is 8–72 UTF-8 bytes.
- All errors use the canonical envelope; authentication/authorization failures must never fall through to a 500.
- Implementation follows `auth-plan.md` one stop point at a time.

## Spring Security baseline

Spring Boot 4.2.1 pins Spring Security 7.2.1. APIs and defaults in the plan were checked against the official Spring Security 7.2.1 reference and Javadoc. In particular, `JwtTimestampValidator` allows an empty `exp` by default since 7.0, so the plan requires an explicit non-empty-expiry validator; the default JWT authority converter is scope-based, so `roles` needs an explicit converter; and the approved static-header CSRF guard is custom rather than the built-in token mechanism.

### Single token-validation path

**Approved implementation constraint:** Access-token validation uses one path based on Spring Security's `NimbusJwtDecoder` with explicit validators over the configured local public key set. The earlier custom `TokenVerifier` is replaced rather than retained as a parallel verifier. The decoder still rejects a missing `exp` explicitly, and the API error mapping keeps `TOKEN_EXPIRED` distinct from `INVALID_TOKEN`; `TOKEN_EXPIRED` is emitted only for expiry validation failures, while all other token failures map to `INVALID_TOKEN`.
