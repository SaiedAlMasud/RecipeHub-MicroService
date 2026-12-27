# RecipeHub — Foundation Completion Report

**Date:** 2026-12-27  
**Phase:** Foundation (Phase 1 in `plan.md` roadmap)  
**Report basis:** Fresh repository re-check and fresh command execution on 2026-12-27; earlier reports were not reused.  
**Boundary:** Foundation only. No Authentication Phase implementation was started.  
**Owner approval recorded:** The Phase 0/1 historical-document edits in commits `af986f4`, `09b40f9`, and `ee0cd19` (relative to original commit `151e848`) are **approved by the project owner as a deviation** from the "do not modify historical docs" rule.

## 1. Overall result

The Foundation build, tests, gateway checks, local PostgreSQL role/database setup, and plan-compliance re-check all pass. The protected historical-doc edits are recorded as an approved deviation, the toolchain documentation is complete and current, the frontend formatting convention is configured and documented, and the duplicate lockfile has been removed.

| Area | Result |
|---|---|
| Backend build and tests | Pass — 51 tests, 0 failures/errors/skips |
| Frontend lint, type-check, tests, build | Pass — 24 tests, 0 failures; production build succeeded |
| Nginx config and smoke tests | Pass |
| `scripts/verify.sh` | Pass — `PASS: All verification checks passed` |
| Foundation plan compliance | **Pass with approved deviation** — historical docs modified with owner approval; toolchain evidence complete; frontend formatting convention configured/documented; duplicate lockfile removed |

## 2. Step-by-step re-check

