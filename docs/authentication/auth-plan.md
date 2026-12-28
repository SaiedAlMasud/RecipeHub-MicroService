# Authentication Phase Plan

**Status:** Approved plan; implementation not started  
**Date:** 2026-12-27  
**Scope:** Authentication and user management for MVP  
**Basis:** `AGENTS.md`, `plan.md`, the Phase 1 designs, the Foundation completion report, the current repository, and the approved decisions recorded in `decision-register.md`.

This plan authorizes only the steps below. Each step ends at its stop point and requires review before the next starts. No future-phase feature is included.

## 1. Approved outcomes

Decisions A–H are approved as qualified below. The full decision record, including the changes from the original recommendations, is in `decision-register.md`.

- **A — Edge JWT:** Only each backend service validates access JWTs. Nginx does not validate tokens and makes no authentication claim.
- **B — Concurrent refresh:** Strict reuse detection except for a 10-second concurrent-rotation grace covering only a revoked token that has an immediate successor. The grace response is `409 REFRESH_CONFLICT`, issues no token, does not clear the cookie, and the client retries once. All other reuse revokes the family and returns `401 REFRESH_TOKEN_REUSED`.
- **C — Refresh family:** A 30-day absolute family cap using an explicit family record. Family expiry and revocation are immutable/central and survive token cleanup.
- **D — Origin and CSRF:** Origin and CSRF-header enforcement live in auth-service only. Nginx keeps CORS and proxies requests; it does not duplicate the active checks. The checks are not a synchronizer-token scheme and are documented as such.
- **E — Login throttling:** Per 15-minute window: 5 failures per email+IP, 30 per email, and 20 per IP. A successful login resets the email and email+IP counters, not the IP counter. Unknown accounts are counted identically.
- **F — Keys:** Verifiers use a locally configured public JWKS/key set. Runtime JWKS fetching is not a request or startup dependency.
- **G — Password change:** Password change revokes all refresh families, and the profile UI includes a password-change form. Password reset remains deferred.
- **H — Surface:** Profile uses display name, read-only email, and avatar URL; Profile/Edit Profile are derived from the design system. No email flows, Google login, admin bootstrap, admin APIs, session-management UI, or stored refresh-token user-agent/IP metadata. Registration keeps `409 EMAIL_ALREADY_EXISTS`.

## 2. Security rules that follow from the decisions

### 2.1 Auth-service request checks

Auth-service, not Nginx, rejects these requests before authentication or controller work:

| Request | Origin | CSRF header | Other |
|---|---|---|---|
| `POST /api/v1/auth/register` | Required, exact allow-list | Not applicable | JSON required |
| `POST /api/v1/auth/login` | Required, exact allow-list | Not applicable | JSON required |
| `POST /api/v1/auth/refresh` | Required, exact allow-list | Required | Refresh cookie used |
| `POST /api/v1/auth/logout` | Required, exact allow-list | Required | Refresh cookie used |
| Other unsafe auth-service methods | Required, exact allow-list | Only if authenticated by a cookie | Bearer only otherwise |

- Safe methods and `OPTIONS` are not state-changing and are exempt. CORS preflight remains Nginx's responsibility.
- The Origin must match one configured exact scheme/host/port. Missing, `null`, malformed, or unlisted Origin is `403 CSRF_ORIGIN_INVALID`.
- The cookie operations require exactly `X-CSRF-Header: 1`. Missing or wrong is `403 CSRF_HEADER_MISSING`.
- A rejected request causes no state change and does not clear the refresh cookie. An invalid refresh credential is an authentication failure and does clear it.
- Nginx still supplies CORS response headers and preflight handling. CORS response headers alone are not treated as an active server-side rejection.
- The approved check is not Spring Security's token-based CSRF mechanism. A dedicated filter enforces the table, the token-based CSRF filter is explicitly disabled, and tests prove the dedicated filter cannot be bypassed. The security rationale is SameSite=Strict, exact Origin, a non-simple request header, and the JSON requirement—not secrecy of the value `1`.

### 2.2 Refresh rotation

- Lock the family record before reading or changing its current token.
- A current, unexpired token in an active family rotates atomically: revoke the old token, link it to its successor, and insert the successor in the same family.
- Only a token revoked by rotation, with an immediate successor and revoked within 10 seconds, gets the concurrent conflict response. It issues no token and does not modify the cookie or family.
- Any other revoked/rotated token is reuse: revoke the family, commit that revocation, clear the cookie, and return 401. Do not implement revocation by throwing an exception that rolls the transaction back.
- A family at its absolute expiry cannot rotate. The successor expires at the earlier of seven days from issue and the family expiry. Cookie `Max-Age` matches the remaining token lifetime.
- Logout is not reuse detection. It revokes the presented current token if valid, leaves the family untouched, is idempotent for missing/invalid cookies, and always clears the cookie.
- Retain revoked predecessors while reuse detection is meaningful. Purge expired/revoked families only after their absolute expiry and only after no retained predecessor is needed for detection.

