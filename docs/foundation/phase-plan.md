# RecipeHub — Foundation Phase Execution Plan

**Document status:** Proposed for project-owner approval  
**Date:** 2026-12-26  
**Phase:** Foundation Phase (Phase 1 in `plan.md` roadmap)  
**Mode:** Planning only — no implementation or project initialization performed  
**Planned repository location when approved:** `docs/foundation/phase-plan.md`

---

## 1. Foundation Objectives

The Foundation Phase establishes a clean, buildable, testable, and reviewable baseline for RecipeHub without implementing product features. Completion means:

1. Repository structure and Git hygiene are established, with secrets and generated artifacts excluded.
2. Toolchain and dependency versions are verified for compatibility and pinned exactly.
3. Three independently runnable Spring Boot service skeletons exist: `auth-service`, `recipe-service`, and `interaction-service`.
4. An Nginx reverse-proxy gateway foundation exists with routing mechanics, security boundaries, and documented JWT-validation investigation.
5. Local PostgreSQL databases and least-privilege roles exist for the three services, and connectivity/migration mechanics are verified.
6. A React + TypeScript + Vite frontend foundation exists with routing, design tokens, self-hosted fonts, layout shell, shared header/footer foundations, responsive foundation, and derived loading/error/empty patterns.
7. Baseline automated tests, linting, type-checking, builds, OpenAPI setup, and health checks pass.
8. Setup, architecture, routing, environment, and testing documentation is sufficient for the next phase to begin.

Foundation does **not** implement authentication, business APIs, domain schemas, recipe/favorite features, Docker, CI/CD, or deployment.

---

## 2. Confirmed Inputs and Constraints

### 2.1 Verified current repository state

Inspected on 2026-12-26:

- Git is already initialized (`.git` exists with an initial commit). The Phase 0 report's statement that Git was absent is outdated.
- `.gitignore` exists but is empty.
- `README.md` is empty.
- `backend/`, `frontend/`, `database/documentation/`, `database/migrations/`, `infrastructure/docker/`, `infrastructure/scripts/`, `.github/workflows/` are empty placeholders.
- Existing documentation and design files are present under `docs/` and `design/`.
- Installed locally:
  - OpenJDK `21.0.13.1`
  - Node.js `22.22.1`
  - PostgreSQL `18.7`
- Not currently available on PATH:
  - Maven (`mvn`)
  - npm (`npm`)
  - Nginx (`nginx`)

These findings must be re-verified at implementation start.

### 2.2 Confirmed architecture

```text
React + TypeScript + Vite SPA
            |
            v
      Nginx API Gateway
       /      |       \
      v       v        v
auth-service recipe-service interaction-service
      |       |        |
      v       v        v
   auth_db recipe_db interaction_db
```

- One local PostgreSQL server instance may host the three databases during development.
- Each service owns only its database. No shared application database, no direct cross-service database access, no cross-database foreign keys.
- Cross-service communication uses approved APIs only.
- No additional business services.
- Nginx is the approved API Gateway. No Spring Cloud Gateway or Spring Cloud dependency is to be added unless independently justified and approved.
- Docker, Testcontainers, CI/CD, deployment, message brokers, Redis, and external auth providers are not part of Foundation.

### 2.3 Approved decisions applied

| Decision | Foundation application |
|---|---|
| D1 | Nginx gateway; no Spring Cloud Gateway. |
| D2 | Verify compatible stable versions and pin exact versions during Foundation. |
| D12 | Derive missing screens/UI states consistently from the existing design system. |
| D18 | Local PostgreSQL for integration/migration tests; no Docker/Testcontainers; MSW/Playwright/contract tooling remain later approval items. |
| D19 | Git is initialized; prepare `.gitignore` and exclude secrets before foundation commits. |

Authentication decisions approved for future phases constrain Foundation only indirectly (e.g., every service must later be able to act as an independent JWT resource server; no shared session store). Authentication implementation is out of scope for Foundation.

### 2.4 Decisions that remain open and must not be silently approved

- D3 — Internal service-to-service authentication mechanism
- D4 — Recipe image handling
- D5 — Ingredient unit and scaling rules
- D6 — Categories and "Quick & easy" semantics
- D7 — Featured/popular data sources
- D8 — Discovery filter/search semantics
- D9 — Recipe deletion semantics
- D14 — Real footer contact details
- D15 — Cook's tip and share behavior
- D16 — Admin/optional feature scope
- D20 — Legacy `database/migrations/` removal
- D23 — Ownership error status
- Proposed decisions P3–P9, P11, P13–P15 unless separately approved

**Note on D13 (fonts):** The approved decision record did not include D13, but this planning request explicitly asks the Foundation plan to cover self-hosted Fraunces/Inter fonts. The plan treats self-hosted OFL font files as requested scope and asks the project owner to confirm this in the approval checklist.

---

## 3. Target Repository Structure

