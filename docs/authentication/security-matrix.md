# Authentication Security Matrix

**Date:** 2026-12-30  
**Scope:** Authentication Phase (Steps 1–15)  
**Basis:** `docs/authentication/auth-plan.md` section 5 and the approved decisions in `decision-register.md`.

This matrix maps each security test requirement to the automated evidence in the repository. Tests are executed by `scripts/verify.sh`.

## 1. Failure handling and canonical errors

| Requirement | Evidence |
|---|---|
| 401/403 never becomes 500 from filters, Spring Security, controllers, method security, or error dispatch | `SecurityFoundationTests`, `JwtValidationHttpTests`, `GlobalExceptionHandlingTests` (auth); `JwtSecurityTests`, `GlobalExceptionHandlingTests` (recipe/interaction) |
| Security handlers take precedence over catch-all controller advice | `SecurityFoundationTests.securityExceptionsRaisedInsideControllersUseCanonicalEnvelopes`, `errorDispatchReturnsCanonicalEnvelopeNotDefaultErrorPageOr500` |
| Canonical JSON envelope with `timestamp`, `status`, `code`, `message`, `path`, `requestId`; `no-store`; no stack traces/class names/SQL | `GlobalExceptionHandlingTests`, `SecurityFoundationTests`, `RegistrationTests`, `LoginTests`, `LoginThrottleTests`, `RefreshTests`, `LogoutTests`, `ProfilePasswordTests`, recipe/interaction `JwtSecurityTests` |

## 2. Authentication matrix

| Case | Expected | Evidence |
|---|---|---|
| Absent bearer token | `401 AUTHENTICATION_REQUIRED`, `WWW-Authenticate: Bearer` | `SecurityFoundationTests`, recipe/interaction `JwtSecurityTests` |
| Malformed, tampered, wrong key, wrong issuer/audience, `none`, HMAC/algorithm confusion, wrong `kid`, invalid subject, invalid roles, duplicate roles, missing `exp`, future `nbf` | `401 INVALID_TOKEN` canonical envelope | `JwtValidationHttpTests`, recipe/interaction `JwtSecurityTests` |
| Expired token | `401 TOKEN_EXPIRED` distinct code | `SecurityFoundationTests`, recipe/interaction `JwtSecurityTests` |
| Identity headers (`X-User-Id`, `X-Roles`, etc.) cannot substitute for a token | `401` without valid token | `JwtValidationHttpTests`, recipe/interaction `JwtSecurityTests` |
| Invalid bearer token supplied on public auth route | `401 INVALID_TOKEN`, no state change | `SecurityFoundationTests.invalidBearerOnPublicAuthEndpointStillReturnsCanonical401WithoutStateChange` |
| Missing/invalid signature or key material fails startup without leakage | Startup fails without printing key material | `JwtConfigurationTests`, `JwtKeyLoaderTest` (auth) and equivalent service key tests |

## 3. Authorization and method security

| Requirement | Evidence |
|---|---|
| Insufficient role returns `403 FORBIDDEN` envelope | `SecurityFoundationTests`, recipe/interaction `JwtSecurityTests` |
| Method-security denial returns `403 FORBIDDEN` envelope | `SecurityFoundationTests`, recipe/interaction `JwtSecurityTests` |
| Missing or invalid bearer on protected profile/logout-all endpoints returns canonical 401 | `ProfilePasswordTests`, `LogoutTests` |
| Resource ownership/masking rules for recipes are deferred to recipe phase | Covered by recipe-phase tests when implemented |

## 4. Origin and CSRF ownership

| Request | Enforcement and expected result | Evidence |
|---|---|---|
| Unsafe auth-service request with missing, `null`, malformed, trailing-slash, or disallowed Origin | `403 CSRF_ORIGIN_INVALID`, no state/cookie change | `SecurityFoundationTests`, `RegistrationTests`, `LoginTests`, `RefreshTests`, `LogoutTests`, `ProfilePasswordTests` |
| `POST /refresh` and `POST /logout` without exactly `X-CSRF-Header: 1` | `403 CSRF_HEADER_MISSING`, no token/family/cookie change | `SecurityFoundationTests`, `RefreshTests`, `LogoutTests` |
| `POST /logout-all` with refresh cookie requires CSRF header; bearer-only does not | CSRF required only when cookie is sent | `LogoutTests.logoutAllRequiresBearerAndOriginAndCsrfOnlyWhenCookieIsSent` |
| Register/login require JSON `Content-Type` and exact Origin, not CSRF header | Non-JSON `415 UNSUPPORTED_MEDIA_TYPE`; bad Origin `403` | `SecurityFoundationTests`, `RegistrationTests`, `LoginTests` |
| Safe methods and `OPTIONS` exempt | No Origin/CSRF rejection | `SecurityFoundationTests` |
| Bypass attempts (wrong header, forged headers, trailing slash, bearer + cookie) | Rejected by dedicated filter; token-based CSRF disabled | `SecurityFoundationTests` |
| Nginx forwards `Origin`, `X-CSRF-Header`, `Authorization` unchanged; CORS only at gateway; no active rejection at Nginx | Smoke tests assert allowed/disallowed CORS response headers, forwarded headers, preflight | `infrastructure/nginx/tests/smoke.sh` |

## 5. Refresh, reuse, and logout