### 2.3 Throttling

- All windows are 15 minutes, fixed from the first counted failure in that bucket. A blocked request does not extend the window.
- The first five email+IP failures are recorded; once that bucket reaches five, further attempts in the window are rejected before password verification. The email bucket uses 30 and the IP bucket uses 20 independently. Any blocked bucket gives `429 RATE_LIMITED` with `Retry-After`.
- A successful login resets email and email+IP. It does not reset IP. Disabled, unknown-email, and wrong-password failures count the same way.
- Keys are HMAC-SHA-256 values made with a separately configured secret; raw email and IP are not stored. Lookup is still performed for a submitted email whether or not a user exists.
- The client IP comes only from the gateway-overwritten trusted address header. Client-supplied forwarding chains are not trusted.
- No permanent account lockout. Registration throttling is not added by this plan.

## 3. Implementation steps

### Step 1 — Auth schema and persistence

**Files:** `auth-service/.../db/migration/V1__auth_core.sql`; user, role, refresh-family, and refresh-token entities/repositories; migration and repository tests.

Create `users`, `user_roles`, `refresh_token_families`, and `refresh_tokens`. Families carry user, creation, immutable absolute expiry, and family revocation. Tokens reference their family, store only the SHA-256 token hash, and link to their replacement. Add the documented uniqueness, role, expiry, ownership, cascade, and index constraints.

**Tests:** production migrations on a clean test database; duplicate normalized email; duplicate token hash; role constraints; family cascade; replacement foreign key; invalid expiry; JPA schema validation.

**Stop:** schema and persistence only.

### Step 2 — Key set and JWT primitives

**Files:** JWT configuration/key-set loader, token issuer and verifier configuration, JWKS controller, local key-generation script writing outside tracked paths, ignore rules, and tests.

Implement the key rules in section 4. Use an immutable local public key set and an algorithm-restricted RS256 decoder. Require `kid`; do not fetch keys at startup or per request. Expose only public members at `GET /.well-known/jwks.json`.

**Tests:** valid token; wrong signing key; `none`, HMAC, and algorithm confusion; wrong issuer/audience; missing or expired `exp`; future `not-before`; skew boundary; invalid subject UUID; malformed/unknown roles; unknown `kid`; old and new public keys during rotation; missing/invalid key material fails startup without printing it; JWKS exposes no private fields.

**Stop:** JWT primitives and JWKS only.

### Step 3 — Error and security foundation in auth-service

**Files:** shared error writer/request-ID resolver, authentication entry point, access-denied handler, security-exception MVC handlers, Origin and CSRF-header filter from section 2.1, Security configuration, and a test-only protected endpoint.

Resolve the request ID once and reuse it in MVC, security, and filter responses. Write security errors directly; do not use container error dispatch or allow the catch-all exception handler to own security failures. Allow only explicit public paths and deny by default. Do not configure CORS here.

**Tests:** missing/invalid/expired token, insufficient authority, method-security denial, missing CSRF header, bad/missing Origin, and exceptions raised inside controllers. Every 401/403 is the canonical envelope, never 500. Verify required challenge/clear-cookie headers, JSON type, no-store where applicable, and no leakage.

**Stop:** security plumbing proven only against test endpoints.

### Step 4 — Registration

**Files:** registration DTOs, user service/controller, password-policy validator, refresh-family/token creation, cookie writer, and tests.

Normalize and trim input; validate password length in UTF-8 bytes; hash with BCrypt strength 12; assign only `ROLE_USER`; return `201 AuthResponse` and set a new refresh family; do not auto-login through a separate endpoint. Reject unknown JSON fields. Let the database arbitrate duplicate-email races.

**Tests:** 201 and auto-login; exact Origin required; JSON required; unknown fields rejected; duplicate and concurrent duplicate produce 409; password byte limits; cookie attributes and remaining-lifetime `Max-Age`; no password/hash or raw refresh token in JSON/logs.

**Stop:** registration only.

### Step 5 — Login

**Files:** login DTO, credential service/controller, dummy-hash verification path, and tests.