```text
RecipeHub/
├── AGENTS.md                          # existing, unchanged
├── plan.md                            # existing, unchanged
├── README.md                          # completed foundation setup documentation
├── .gitignore                         # completed
├── design/                            # existing visual source of truth, unchanged
├── docs/
│   ├── phase-0-review.md              # existing, unchanged
│   ├── phase-1/                       # existing, unchanged
│   ├── phase-1-review.md              # existing, unchanged
│   ├── foundation/
│   │   ├── phase-plan.md              # this plan (after approval)
│   │   ├── toolchain.md               # verified pinned versions and compatibility notes
│   │   └── foundation-report.md       # completion report (after implementation)
│   ├── architecture/
│   │   └── adr-0001-nginx-gateway.md  # D1 gateway and JWT investigation
│   ├── api/                           # reserved
│   ├── database/                      # reserved
│   └── requirements/                  # reserved
├── frontend/
│   ├── index.html
│   ├── package.json
│   ├── package-lock.json
│   ├── tsconfig.json
│   ├── vite.config.ts
│   ├── eslint.config.js
│   ├── .env.example
│   ├── public/
│   └── src/
│       ├── main.tsx
│       ├── app/                       # App, router, providers
│       ├── components/
│       │   ├── layout/                # MainLayout, AuthLayout, PageContainer, SiteHeader, SiteFooter
│       │   └── ui/                    # design primitives and derived state components
│       ├── features/                  # folder scaffolding only; no business features
│       ├── lib/                       # config/format foundations only
│       ├── types/
│       ├── styles/                    # Tailwind entry, design tokens
│       └── assets/
│           └── fonts/                 # self-hosted Fraunces/Inter woff2 + license notes
├── backend/
│   ├── pom.xml                        # Maven parent/aggregator
│   ├── mvnw / mvnw.cmd / .mvn/        # Maven Wrapper
│   ├── auth-service/
│   │   ├── pom.xml
│   │   └── src/{main,test}/...
│   ├── recipe-service/
│   │   ├── pom.xml
│   │   └── src/{main,test}/...
│   └── interaction-service/
│       ├── pom.xml
│       └── src/{main,test}/...
├── infrastructure/
│   ├── nginx/
│   │   ├── nginx.conf
│   │   ├── conf.d/recipehub.conf
│   │   ├── snippets/                  # proxy headers, CORS, timeouts
│   │   ├── README.md
│   │   └── tests/                     # config/route smoke checks
│   ├── scripts/                       # optional local helper scripts only (no secrets)
│   └── docker/                        # remains empty; Docker is deferred
├── database/
│   ├── documentation/                 # local PostgreSQL setup documentation
│   └── migrations/                    # existing legacy placeholder; DO NOT REMOVE (D20 open)
└── .github/workflows/                 # remains empty; CI/CD deferred
```

Notes:

- No `backend/api-gateway/` Java module is created.
- Per-service Flyway migrations will live under each service's `src/main/resources/db/migration/` when domain schema work begins. Foundation leaves these directories without business migrations.
- `infrastructure/docker/` and `.github/workflows/` remain untouched placeholders.
- `database/migrations/` remains untouched because D20 is not approved.

---

## 4. Exact Implementation Sequence

Each step should be reviewable before proceeding. Do not start a later step if an earlier step has failing checks.

| Step | Work package | Complexity |
|---|---|---|
| 0 | Pre-flight verification and baseline audit | Small |
| 1 | Repository hygiene, `.gitignore`, and Git baseline | Small |
| 2 | Toolchain installation and dependency/version verification | Medium |
| 3 | Backend Maven parent, Maven Wrapper, and service skeletons | Large |
| 4 | Local PostgreSQL roles/databases and backend connectivity/migration tests | Medium |
| 5 | Nginx gateway foundation and JWT-approach ADR | Medium |
| 6 | Frontend initialization, design tokens, fonts, layout shell, derived states | Large |
| 7 | Testing foundation across backend, gateway, and frontend | Medium |
| 8 | Documentation, verification run, and foundation commit | Medium |
| 9 | Foundation completion report and stop for owner approval | Small |

---

## 5. Task-by-Task Expected File and Directory Changes

### Step 0 — Pre-flight verification

**Complexity:** Small

Actions:
- Re-run environment checks (`java -version`, `node -v`, `npm -v`, `mvn -v`, `nginx -v`, `psql --version`, `git status`).
- Confirm repository contents match §2.1.
- Confirm no unapproved application files exist.

Expected file changes: **none**.

Exit criteria: environment and repository facts recorded accurately before edits.

---

### Step 1 — Repository hygiene and Git baseline

**Complexity:** Small

Expected changes:
- Modify `.gitignore`.
- Do not modify `plan.md`, `AGENTS.md`, `design/*`, or Phase 0/1 docs.
- Do not delete any placeholder or legacy directory.

`.gitignore` must cover at least:
- Node/Vite: `node_modules/`, `dist/`, coverage output, local caches, `.vite/`
- Java/Maven: `target/`, `.mvn/timing.properties`, build outputs, IDE files (`.idea/`, `*.iml`, `.classpath`, `.project`, `.settings/`)
- Environment/secrets: `.env`, `.env.*`, except `!.env.example`; `*.pem`, `*.key`, `*.p12`, `*.jks`; local credential files
- OS/editor files (`.DS_Store`, swap files)
- Local logs, temporary files, database dumps/backups