| Step | Status | Evidence |
|---|---|---|
| 0 — Pre-flight verification | **Pass** | Re-ran `java -version` (OpenJDK `21.0.13.1`), `mvn -version` (`3.9.12`), `node -v` (`v22.24.0`), `npm -v` (`10.9.9`), `nginx -v` (`1.28.3`), `psql --version` (`18.7`), `git --version` (`2.53.0`). `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`. Only planned Foundation files exist; `infrastructure/docker/` and `.github/workflows/` are empty. |
| 1 — Repository hygiene and Git baseline | **Pass with approved deviation** | `.gitignore` covers Node/Vite, Java/Maven, env/secrets, logs/temp/dumps, IDE/OS files. `git check-ignore` confirms `.env`, `node_modules/`, `dist/`, `target/`, and Nginx logs are ignored; no `.env`, key, or secret file is tracked. Historical Phase 0/1 docs (`docs/phase-0-review.md`, `docs/phase-1-review.md`, and all 10 files under `docs/phase-1/`) differ from original commit `151e848` due to commits `af986f4`, `09b40f9`, and `ee0cd19` (12 files, +91/-80). **Project-owner approval recorded:** these edits are an approved deviation. The "Historical snapshot" notes were subsequently updated to state that the content was later updated during Foundation. `AGENTS.md`, `plan.md`, `design/`, and `database/migrations/` were not modified by Foundation commits. |
| 2 — Toolchain installation and version verification | **Pass** | Versions are installed and pinned exactly: Java `21.0.13.1`, Maven Wrapper `3.4.0` → Maven `3.9.12`, Spring Boot `4.2.1` (Spring Framework `7.1.1`, Hibernate `7.4.18.Final`, Flyway `12.11.0`, PostgreSQL JDBC `42.7.15`, Tomcat `11.0.30`), springdoc `3.3.1`, Node `.nvmrc` `22.24.0`, npm `10.9.9`, exact frontend dependencies + `package-lock.json`, Nginx `1.28.3`, PostgreSQL `18.7`. `docs/foundation/toolchain.md` now records all pinned versions, compatibility evidence with authoritative source links (Spring Boot system requirements/dependency coordinates, Flyway PostgreSQL support, springdoc FAQ, Vite, Vitest, Tailwind, ESLint, typescript-eslint), Nginx `nginx -V` module evidence, and current environment observations (`JAVA_HOME` set, Node/npm from nvm `22.24.0`, Maven Wrapper working). |
| 3 — Backend service skeletons | **Pass** | Maven parent and three service modules (`auth-service`, `recipe-service`, `interaction-service`) build independently through the reactor. Each has an application class, env-driven `application.yml`, port defaults `8081`/`8082`/`8083`, Flyway with empty production migration locations, JPA `ddl-auto: validate`, Actuator `/actuator/health`, springdoc `3.3.1` (`/v3/api-docs` and Swagger UI tests), and a global exception handler with no-leakage tests. All backend tests pass. Minor deviations: Actuator exposes only `health` (not `info`), and no `config`/`dto`/`controller` scaffold packages were created (only `exception/`). |
| 4 — PostgreSQL foundation | **Pass** | `database/setup-local-postgresql.sql` and `database/documentation/local-postgresql.md` exist. PostgreSQL server accepted connections on port 5432. Verified each role connects to its own development and test database: `auth_db`/`auth_db_test` as `recipehub_auth`, `recipe_db_test` as `recipehub_recipe`, `interaction_db_test` as `recipehub_interaction`. Cross-service access was denied (`recipehub_auth` → `recipe_db` and `recipehub_recipe` → `interaction_db_test`: `permission denied`). `pg_roles` confirms all three roles have `rolsuper=f`, `rolcreatedb=f`, `rolcreaterole=f`; database ACLs revoke `PUBLIC` connect except owner access. Real PostgreSQL Flyway smoke tests passed for all three services; no H2 dependency or fallback. |
| 5 — Nginx gateway foundation | **Pass** | `infrastructure/nginx/` contains `nginx.conf`, `conf.d/recipehub.conf`, proxy/CORS/timeout snippets, README, and smoke tests. `nginx -t` passed inside `smoke.sh`; smoke tests passed health, provisional route forwarding to stub upstreams, `/internal/**` and `/actuator/**`/docs blocking with JSON 404, `X-Request-Id` propagation, `X-Real-IP`/`X-Forwarded-For`/`X-Forwarded-Proto`, `X-Internal-Api-Key` stripping, CORS allowed/disallowed origins, and upstream-unavailable `503` mapping. No JWT validation is configured or claimed. ADR-0001 documents D1, the four JWT-validation options, trade-offs, and the Authentication Phase approval gate. Limitation: only the exact header `X-Internal-Api-Key` is stripped; arbitrary future `X-Internal-*` headers are not stripped yet. The `504` timeout path is configured but not exercised by the smoke test. |
| 6 — Frontend foundation | **Pass** | Vite + React 19.3.1 + TypeScript 6.0.3 strict config builds; ESLint, type-check, 24 Vitest/RTL tests, and production build pass. Tailwind v4 tokens exist (`tokens.css`), Fraunces/Inter woff2 files with OFL license texts and `@font-face` definitions exist without a Google Fonts CDN dependency. Router shell has `MainLayout`, `AuthLayout`, `PageContainer`, header/footer, `NotFoundPage`, `ErrorBoundary`, `LoadingState`, `ErrorState`, `EmptyState`; business pages are non-functional `PlaceholderPage` shells only. Footer avoids fake contact details. Root `.editorconfig` defines the formatting convention and `README.md` documents it; no formatter dependency was added. The duplicate non-npm lockfile was removed with `git rm`; only `frontend/package-lock.json` is tracked, `npm ci` succeeds from it, and no project files reference the removed package manager. |
| 7 — Testing foundation | **Pass** | Fresh `scripts/verify.sh` run after the changes passed: backend `./mvnw test` — 17 tests per service, **51 total**, 0 failures/errors/skips (context load, health, 12 exception-handling cases, 2 OpenAPI cases, Flyway smoke, per service). Frontend — `eslint .` clean, `tsc --noEmit` clean, Vitest **24 tests in 3 files**, Vite production build succeeded. Gateway — `smoke.sh` passed. Additionally `cd frontend && npm ci` succeeded from `package-lock.json` (240 packages, 0 vulnerabilities). Verification script loads `.env`, uses `.nvmrc`/nvm when present, and fails clearly if `.env` is missing. |
| 8 — Documentation and foundation commit | **Pass with approved deviation** | Required docs exist: `README.md`, `docs/foundation/toolchain.md`, `docs/architecture/adr-0001-nginx-gateway.md`, `database/documentation/local-postgresql.md`, `infrastructure/nginx/README.md`. Git history contains logical foundation commits; no secrets or generated artifacts are tracked. The only deviation is the approved historical Phase 0/1 doc modification in commits `af986f4`, `09b40f9`, and `ee0cd19` relative to original commit `151e848` (same approved deviation as Step 1); the snapshot notes now state the content was later updated. Changes from this re-check remain uncommitted as instructed. |
| 9 — Completion report and stop | **Pass** | This report is the final Foundation artifact. No Authentication Phase work, JWT validation, auth endpoints, domain schemas, or business APIs were added. Per instruction, this report and the remediation changes are left uncommitted. |