Use the same failure path and response for unknown email, wrong password, and disabled account. Update `last_login_at` only on success and create a new family. Password-hash upgrades occur only after successful verification.

**Tests:** identical generic failures; disabled account cannot log in or refresh; separate login makes a separate family; no response-shape enumeration; expected Origin and JSON checks.

**Stop:** login without throttling.

### Step 6 — Refresh rotation and concurrent/reuse handling

**Files:** refresh service, family-locking repository operations, cookie replacement/clearing, conflict/reuse mapping, and tests.

Implement section 2.2 transactionally. Rotation and revocation must be committed independently of the client-facing failure. Use the approved 10-second predecessor rule and no other grace.

**Tests:** successful rotation; old token after grace revokes family; immediate predecessor in grace gets 409 with no token/cookie changes; expired token/family; revoked family; disabled user; malformed/missing cookie; simultaneous rotations have one winner; committed reuse revocation; retained predecessor detection; cleanup cannot extend absolute expiry; cookie lifetime matches token and family expiry.

**Stop:** refresh only.

### Step 7 — Logout and logout-all

**Files:** logout endpoints/services and tests.

Logout implements section 2.2. `logout-all` requires bearer auth and revokes every family for `sub` only. When the refresh cookie is sent with `logout-all`, it requires `X-CSRF-Header: 1` per section 2.1.

**Tests:** missing/invalid/current/old logout cookies; repeated logout; cookie clearing; logout never revokes a family merely because a predecessor was presented; CSRF/Origin failure changes nothing and clears no cookie; logout-all affects only that user; access tokens retain their documented residual lifetime.

**Stop:** logout endpoints only.

### Step 8 — JWT validation in every service

**Files:** independent Security/JWT configuration in auth-service, recipe-service, and interaction-service; required dependencies; equivalent tests and test-only protected endpoints.

Every service validates locally from its configured public key set. No shared code module and no Nginx/network validation dependency. Auth-service validates bearer requests with the same rules it issues under. Do not add CSRF/Origin checks to recipe/interaction bearer APIs.

**Tests in every service:** matrix from Step 2; valid user access; insufficient role is 403; failures are the envelope and never 500; identity headers never substitute for a token.

**Stop:** resource-server validation only; no business APIs.

### Step 9 — Nginx CORS and proxy alignment

**Files:** `infrastructure/nginx/conf.d/recipehub.conf`, CORS/proxy/error snippets, gateway smoke tests.

Nginx keeps CORS, routing, `/internal/**` and docs blocking, request IDs, proxy headers, safe gateway error envelopes, and a gateway-overwritten trusted client-address header used by throttling. It forwards Origin, CSRF, and Authorization unchanged. It does not enforce Origin/CSRF or JSON content type and does not validate JWTs. Avoid reflecting an unsafe raw URI into JSON; restrict the path value or use a safe fallback.

**Tests:** allowed/disallowed-origin CORS response headers and preflight; headers reach the upstream unchanged; hostile paths still yield valid JSON; no-store/security headers; forwarding address cannot be chosen by the client; existing routing/blocking/404/503/504 behaviour. Do not test or document active auth rejection at Nginx.

**Stop:** gateway behavior proven by smoke tests.

### Step 10 — Login throttling

**Files:** second Flyway migration for throttle buckets, HMAC configuration, atomic repository updates, integration into login, and tests.

Implement section 2.3 with fixed windows and separate email+IP, email, and IP buckets. Check blocked state before expensive password work. On failure, atomically update all applicable buckets; on success, reset only email and email+IP. Clean up expired buckets opportunistically.

**Tests:** every threshold and blocked-path boundary; six buckets/reset interactions; disabled/unknown/wrong-password counting; success reset rules; email cannot be reset by using another IP for the email-wide bucket; IP not reset by success; concurrent failures; Retry-After/429 envelope; only keyed hashes stored; forged forwarding headers do not choose a bucket.

**Stop:** throttling only.

### Step 11 — Profile and password change

**Files:** profile DTO/mapper, user controller/service, password-change service, and tests.

GET/PATCH resolve identity only from `jwt.sub`; no target-user ID exists. Distinguish omitted fields from explicit `avatarUrl: null`, reject empty patches, and reject attempts to change email, ID, roles, or password through PATCH. Password change verifies the current password, enforces the new-password policy, and revokes every refresh family. It returns 204; the client then clears its access token and signs in again. The endpoint remains bearer-authenticated and does not depend on the refresh cookie.

**Tests:** own profile only; field presence semantics; immutable email/ID/roles; validation; wrong current password does not revoke sessions; policy failure; successful change revokes every family, including the caller's; no claim that the current access token is immediately revoked; Origin required for unsafe auth-service requests.