Git actions:
- Confirm the existing initial commit contains no secrets or generated artifacts.
- Do not rewrite existing history unless the owner explicitly requests it.
- Commit foundation work in logical commits after verification.

Files that must never be committed:
- Any real `.env` file or credentials
- JWT private keys, keystores, internal API keys (future phases)
- `node_modules/`, `target/`, `dist/`, coverage output
- Local database dumps or logs
- IDE/OS state files

---

### Step 2 — Toolchain installation and dependency/version verification

**Complexity:** Medium

Actions:
- Install/verify Maven, npm (matching Node 22), and Nginx locally.
- Install Maven Wrapper into the backend parent after Maven is available; commit wrapper files so builds do not depend on global Maven.
- Verify compatibility from authoritative sources (release notes, compatibility matrices, Maven Central/npm metadata) before pinning.

Verification matrix and provisional baseline:

| Component | Provisional baseline / action | Compatibility checks required |
|---|---|---|
| Java | Java 21 LTS (currently 21.0.13.1) | Spring Boot support for Java 21 |
| Spring Boot | Current stable 3.x (or newer stable line if verified) | Java 21, Spring Data JPA/Hibernate, Flyway, springdoc |
| Spring Cloud | **Not added** | No gateway/Cloud dependency needed under D1 |
| Maven | Stable Maven 3.9.x via wrapper | Spring Boot Maven plugin compatibility |
| PostgreSQL | Local 18.7 currently installed; verify support | Spring Boot JDBC driver, Flyway PostgreSQL support; if incompatible, install/use an approved supported major and document it |
| Flyway | Version aligned with Spring Boot BOM or pinned compatible version | PostgreSQL major support; `flyway-database-postgresql` requirement |
| springdoc-openapi | Version compatible with chosen Spring Boot | Spring MVC compatibility |
| Node.js | Node 22 LTS (currently 22.22.1) | Vite, ESLint, Vitest support |
| React / React DOM | Current stable compatible pair | React Router, RTL, Vite plugin compatibility |
| TypeScript | Current stable | Vite/ESLint/React types compatibility |
| Vite | Current stable | Node version support |
| Tailwind CSS | Choose one major (v3 or v4) after verification | Config/plugin approach consistent across docs and code |
| React Router | Current stable major | React version compatibility |
| Axios, React Hook Form, Zod | Current stable compatible versions | TypeScript/React compatibility |
| ESLint + TypeScript ESLint + plugins | Compatible stable set | ESLint major/config format compatibility |
| Vitest + React Testing Library + jest-dom + user-event + jsdom | Compatible stable set | Vite/React/Node compatibility |
| Nginx | Stable Open Source release | Available modules (`nginx -V`), local config syntax |

Pinning strategy:
- Maven: Spring Boot parent/BOM plus explicit pinned versions for non-managed dependencies; commit Maven Wrapper.
- Frontend: exact versions in `package.json` and committed `package-lock.json`.
- Record exact versions and verification notes in `docs/foundation/toolchain.md`.
- Do not add Spring Cloud Gateway, MSW, Playwright, Pact, Spring Cloud Contract, Docker, or other unapproved tools.

Expected files:
- `docs/foundation/toolchain.md`
- Backend wrapper files created in Step 3
- Frontend lockfile created in Step 6

---

### Step 3 — Backend service skeletons

**Complexity:** Large

Expected structure:

```text
backend/
├── pom.xml
├── mvnw
├── mvnw.cmd
├── .mvn/wrapper/...
├── auth-service/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/recipehub/auth/
│       │   ├── AuthServiceApplication.java
│       │   ├── config/
│       │   ├── controller/            # health/info only via Actuator; no business controllers
│       │   ├── dto/                   # package scaffold only
│       │   ├── exception/             # global exception handling scaffold
│       │   └── ...
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/          # empty; no domain migrations
│       └── test/java/com/recipehub/auth/...
├── recipe-service/                    # same pattern, package com.recipehub.recipe
└── interaction-service/               # same pattern, package com.recipehub.interaction
```

Per-service foundation dependencies:
- Spring Web
- Spring Data JPA
- Bean Validation
- Spring Boot Actuator
- Flyway Core + PostgreSQL Flyway module
- PostgreSQL JDBC driver (runtime)
- springdoc-openapi starter (version verified for chosen Spring Boot)
- Test: Spring Boot Test, JUnit 5, AssertJ, Mockito, Spring Security Test only if needed for security scaffolding (no auth implementation)

Configuration conventions:
- `application.yml` per service with env-var-driven datasource, port, and application name.
- Local defaults only where non-secret; database passwords must come from environment variables.
- Flyway enabled with per-service locations; JPA `ddl-auto: validate`.
- Actuator exposes only `health` and `info` by default; health endpoint at `/actuator/health`.
- Server ports configurable; proposed local defaults: auth `8081`, recipe `8082`, interaction `8083`.
- No `spring-boot-starter-oauth2-resource-server` or authentication configuration implemented in Foundation. (It may be added in Phase 2.)

Error handling foundation:
- Add a global exception handler scaffold that prevents stack traces/internal details from leaking and returns a controlled framework-level error response.
- Final public error envelope, error codes, and `/api/v1` conventions depend on unapproved P3; do not treat a provisional shape as an approved contract. Tests should assert controlled handling/no leakage rather than cementing unapproved contract details.