| Requirement | Evidence |
|---|---|
| Atomic rotation, predecessor revoked and linked to successor, successor expiry capped by family expiry | `RefreshTests` |
| Immediate predecessor within 10-second grace returns `409 REFRESH_CONFLICT` with no token, cookie, or family change | `RefreshTests`, `GlobalExceptionHandlingTests` |
| Reuse after grace returns `401 REFRESH_TOKEN_REUSED`, revokes family, commits revocation, clears cookie | `RefreshTests` |
| Expired token/family, revoked family, disabled user, malformed/missing cookie clear cookie or reject as specified | `RefreshTests` |
| Concurrent rotations have exactly one winner; concurrent logout/refresh leaves no live token | `RefreshTests`, `LogoutTests` |
| Retained predecessor detection works and cleanup cannot extend absolute family expiry | `RefreshTests`, `AuthSchemaIntegrationTest` |
| Logout missing/invalid/current/old cookie idempotent and clears cookie; logout never revokes family merely from a predecessor | `LogoutTests` |
| Logout-all uses JWT `sub` only, revokes the caller's families, leaves other users untouched; residual access token remains until expiry | `LogoutTests` |
| Cookie rules: `recipehub_refresh`, `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth`, no `Domain`, `Max-Age` matches remaining token lifetime | `RegistrationTests`, `LoginTests`, `RefreshTests`, `LogoutTests` |

## 6. Login throttling

| Requirement | Evidence |
|---|---|
| Exact 5 email+IP, 30 email, 20 IP limits in 15-minute fixed windows; blocked request does not extend window | `LoginThrottleTests` |
| Blocked bucket returns `429 RATE_LIMITED` with `Retry-After` before password verification | `LoginThrottleTests` (`PasswordEncoder` spy proves no password work) |
| Unknown, disabled, and wrong-password failures count identically | `LoginThrottleTests` |
| Successful login resets email and email+IP only, never IP | `LoginThrottleTests` |
| Email bucket accumulates across IPs; IP bucket accumulates across emails | `LoginThrottleTests` |
| Concurrent failures do not lose updates and respect threshold | `LoginThrottleTests` |
| Client IP comes only from gateway-overwritten trusted header; forged forwarding headers do not choose a bucket | `LoginThrottleTests` |
| Only HMAC-SHA-256 keyed hashes stored; no raw email/IP | `LoginThrottleTests` |
| Expired buckets do not block and are cleaned opportunistically | `LoginThrottleTests` |

## 7. No leakage and secrets

| Requirement | Evidence |
|---|---|
| Passwords, hashes, raw refresh tokens, cookies not in JSON responses or logs | `RegistrationTests`, `LoginTests`, `RefreshTests`, `ProfilePasswordTests` |
| Private keys never logged or echoed in startup errors | `JwtConfigurationTests`, `JwtKeyLoaderTest` |
| Error responses contain no exceptions, stack traces, class names, SQL, or internal host details | `GlobalExceptionHandlingTests`, all `assertEnvelope` integration assertions |
| `.env` and `secrets/` untracked; verification fails if private-key markers appear in tracked files | `scripts/verify.sh` secret-hygiene check |
| Access token stored in browser memory only, not local/session storage or logs | `authCore.test.tsx`, `authPages.test.tsx`, `profilePages.test.tsx` |

## 8. Password change

| Requirement | Evidence |
|---|---|
| Successful change revokes every refresh family including caller's; other users unaffected | `ProfilePasswordTests.successfulPasswordChangeRevokesEveryFamilyForCallerAndKeepsAccessResidual` |
| Wrong current password and policy failure do not revoke sessions or change password | `ProfilePasswordTests.wrongCurrentPasswordAndPolicyFailureDoNotRevokeSessions` |
| Wrong current password is field error `currentPassword`; no extra account-state disclosure | `ProfilePasswordTests` |
| Access-token residual validity acknowledged (not claimed revoked immediately) | `ProfilePasswordTests`, `LogoutTests` |
| Frontend signs out, navigates to login, and allows re-login after password change | `profilePages.test.tsx` |
| Endpoint is bearer-only and does not depend on refresh cookie; Origin required for unsafe request | `ProfilePasswordTests` |

## 9. Browser client

| Requirement | Evidence |
|---|---|
| Access token only in memory; no storage, URL, or log leakage | `authCore.test.tsx`, `authPages.test.tsx` |
| Credentials only on auth cookie endpoints; CSRF header on refresh/logout; bearer scoping | `authCore.test.tsx` |
| Single-flight startup refresh; silent failure; conflict retry once; terminal 401 clears state | `authCore.test.tsx` |
| Original request retried once after refresh; no loops; 403 not refreshed | `authCore.test.tsx` |
| Safe internal return paths only | `authCore.test.tsx`, `authPages.test.tsx` |
| Route guards for guests/authenticated users; profile/password/logout UI flows | `authCore.test.tsx`, `profilePages.test.tsx` |
| Login/register forms validate, map 400/401/409/429/500/network, prevent duplicate submit, focus errors, no Google UI | `authPages.test.tsx` |

## 10. Contract and gateway

| Requirement | Evidence |
|---|---|
| Auth OpenAPI document exposes all implemented endpoints, request/response models, and no private fields or internal routes | `OpenApiTests.apiDocsMatchAuthPhaseEndpointsAndModelsWithoutPrivateFields` |
| All services expose OpenAPI docs and swagger UI in test context | `OpenApiTests` in each service |
| Gateway blocking `/internal/**`, `/actuator/**`, docs; safe JSON 404/503/504/503; hostile paths parseable; request ID replacement; security headers; CORS only | `infrastructure/nginx/tests/smoke.sh` |
| Gateway makes no JWT validation claim; each service validates locally | `infrastructure/nginx/README.md`, recipe/interaction `JwtSecurityTests`, `JwtConfigurationTests` |

## 11. Verification command

`scripts/verify.sh` runs backend tests, frontend lint/typecheck/tests/build, secret hygiene checks, and Nginx smoke tests. Authentication Step 15 is complete only when that script exits zero.