## 3. Verified versions

| Component | Version / evidence |
|---|---|
| Java runtime / compiler | OpenJDK `21.0.13.1` (`java -version`, `javac -version`), `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64` |
| Maven | `3.9.12`; Maven Wrapper `3.4.0` (`distributionType=only-script`) |
| Spring Boot | `4.2.1` |
| Spring Web MVC / Tomcat | `7.1.1` / `11.0.30` (test logs) |
| Hibernate ORM | `7.4.18.Final` |
| Flyway | `12.11.0` (`flyway-core`, `flyway-database-postgresql`) |
| PostgreSQL JDBC | `42.7.15` |
| springdoc-openapi | `3.3.1` |
| PostgreSQL | `18.7` |
| Nginx | `1.28.3` (Ubuntu, OpenSSL 3.5.5; `nginx -V` confirms `http_auth_request_module` etc.) |
| Node.js | `22.24.0` (`.nvmrc`; active via nvm in current shell) |
| npm | `10.9.9` |
| React / React DOM | `19.3.1` |
| React Router DOM | `7.18.8` |
| TypeScript | `6.0.3` |
| Vite | `8.4.6` |
| Tailwind CSS / `@tailwindcss/vite` | `4.3.5` |
| ESLint / typescript-eslint | `10.17.0` / `8.77.0` |
| Vitest | `5.1.2` |
| React Testing Library / jest-dom / user-event | `16.3.3` / `8.0.0` / `14.6.15` |
| jsdom | `31.3.0` |
| Git | `2.53.0` |

Full compatibility evidence and source links are recorded in `docs/foundation/toolchain.md`.

## 4. Test counts and commands

Executed from repository root on 2026-12-27:

```bash
./scripts/verify.sh
```

Results:

- Backend (`cd backend && ./mvnw test`):
  - `auth-service`: 17 tests, 0 failures/errors/skips
  - `recipe-service`: 17 tests, 0 failures/errors/skips
  - `interaction-service`: 17 tests, 0 failures/errors/skips
  - **Total: 51 tests passed**
- Frontend (`npm run lint && npm run typecheck && npm test && npm run build`):
  - ESLint: passed with no errors
  - TypeScript: passed with no errors
  - Vitest: **3 files, 24 tests passed**
  - Vite production build: passed
- Gateway (`infrastructure/nginx/tests/smoke.sh`):
  - `nginx -t`: passed
  - All smoke assertions: passed
- Overall: `PASS: All verification checks passed`

Additional manual checks:

- `cd frontend && npm ci`: succeeded from `frontend/package-lock.json` (240 packages added, 0 vulnerabilities).
- `git ls-files 'frontend/*lock*'`: only `frontend/package-lock.json` remains tracked.
- Repository search confirms no active project config, script, or documentation references the removed package manager; the duplicate non-npm lockfile is staged for deletion via `git rm`.
- `git status --porcelain=v1 --untracked-files=all`: only the intended remediation changes and this report are uncommitted; no secrets or generated artifacts are tracked.