Validation conventions:
- Use Jakarta Bean Validation annotations on future DTOs; no entities exposed as API DTOs; controllers delegate to services (documented convention; no business endpoints yet).

Logging conventions:
- Structured, level-appropriate application logs; include service name/request correlation where available.
- Never log passwords, tokens, cookies, secrets, or private keys.
- Foundation provides configuration convention only; no auth data exists yet.

OpenAPI setup:
- Configure springdoc per service; verify `/v3/api-docs` and Swagger UI load.
- No business API contracts are defined in Foundation.
- OpenAPI path/grouping conventions remain provisional pending P3 approval.

Flyway prerequisites:
- Dependencies and configuration only.
- Empty `src/main/resources/db/migration/` in each service.
- No business tables or production seed migrations in Foundation.
- Migration verification uses a test-scoped migration fixture (Step 4).

Expected files:
- `backend/pom.xml`
- Maven Wrapper files
- Three `*/pom.xml`
- Three application classes, config classes, exception-handler scaffold, `application.yml`, test classes
- Per-service `.env.example` (or root documented environment template if approved; no secrets)
- `docs/foundation/toolchain.md` updated with backend versions

---

### Step 4 — PostgreSQL foundation

**Complexity:** Medium

Local setup plan:
- Use locally installed PostgreSQL; verify version compatibility with Spring Boot/Flyway before pinning. If PostgreSQL 18.7 is incompatible, install a supported approved major and document it.
- Create development databases:
  - `auth_db`
  - `recipe_db`
  - `interaction_db`
- Create test databases:
  - `auth_db_test`
  - `recipe_db_test`
  - `interaction_db_test`
- Create separate least-privilege login roles per service, one per database (and separate test roles or test database ownership), e.g.:
  - `recipehub_auth`
  - `recipehub_recipe`
  - `recipehub_interaction`
- Revoke default broad connect privileges so each role can connect only to its own database(s); grant ownership/privileges only on its own database.
- Document exact local setup commands in `database/documentation/local-postgresql.md` and `README.md`; passwords are supplied locally and never committed.

Environment variable conventions (names provisional until service config is finalized):
- `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD`
- `RECIPE_DB_URL`, `RECIPE_DB_USERNAME`, `RECIPE_DB_PASSWORD`
- `INTERACTION_DB_URL`, `INTERACTION_DB_USERNAME`, `INTERACTION_DB_PASSWORD`
- Optional test profile variables or documented test URLs pointing to `*_test` databases.
- `.env.example` contains placeholders only; real `.env` is gitignored.

Database integration-test strategy:
- Spring Boot integration tests run against real local PostgreSQL test databases, not H2.
- Test profile uses test database URLs/credentials from environment or documented local defaults that contain no real secrets.
- Flyway migration verification applies a test-scoped fixture migration to a clean test database (under test resources or test configuration) to prove migration execution and cleanup work; production migration directories remain empty.
- Tests isolate state via schema recreate/clean or transaction rollback; no production data.
- If local PostgreSQL is not configured, integration tests fail with a clear actionable message; do not silently skip or fall back to H2.
- Document commands to create/reset local test databases. No Docker/Testcontainers.

Expected files:
- `database/documentation/local-postgresql.md`
- Service test configuration/resources for PostgreSQL profiles
- Migration smoke test classes per service
- `.env.example` placeholders
- `README.md` setup section (finalized Step 8)

---

### Step 5 — Nginx gateway foundation

**Complexity:** Medium

Expected files:
- `infrastructure/nginx/nginx.conf`
- `infrastructure/nginx/conf.d/recipehub.conf`
- `infrastructure/nginx/snippets/proxy-headers.conf`
- `infrastructure/nginx/snippets/timeouts.conf`
- `infrastructure/nginx/snippets/cors.conf` (placeholder/configurable)
- `infrastructure/nginx/README.md`
- `infrastructure/nginx/tests/` (config/smoke test script or documented commands)
- `docs/architecture/adr-0001-nginx-gateway.md`

Foundation configuration scope:
- Local Nginx listens on a configurable port (proposed `8080`).
- Upstreams:
  - `auth-service` at `127.0.0.1:8081`
  - `recipe-service` at `127.0.0.1:8082`
  - `interaction-service` at `127.0.0.1:8083`
- Reverse proxy routing structure for the planned service prefixes:
  - `/api/v1/auth/`, `/api/v1/users/`, `/.well-known/` → auth-service
  - `/api/v1/home`, `/api/v1/categories`, `/api/v1/recipes` → recipe-service
  - `/api/v1/favorites` → interaction-service