**Stop:** profile and password APIs only.

### Step 12 — Frontend authentication core

**Files:** typed API client/error normalizer, in-memory auth state, refresh coordinator, route guards, and tests.

Store the access token only in memory. Send credentials only to auth-service endpoints and send the CSRF header on refresh/logout and on `logout-all` whenever the refresh cookie is sent (bearer-only `logout-all` needs no CSRF header). Perform one silent refresh at startup, single-flight within the tab, retry an original request once, never retry refresh automatically except the one approved 409 conflict retry, and clear state on terminal 401. On password change, clear auth state and navigate to login. Preserve only validated internal return paths.

**Tests:** no tokens in storage, URLs, or logs; bearer/credentials/header scoping; startup failure remains silent; single-flight; retry once; no loops; conflict retry once; 401 versus 403 handling; guards; safe return paths; password change sign-out.

**Stop:** core client and guards, without final pages.

### Step 13 — Login and registration pages

**Files:** Login/Register forms, validation, API error mapping, integration with auth state, and tests.

Match the design reference. Password confirmation is client-side only. No Google button. Handle validation, generic credentials failure, duplicate email, throttling, loading, keyboard, and error focus states.

**Tests:** validation and submission, mapping 400/401/409/429, duplicate-submit prevention, accessible errors, successful navigation, no credential logging.

**Stop:** auth pages approved.

### Step 14 — Profile pages, password-change form, and session controls

**Files:** Profile, Edit Profile, password-change form, header account controls, logout/logout-all, derived confirmation/error patterns, and tests.

Use the existing design system. Email is read-only; no bio or session list. The password-change form calls Step 11, then performs the required sign-out flow. Logout/logout-all controls update the client state correctly.

**Tests:** guards, edit/cancel/save, explicit avatar clear, password-change validation and re-login, logout/logout-all, header state, guest versus authenticated, accessibility and responsive states.

**Stop:** complete frontend authentication flow.

### Step 15 — Contract and verification pass

**Files:** OpenAPI/contract assertions, security matrix, verification-script adjustments, and implementation notes.

Reconcile endpoints, models, codes, cookie rules, Origin/CSRF ownership, Nginx CORS-only statement, and edge-JWT statement with the implementation. Confirm every intermediate approval stop point was respected.

**Tests:** full matrix in section 5, fresh backend/frontend suites, gateway smoke tests, and `scripts/verify.sh`.

**Stop:** phase completion review. Do not begin recipe work.

## 4. RS256 key handling without committed keys

- Runtime key material lives outside the repository: a current private PKCS#8 PEM, a public JWKS containing the current and accepted previous public keys, and the current `kid`. No private component is placed in a JAR, image layer, database, log, documentation example, or source file.
- `kid` is the public key's RFC 7638 thumbprint. It is stable when the same key is distributed and is never built from a path or shell input.
- Auth-service validates at startup that the private key matches the current public key and fails closed if not. Verifiers fail startup if no usable public key exists. No normal profile generates keys implicitly.
- Local development uses a script that writes to an ignored directory outside `src/main/resources` and never prints private material. `.env.example` contains paths only.
- Deployment mounts the private key read-only only into auth-service with restrictive permissions and mounts public keys into every service. Inline base64 secrets are a fallback only where file mounting is impossible.
- Rotation: generate a new pair; distribute its public key to every verifier; make that `kid` current in auth-service; wait for access-token lifetime plus skew and deployment completion; remove the old public key. On suspected signing-key compromise, remove the compromised public key immediately, rotate, and revoke refresh families as appropriate.

## 5. Security test requirements

