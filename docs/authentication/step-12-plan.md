# Authentication Step 12 Plan — Frontend Authentication Core

**Scope:** Frontend API/auth core and guards only (no final pages).

- Add typed API models and a normalized `ApiError` parser for the canonical error envelope.
- Keep the access token in a module-level in-memory store only; never write tokens to storage, URLs, or logs.
- Add a low-level HTTP helper that scopes Bearer headers and credentials: credentials are sent only by auth endpoints that receive/send the refresh cookie, and `X-CSRF-Header: 1` is sent on refresh/logout (and cookie-bearing logout-all).
- Add a single-flight refresh coordinator with exactly one retry for `409 REFRESH_CONFLICT`, no automatic refresh for login/register/refresh/logout, and session clearing only on terminal 401 failures.
- Add `apiRequest` that retries an original request once after a successful refresh and never loops; 403 is returned directly.
- Add `AuthProvider`/`useAuth` with one silent startup refresh, in-memory user state, login/register/logout/logout-all/refresh/profile/password-change actions, and state clearing after password change.
- Add `RequireAuth`, `GuestOnly`, and validated internal return paths.
- Add Vitest tests for memory-only storage, header/credential scoping, single-flight, conflict retry, one original retry, no loops, 401 vs 403, startup silence, guards, safe return paths, and password-change sign-out.
- Run `scripts/verify.sh`; commit locally only after it passes.