- **Dependency on P3:** Base prefix `/api/v1` and final error envelope/pagination conventions are proposed, not approved. Foundation may implement routing mechanics and test them against health/stub responses, but must not claim final public API contract/error shape. If P3 remains unapproved, route configuration is documented as provisional and gateway shell tests focus on health, forwarding mechanics, and `/internal/**` blocking.
- Gateway health endpoint (e.g., `/healthz`) served by Nginx.
- Block `/internal/**` publicly with 404/403 and never proxy it to services. Also strip client-supplied internal headers such as `X-Internal-*` at the edge as defense in depth.
- Proxy headers: preserve `Host` as configured, set `X-Real-IP`, `X-Forwarded-For`, `X-Forwarded-Proto`, and generate/propagate `X-Request-Id`. Do not trust client-supplied identity headers.
- Request size default: modest configurable value (e.g., `client_max_body_size 1m`; no upload flow is approved under D4).
- Timeouts: explicit configurable proxy connect/read/send timeouts (e.g., 30s defaults), aligned with later service timeout design.
- CORS: centralized at Nginx only. Configurable allow-list (no wildcard with credentials); local dev origin `http://localhost:5173` documented; methods/headers minimal; preflight handling. Final auth-specific headers depend on Phase 2 CSRF/header decisions, so keep the snippet structured and clearly documented as provisional where needed.
- No JWT validation configured or claimed in Foundation.
- No Nginx Plus, OpenResty, third-party modules, or additional auth services.

JWT investigation requirement (documented in ADR, not implemented):
1. Nginx Open Source capabilities and limitations.
2. Options:
   - `auth_request` subrequest to an auth-service validation endpoint
   - `njs` module-based JWT/JWKS validation if available in the installed Nginx package
   - third-party module (requires approval; not introduced)
   - no edge validation; services are the authoritative validators
3. Trade-offs: security, latency/dependency on auth-service, key/JWKS caching and rotation, operational complexity, maintenance, and testability.
4. Backend services will independently validate access JWTs as Spring Security resource servers in Phase 2; no shared session store.
5. `/internal/**` is blocked at the gateway, and service-side internal authentication remains open under D3.
6. Any chosen edge-validation approach is an approval item for the Authentication Phase and must be configured and tested before any claim that Nginx validates JWTs.

---

### Step 6 — Frontend foundation

**Complexity:** Large

Expected structure:

```text
frontend/
├── index.html
├── package.json
├── package-lock.json
├── tsconfig.json
├── vite.config.ts
├── eslint.config.js
├── .env.example
├── public/
└── src/
    ├── main.tsx
    ├── app/
    │   ├── App.tsx
    │   ├── router.tsx
    │   └── providers.tsx
    ├── components/
    │   ├── layout/
    │   │   ├── MainLayout.tsx
    │   │   ├── AuthLayout.tsx
    │   │   ├── PageContainer.tsx
    │   │   ├── SiteHeader.tsx
    │   │   └── SiteFooter.tsx
    │   └── ui/
    │       ├── Button.tsx
    │       ├── Logo.tsx
    │       ├── LoadingState.tsx
    │       ├── ErrorState.tsx
    │       ├── EmptyState.tsx
    │       └── ...
    ├── features/                      # empty/scaffold folders only
    ├── lib/
    │   ├── config.ts
    │   └── format.ts
    ├── types/
    ├── styles/
    │   ├── index.css                  # Tailwind entry + tokens
    │   └── tokens.css                 # design tokens
    └── assets/
        └── fonts/                     # Fraunces/Inter woff2 + OFL license files
```

Frontend work:
- Initialize Vite React + TypeScript with strict TypeScript.
- Configure Tailwind with design tokens from `design/RecipeHub redesign.html` and Phase 1 design analysis:
  - colors (`ink`, `muted`, `line`, `page`, `accent`, `accent-hover`, `surface`, input/border/badge/tint/illustration tokens)
  - typography (Fraunces headings, Inter body, weights/tracking/sizes)
  - radii, spacing, max width, focus-visible style, transitions, reduced-motion behavior
- Self-host Fraunces and Inter woff2 files under `src/assets/fonts/` with OFL license notes and `@font-face` definitions. No runtime Google Fonts CDN dependency. Confirm font files/licensing during implementation.
- Routing foundation with React Router:
  - `MainLayout` with `SiteHeader`, `<main>`, `SiteFooter`
  - `AuthLayout` split-panel shell (no header/footer)
  - `PageContainer`
  - `NotFoundPage` and route-level error boundary using derived design-system patterns (D12)
  - Do not implement full business pages (Home, Browse, Detail, Login, Register, Dashboard, Add Recipe) in Foundation; route placeholders may exist only as non-functional shells if needed for layout tests.
- Shared header/footer foundations:
  - Build presentational `SiteHeader` with props for guest/user state and active route without auth logic.
  - Build presentational `SiteFooter`; **D14 is unapproved** — do not publish fake contact details; use clearly marked non-functional placeholder/configurable content or omit contact values until approved.
  - Omit Google login button/divider per confirmed decision; no auth UI behavior in Foundation.
- Derived state patterns per D12:
  - `LoadingState` / skeleton pattern
  - `ErrorState` with retry affordance
  - `EmptyState` with message/action
  - `ErrorBoundary` and `NotFoundPage`
  - Confirmation dialog/toast primitives may be deferred to the relevant feature phase unless needed for Foundation tests; if added, derive consistently from design tokens.
- Responsive foundation:
  - max-width 1280px, fluid padding, responsive grid/layout primitives, focus-visible ring, ≥44px targets, reduced motion.