1. **401/403 never becomes 500:** exercise failures in a filter, Spring Security, a controller, a method-security-protected service, and error dispatch. Assert the canonical envelope and status, never the default error page or a generic 500. Explicit security handlers must take precedence over the catch-all handler.
2. **Authentication matrix:** absent, malformed, tampered, expired, wrong key, wrong issuer/audience, wrong algorithm, unknown `kid`, bad subject, bad roles. Check status, code, challenge, content type, and no-store where applicable.
3. **Authorization:** authenticated-but-insufficient role and method-security denial produce 403 with the envelope. Hidden resources still use their documented 404.
4. **Origin/CSRF:** test at auth-service for every row in section 2.1, including missing and disallowed Origin and header on cookie endpoints. Assert no state change and no cookie clearing. Gateway tests cover CORS headers, not active rejection.
5. **Refresh:** rotation, grace boundary, family cap, cleanup retention, concurrent requests, logout idempotence, revocation commit after 401, cookie clearing only on authentication failure.
6. **Throttling:** exact 5/30/20 limits, 15-minute boundaries, simultaneous failures, reset/not-reset rules, unknown accounts, IP spoof resistance, `429 RATE_LIMITED` plus `Retry-After`, hash-only storage.
7. **No leakage:** passwords, hashes, raw refresh tokens, cookies, private keys, SQL, stack traces, class names, and internal hosts absent from responses and logs.
8. **Password change:** all families revoked, access-token residual validity acknowledged, incorrect current password causes no revocation, failure does not reveal whether values match beyond the documented field error.
9. **Browser client:** memory-only access token, no token in storage/logs, single-flight, exactly one retry, no loop, safe redirects, correct credentials/header scoping.
10. **Secrets:** generated keys and `.env` remain untracked; verification fails if private-key markers appear in tracked files.
11. **Contract:** all 401/403 paths in all services and gateway-produced errors use the canonical schema; gateway JSON remains parseable for hostile paths.

## 6. Spring Security API verification

Spring Boot 4.2.1's dependency BOM pins Spring Security 7.2.1. The following were checked against the official Spring Security 7.2.1 reference and Javadoc, not inferred from earlier versions:

| Planned use | Verified API/finding | Official source |
|---|---|---|
| Filter chain and authorization | `HttpSecurity.authorizeHttpRequests(...)`, `oauth2ResourceServer(...)`, `sessionManagement(...)`, `exceptionHandling(...)`, and `addFilterBefore(Filter, Class)` exist in 7.2.1 | [HttpSecurity API](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/config/annotation/web/builders/HttpSecurity.html) |
| Local public keys | `NimbusJwtDecoder.withJwkSource(JWKSource)` exists since 7.0 for a local key source; `withPublicKey` handles one key only | [NimbusJwtDecoder API](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/oauth2/jwt/NimbusJwtDecoder.html) |
| Signing | `NimbusJwtEncoder(JWKSource)` and `encode(JwtEncoderParameters)` exist; key selection and `kid` must be controlled by the encoder/key source | [NimbusJwtEncoder API](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/oauth2/jwt/NimbusJwtEncoder.html) |
| Timestamp validation | `JwtTimestampValidator(Duration)` exists. Since 7.0, empty `exp` and `nbf` are allowed by default; this plan must explicitly disallow an empty `exp` | [JwtTimestampValidator API](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/oauth2/jwt/JwtTimestampValidator.html) |
| Issuer, audience, claims | `JwtIssuerValidator`, `JwtClaimValidator`, and `DelegatingOAuth2TokenValidator` are available; audience, UUID subject, and role-list validation are explicit custom validators | [JwtValidators API](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/oauth2/jwt/JwtValidators.html), [JwtIssuerValidator](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/oauth2/jwt/JwtIssuerValidator.html), [JwtClaimValidator](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/oauth2/jwt/JwtClaimValidator.html) |
| Roles claim | `JwtAuthenticationConverter.setJwtGrantedAuthoritiesConverter(...)` exists. The default authority converter is scope-oriented, so the `roles` claim needs an explicit converter | [JwtAuthenticationConverter API](https://docs.spring.io/spring-security/reference/7.2/api/java/org/springframework/security/oauth2/server/resource/authentication/JwtAuthenticationConverter.html) |
| CSRF | The documented built-in mechanism is token repository/request-handler based; the approved static `X-CSRF-Header` plus Origin rule is not that token mechanism and is implemented by a dedicated filter | [CSRF reference](https://docs.spring.io/spring-security/reference/7.2/servlet/exploits/csrf.html) |
| Resource-server independence | A resource server can validate with explicitly supplied key material without issuer discovery or startup calls to auth-service | [Resource Server JWT reference](https://docs.spring.io/spring-security/reference/7.2/servlet/oauth2/resource-server/jwt.html) |

There are three implementation consequences:

1. Construct the decoder from the local public key set with an RS256-only key selector. Do not use issuer discovery, `jwk-set-uri`, or a per-request auth-service call.
2. Use explicit validators to require non-empty `exp`, apply 60-second skew, and validate issuer, audience, UUID subject, and roles. Do not assume the default timestamp validator rejects a missing `exp`.
3. Configure Spring Security's exception handlers and the dedicated Origin/CSRF filter to write the envelope directly. The token-based CSRF filter is explicitly disabled, and the replacement guard must be covered by bypass tests.

No API above is assumed to exist only because it existed in an earlier Spring Security release.