## 5. Resolved findings from the previous report

1. **Protected historical docs modified (Steps 1 and 8):** resolved as an
   approved deviation. The modifications (`docs/phase-0-review.md`,
   `docs/phase-1-review.md`, and all files under `docs/phase-1/`) relative to
   original commit `151e848` came from commits `af986f4`, `09b40f9`, and
   `ee0cd19`. The project owner approved these edits as a deviation, and this
   report records it. The historical snapshot notes in all 12 files now state
   that the content was later updated during Foundation.
2. **Toolchain evidence incomplete and stale (Step 2):** resolved.
   `docs/foundation/toolchain.md` now lists current verified exact versions,
   compatibility evidence with authoritative source links, Nginx module
   observations, and current local environment observations (`JAVA_HOME`,
   Node/npm from nvm, Maven Wrapper).
3. **Frontend formatting convention missing; duplicate lockfile tracked
   (Step 6):** resolved. Root `.editorconfig` configures the formatting
   convention and `README.md` documents it; no formatter dependency was added.
   The duplicate non-npm lockfile was removed with `git rm`; only
   `frontend/package-lock.json` remains tracked, and `npm ci` succeeds from it.

## 6. Known limitations and deferred decisions

### Authentication Phase deferred decisions

- **D3 (internal service-to-service authentication):** open. Foundation blocks
  `/internal/**` at the gateway and strips `X-Internal-Api-Key`, but no internal
  auth mechanism or internal endpoints exist. Future `X-Internal-*` headers are
  not generically stripped yet.
- **Edge JWT validation:** undecided. ADR-0001 records `auth_request`, `njs`,
  third-party module, and service-only validation options. No Nginx JWT
  validation is configured, tested, or claimed. `nginx -V` confirms
  `http_auth_request_module` is available; any edge approach requires approval
  and tests before claiming support.
- **Service JWT validation:** backend services must become independent Spring
  Security resource servers in the Authentication Phase; no shared session
  store and no `spring-boot-starter-oauth2-resource-server` or auth
  configuration was added in Foundation.
- **Auth-specific gateway/CORS/CSRF headers and token storage:** deferred;
  current CORS snippet is provisional for local development
  (`http://localhost:5173`).

### Open product/API decisions still not finalized

- **P3 (API base prefix, error envelope, pagination):** gateway routes and
  backend/Nginx JSON error shapes are provisional and tested only for mechanics.
- **D4–D9, D14–D16, D20, D23, P4–P9, P11, P13–P15:** not implemented; no uploads,
  domain schemas/tables/seed data, recipe/favorite business APIs, fake footer
  contacts, admin features, or legacy `database/migrations/` removal.
- **D13 (self-hosted fonts):** Fraunces/Inter OFL files are implemented as
  requested by the plan, but the plan notes D13 was not in the earlier approved
  record and should be confirmed by the project owner.

### Technical limitations

- Actuator exposes `health` only; `info` is not exposed despite being mentioned
  in the plan wording.
- Backend scaffold packages `config/`, `controller/`, and `dto/` were not
  created; only the `exception/` scaffold exists.
- Gateway `504 GATEWAY_TIMEOUT` mapping is configured but not exercised by the
  smoke test; upstream-unavailable `503` is tested.
- No Docker, CI/CD, MSW, Playwright, Pact, Spring Cloud Contract, Spring Cloud
  Gateway, H2, or Testcontainers dependencies exist.
- `infrastructure/docker/`, `.github/workflows/`, and `database/migrations/`
  remain empty placeholders.

## 7. Recommended next action

Foundation is complete with the historical-doc deviation approved and recorded.
Review the uncommitted remediation diff and this report, then commit when ready.
Do not begin the Authentication Phase until separately authorized.