- Configuration:
  - `VITE_API_BASE_URL` in `.env.example` (placeholder only, e.g. `/api/v1` or gateway URL).
  - No token storage, auth client/interceptors, or business API modules yet; those belong to Phase 2+.
- Linting/formatting:
  - ESLint configured for TypeScript/React; formatting convention configured and documented.
- Tests:
  - Vitest + React Testing Library + jest-dom + jsdom smoke tests for app shell, derived state components, layout/header/footer rendering, token/font CSS presence where practical.
  - No MSW, Playwright, or business page tests.

---

### Step 7 — Testing foundation

**Complexity:** Medium

Test setup and commands (exact commands depend on pinned versions; finalize in docs):

Backend:
- `cd backend && ./mvnw test` — unit/context/API-doc/health tests
- Integration profile command, e.g. `./mvnw verify -Ppostgres-it` or documented env vars — real PostgreSQL connectivity/migration smoke tests
- Per-service run: `./mvnw -pl auth-service spring-boot:run` (and recipe/interaction)

Tests:
- Spring context load test per service
- Actuator health endpoint test (`/actuator/health` returns UP with test database or mocked health dependency)
- Global exception handling/no-leakage test
- OpenAPI endpoint verification (`/v3/api-docs` returns 200/valid JSON; Swagger UI resource reachable)
- Local PostgreSQL connectivity test per service
- Flyway test-scoped migration smoke test on clean test database
- No H2

Gateway:
- `nginx -t -c <absolute path>/infrastructure/nginx/nginx.conf` (or documented prefix/path)
- Smoke test: start Nginx with test config and verify health endpoint, `/internal/**` denial, request ID/forwarded headers, and routing to stub/health upstreams
- No JWT validation claim or test until the approach is approved and implemented in Phase 2

Frontend:
- `cd frontend && npm run lint`
- `npm run typecheck` (or `npx tsc --noEmit` if no script)
- `npm test -- --run`
- `npm run build`

Repository checks:
- `git status` review; confirm ignored artifacts/env files are not tracked.

---

### Step 8 — Documentation and foundation commit

**Complexity:** Medium

Documentation changes:
- `README.md`: project overview, prerequisites, pinned versions, repository structure, service responsibilities, local setup (PostgreSQL roles/databases, backend services, Nginx, frontend), environment variables (names/placeholders only), build/test commands.
- `docs/foundation/toolchain.md`: exact versions and compatibility verification.
- `docs/architecture/adr-0001-nginx-gateway.md`: D1 decision, gateway design, JWT investigation, `/internal/**` protection, open auth-phase decision.
- `database/documentation/local-postgresql.md`: local database/role setup and test database commands.
- `infrastructure/nginx/README.md`: local Nginx run/config/test instructions and routing table.
- `docs/foundation/foundation-report.md`: implementation summary, changed files, tests executed/results, known limitations, unresolved decisions, next recommended phase.
- Do not modify historical Phase 0/1 docs, `plan.md`, `AGENTS.md`, or design files.

Commit:
- Review `git diff` and `git status`.
- Ensure no secrets, `.env` files, build artifacts, `node_modules`, `target`, or local DB files are tracked.
- Commit foundation work in logical commits.

---

### Step 9 — Completion report and stop

**Complexity:** Small

- Summarize deliverables, tests executed/results, known limitations, open decisions, and recommended next step.
- Stop at the Foundation Phase boundary. Do not begin Authentication Phase work.

---

## 6. Dependency and Version Verification Plan

1. Install/verify local tools first (Maven, npm, Nginx).
2. Check official compatibility documentation for each dependency group before creating files:
   - Java 21 + Spring Boot + Spring Data JPA/Hibernate + Flyway + PostgreSQL
   - springdoc-openapi + Spring Boot
   - Node 22 + Vite + React + TypeScript + ESLint + Vitest
   - Tailwind major version choice and plugin/config style
   - Nginx Open Source version/modules available locally
3. Pin exact versions:
   - Backend: Maven parent/BOM + explicit versions; Maven Wrapper.
   - Frontend: exact `package.json` versions + committed lockfile.
4. Record rationale and any compatibility caveats in `docs/foundation/toolchain.md`.
5. Do not add Spring Cloud Gateway or Spring Cloud dependencies.
6. Do not introduce MSW, Playwright, contract-testing tools, Docker/Testcontainers, or other unapproved dependencies.

---

## 7. Nginx Gateway Design and Security Investigation

### 7.1 Approved gateway shape

- Nginx is the single external API entry point.
- No business logic, database access, or token issuance in Nginx.
- Responsibilities in Foundation: reverse proxy routing, health endpoint, CORS configurable skeleton, forwarded headers/request IDs, request size/timeouts, blocking `/internal/**`, stripping internal headers.
- No JWT validation implemented or claimed in Foundation.

### 7.2 JWT validation investigation (document in ADR; decide in Authentication Phase)

| Approach | Description | Pros | Cons / approval needs |
|---|---|---|---|
| `auth_request` | Nginx sends subrequest to an auth-service validation endpoint before proxying | Uses standard Nginx module; no new Nginx modules; centralized edge check | Adds auth-service dependency/latency; needs validation endpoint/caching design; must fail closed; test failure behavior |
| `njs` | Nginx JavaScript module validates JWT signature/JWKS locally | Local validation; no per-request auth-service call if JWKS cached | Requires njs available/installed; custom JS crypto/key-rotation code; maintenance/testing burden; must verify package support |
| Third-party module | e.g., external JWT module | Potential native performance | Not approved; introduces unapproved dependency/infrastructure |
| No edge validation | Services independently validate JWTs | Simplest, no extra edge complexity | Gateway cannot reject invalid tokens early; still meets service-level security requirement |

Decisions not to make silently:
- Do not introduce Nginx Plus, OpenResty, Lua, third-party modules, or a new auth service.
- Do not claim edge validation works until configured and tested.
- Backend services remain independent JWT resource servers regardless of gateway approach (Phase 2).
- `/internal/**` is blocked at the gateway; service-to-service auth mechanism (D3) remains open.

### 7.3 CORS and headers

- CORS handled centrally at Nginx; configurable allowed origins, no wildcard with credentials.
- Local frontend origin (proposed `http://localhost:5173`) documented.
- Forwarding: `Host`, `X-Real-IP`, `X-Forwarded-For`, `X-Forwarded-Proto`, `X-Request-Id`.
- Strip client-supplied internal headers (`X-Internal-*`) at the edge.
- Final auth-related headers/CSRF header handling belongs to Authentication Phase.

---

## 8. PostgreSQL Setup Plan

- Local PostgreSQL server hosting `auth_db`, `recipe_db`, `interaction_db`.
- Separate test databases `auth_db_test`, `recipe_db_test`, `interaction_db_test`.
- Separate least-privilege roles per service/database; revoke broad public connect; each role connects only to its own database(s).
- Connection config via environment variables; `.env.example` placeholders only; real credentials never committed.
- Each service owns Flyway configuration and migrations under `src/main/resources/db/migration/`.
- No production/business schemas or tables in Foundation; test-only Flyway fixture for migration mechanics.
- Real PostgreSQL for integration/migration tests; no H2; no Docker/Testcontainers yet.
- Legacy `database/migrations/` untouched (D20 open); documented as deprecated/unused.

---

## 9. Frontend and Backend Initialization Plan Summary

- Frontend: Vite React TS strict, Tailwind tokens, self-hosted Fraunces/Inter, React Router shell, layout/header/footer foundations, derived loading/error/empty/not-found/error-boundary states, responsive foundation, lint/type-check/test/build. No business pages or auth/API logic.
- Backend: Maven parent + wrapper, three Spring Boot service skeletons with Web/JPA/Validation/Actuator/Flyway/PostgreSQL/springdoc, environment-based config, health endpoints, controlled error-handling scaffold, validation/logging conventions, Flyway prerequisites, PostgreSQL connectivity and migration smoke tests. No business APIs/auth/domain schemas.
- Gateway: Nginx reverse-proxy foundation with routing structure, CORS/timeouts/request-size defaults, forwarded headers/request ID, `/internal/**` blocking, local config/tests, and JWT investigation ADR.

---

## 10. Testing and Verification Commands (Finalized After Version Pinning)

Planned command categories:

```bash
# Backend (from backend/)
./mvnw test
./mvnw verify                  # includes PostgreSQL integration profile as configured

# Per-service local run (examples)
./mvnw -pl auth-service spring-boot:run
./mvnw -pl recipe-service spring-boot:run
./mvnw -pl interaction-service spring-boot:run

# Gateway (paths/commands finalized after Nginx install)
nginx -t -c /absolute/path/to/infrastructure/nginx/nginx.conf
# plus documented smoke test script/commands

# Frontend (from frontend/)
npm run lint
npm run typecheck
npm test -- --run
npm run build
```

Verification rules:
- Do not claim a test passed without executing it.
- Document any test that cannot run and why.
- Fix failing checks before marking Foundation complete.
- Do not weaken assertions or delete tests to pass.

---

## 11. Definition of Done

Foundation is complete only when all applicable items are true:

- [ ] `.gitignore` excludes secrets, dependencies, build artifacts, local DB artifacts; no secrets tracked.
- [ ] Exact compatible versions verified and pinned; recorded in `docs/foundation/toolchain.md`.
- [ ] Maven Wrapper works; backend parent and three services build independently.
- [ ] Each service starts, exposes `/actuator/health`, serves OpenAPI docs, and has controlled error handling.
- [ ] Local PostgreSQL roles/databases exist per documented setup; each service connects only to its own database.
- [ ] Real PostgreSQL connectivity and Flyway smoke tests pass; no H2.
- [ ] Nginx config passes `nginx -t`; health/forwarding/`/internal/**` blocking smoke tests pass; no JWT validation claimed.
- [ ] ADR documents D1 Nginx gateway and JWT-validation options/decision gate.
- [ ] Frontend initializes, builds, lints, type-checks, and tests pass.
- [ ] Design tokens, self-hosted fonts, layout shell, shared header/footer foundations, responsive foundation, and derived loading/error/empty/not-found states exist.
- [ ] No business pages/features/auth/domain schemas/migrations exist.
- [ ] Setup documentation covers repository structure, local dev, env vars, service responsibilities, Nginx routing, PostgreSQL setup, build/test commands.
- [ ] No Docker/Testcontainers/CI/CD/MSW/Playwright/contract tools added.
- [ ] `database/migrations/` untouched; Phase 0/1 docs, `plan.md`, `AGENTS.md`, and design files unchanged.
- [ ] Completion report records changed files, tests executed/results, limitations, and unresolved decisions.

---

## 12. Risks and Mitigations

| Risk | Mitigation |
|---|---|
| Missing local Maven/npm/Nginx | Verify/install in Step 2 before scaffolding; document prerequisites |
| PostgreSQL 18 compatibility with Spring Boot/Flyway | Verify support matrix before pinning; install compatible major if needed |
| Nginx JWT expectations exceed Open Source capability | ADR documents limitation/options; no unverified validation; auth-phase approval gate |
| Scope creep into authentication/business features | Explicit out-of-scope list and Definition of Done |
| Unapproved decisions silently implemented | Section 13 dependency list; provisional labels where relevant |
| Secrets committed | `.gitignore`, placeholders only, pre-commit review |
| Font licensing/hosting issue | Use OFL files from authoritative source; include license notes; confirm D13 in approval checklist |
| Tailwind v3/v4 mismatch | Decide once during version verification; document config approach |
| Tests depend on local PostgreSQL setup | Document exact setup/reset commands; clear failure message when absent; no H2 fallback |
| Gateway route contract tied to unapproved P3 | Keep route mechanics provisional; final base prefix/error envelope gated on P3 approval |
| Existing Git history vs D19 | Do not rewrite history; complete `.gitignore` before foundation commits |

---

## 13. Dependencies on Unapproved Decisions

| Open decision | Foundation impact | Handling |
|---|---|---|
| D3 internal auth | Internal endpoints not implemented; gateway blocks `/internal/**` only | No internal API key/config in Foundation |
| D4 image handling | No upload UI/storage or image schema | Request size default only; no upload feature |
| D5–D9 domain rules | No domain schemas/tables/seed categories/recipe forms/filters | Deferred to relevant phases |
| D14 footer contact details | Shared footer foundation | Use non-functional/placeholder configurable content; do not publish fake contact details |
| D15–D16 | No cook's tip/share/admin/optional features | Deferred |
| D20 legacy migrations dir | Directory exists | Leave untouched/deprecated; no files added |
| D23 ownership status | No recipe APIs/error mapping | Deferred |
| P3 API base/error envelope/pagination | Gateway routing/error-handling foundation | Keep final public contract/error shape provisional; do not cement as approved; health/stub tests only |
| P4–P9, P11, P13–P15 | Auth/recipe/favorites/soft-delete/internal-key behaviors | Not implemented in Foundation |
| D13 fonts | Self-hosted fonts requested in this planning task though not in earlier approved record | Include self-hosted OFL fonts as planned; confirm in approval checklist |

If a Foundation task would require finalizing any of these decisions, stop that task and obtain approval rather than guessing.

---

## 14. Explicit Approval Checklist for Project Owner

Please review and approve/confirm:

- [ ] Approve this Foundation execution plan and the sequence in §4.
- [ ] Approve D1 application: Nginx gateway config under `infrastructure/nginx/`, no Spring Cloud Gateway/Java gateway module.
- [ ] Approve D2 approach: verify and pin exact compatible versions at implementation start; record in `docs/foundation/toolchain.md`.
- [ ] Confirm local toolchain installation (Maven, npm, Nginx) and PostgreSQL 18.7 compatibility verification (or install a supported major if needed).
- [ ] Confirm self-hosted Fraunces/Inter OFL fonts in Foundation (D13 not in earlier approved record; requested in this plan task).
- [ ] Confirm D12 derived state patterns may be created in Foundation (loading/error/empty/not-found/error boundary).
- [ ] Confirm D18 local PostgreSQL test approach with separate test databases/roles; no Docker/Testcontainers/MSW/Playwright/contract tooling.
- [ ] Confirm D19 handling: Git already initialized; complete `.gitignore` before foundation commits; do not rewrite existing history unless requested.
- [ ] Confirm `database/migrations/` remains untouched (D20 open).
- [ ] Confirm P3 remains open: gateway routing mechanics/error handling are provisional; final API base/error envelope/pagination not finalized in Foundation.
- [ ] Confirm D14 footer contact content uses non-functional/placeholder configurable content until real values are approved.
- [ ] Confirm Foundation stops after completion report; no Authentication Phase work begins without separate approval.

**Approval statement:** ______________________________________________  
**Date:** ___________________________________________________________

---

## 15. Estimated Task Complexity

| Task | Complexity |
|---|---|
| Step 0 — Pre-flight verification | Small |
| Step 1 — Repository hygiene/Git baseline | Small |
| Step 2 — Toolchain/version verification | Medium |
| Step 3 — Backend skeletons | Large |
| Step 4 — PostgreSQL foundation | Medium |
| Step 5 — Nginx gateway foundation + ADR | Medium |
| Step 6 — Frontend foundation | Large |
| Step 7 — Testing foundation | Medium |
| Step 8 — Documentation and commit | Medium |
| Step 9 — Completion report | Small |

No time estimates are provided; complexity reflects breadth, coordination, and verification effort.
