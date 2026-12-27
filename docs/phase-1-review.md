# RecipeHub — Phase 1 Review: Technical Design and Implementation Readiness

> **Historical snapshot:** This Phase 1 document records the design state at its original date; its content was later updated during Foundation and it is not maintained as implementation progresses. Later Foundation decisions, tool versions, and code/config supersede outdated details here; see `README.md`, `docs/foundation/toolchain.md`, and the repository.

**Document status:** Phase 1 summary for approval
**Date:** 2026-12-26
**Scope:** Documentation and technical planning only. No application code, projects, dependencies, databases, schemas, migrations, Docker/CI files, or design changes were made.

---

## 1. What Was Produced

All requested Phase 1 deliverables were created:

| # | Deliverable | Purpose |
|---|---|---|
| 1 | `docs/phase-1/system-architecture.md` | Overall architecture, components, gateway, data ownership, auth/authorization flows, routing, error handling |
| 2 | `docs/phase-1/microservices-design.md` | Per-service responsibilities, modules, package structure, functional design, endpoints, validation, security |
| 3 | `docs/phase-1/authentication-design.md` | JWT/refresh lifecycle, cookies, CSRF/CORS, passwords, roles, ownership, cross-service validation |
| 4 | `docs/phase-1/database-design.md` | Three separate databases: tables, columns, constraints, indexes, relationships, Flyway strategy |
| 5 | `docs/phase-1/api-contracts.md` | Conventions and full MVP endpoint contracts with request/response/status/error/validation rules |
| 6 | `docs/phase-1/frontend-architecture.md` | React structure, routes (7 design routes + derived), components, tokens, auth/API client, forms, states, responsive |
| 7 | `docs/phase-1/service-communication.md` | Frontend→gateway, gateway routing, auth propagation, internal REST calls, timeouts, failure/consistency |
| 8 | `docs/phase-1/testing-architecture.md` | Tests per layer/service, tools, migration/contract/security/frontend/E2E strategy |
| 9 | `docs/phase-1/project-structure.md` | Target repository tree, per-service structure, migrations ownership, legacy folder handling |
| 10 | `docs/phase-1/technical-decisions.md` | Confirmed/proposed/open decisions with options, recommendations, reasoning, blocking status; risks; missing requirements |
| 11 | `docs/phase-1-review.md` | This summary and readiness assessment |

Existing files (`AGENTS.md`, `plan.md`, `docs/phase-0-review.md`, `design/RecipeHub redesign.html`, `design/README.md`) were reviewed read-only and **not modified**.

---

## 2. Summary of Key Findings and Design

### 2.1 Architecture
- **React SPA → API Gateway → 3 business services**, plus one PostgreSQL instance hosting 3 separate databases.
- **Services:** auth-service (auth + user), recipe-service (recipes/categories/discovery/home), interaction-service (favorites).
- **API Gateway:** Nginx selected (approved D1); responsibilities limited to reverse-proxy routing, CORS, request IDs, `/internal/**` blocking, and edge error shaping. Edge JWT validation remains subject to a documented and tested approach before authentication implementation; every backend service independently validates access JWTs. Spring Cloud Gateway is not used.
- No notification, reporting/moderation, or payment services created; no message broker, no Redis. Justified by lack of approved requirements/design and to avoid speculative services.

### 2.2 Authentication / Authorization
- Phase 0 recommendation validated: **RS256 access JWT 15 minutes + opaque rotating refresh token 7 days**, refresh cookie `HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth`, SHA-256 hashed token storage, reuse detection revokes family. Proposed absolute family cap 30 days.
- Login/logout/refresh/register/logout-all + profile + change-password endpoints designed.
- Password hashing: BCrypt strength 12; 8–72 byte password policy.
- Every service validates JWTs independently; ownership enforced in service layer (`author_id` / `user_id` from token); drafts visible only to owner (404 otherwise).
- Google login omitted (confirmed); password reset/email verification deferred (no email provider).

### 2.3 Databases
- `auth_db`: `users`, `user_roles`, `refresh_tokens`.
- `recipe_db`: `categories`, `recipes`, `recipe_ingredients`, `recipe_steps` (structured quantity/unit/item for scaling; soft delete; denormalized `favorite_count`, featured fields).
- `interaction_db`: `favorites` with composite PK `(user_id, recipe_id)`.
- **No cross-database foreign keys**; cross-service IDs are opaque UUIDs. Each service owns its Flyway migrations. No SQL executed.

### 2.4 API
- Base `/api/v1`; consistent error envelope and pagination; full MVP contracts for auth/user, recipes/categories/home, favorites.
- Internal endpoints for author batch lookup, recipe summaries/visibility, favorite-count delta.
- Canonical errors: 400 validation, 401 auth, 403 authorization/CSRF, 404 not-found/visibility, 409 duplicate email, 503 dependency unavailable, 504 gateway timeout.

### 2.5 Frontend
- Vite + React + TypeScript strict; feature-based structure.
- 7 design routes mapped: `/`, `/recipes`, `/recipes/:id`, `/login`, `/register`, `/dashboard`, `/recipes/new`; header/footer previews become `SiteHeader`/`SiteFooter`. Derived: `/recipes/:id/edit`, `/dashboard/saved`, `/dashboard/profile`, `/dashboard/profile/edit`, 404.
- In-memory access token, silent refresh on load/single-flight refresh on 401, no token in localStorage.
- Design gaps documented: Google button removed, no unit field (proposed addition), no cook's tip field (proposed addition), no loading/empty/error/profile/saved designs (proposed derived patterns).

### 2.6 Communication / Testing
- Synchronous REST only; explicit timeouts; author fallback; favorite validation failure → 503; favorite-count best effort; no distributed transactions/broker.
- Testing strategy covers unit, integration, repository, API, security, migration, contract, frontend component, and E2E; local PostgreSQL for early phases (Docker/Testcontainers later).

---

## 3. Consistency Verification

Verified across documents before completion:

- [x] **Service responsibilities** are clearly separated and do not overlap (system architecture, microservices design, communication, structure).
- [x] **Database ownership** matches confirmed names (`auth_db`, `recipe_db`, `interaction_db`) everywhere.
- [x] **No cross-database foreign keys** proposed; cross-service references are opaque UUIDs.
- [x] **Authentication** uses the same token lifetimes, cookie attributes, algorithm, claims, rotation, and hashing across auth design, architecture, microservices, API, and frontend.
- [x] **Authorization** consistently derives `user_id`/`author_id` from JWT, hides drafts, and maps ownership errors.
- [x] **API routes** match gateway routing table, microservice summaries, and frontend API/data needs.
- [x] **Frontend routes** match the seven design pages and two shared previews; derived routes clearly labeled.
- [x] **Database columns/types** align with entity/validation rules (ingredient quantity/unit, statuses, ranges).
- [x] **Internal endpoints** match across microservices design, API contracts, and service communication.
- [x] **Deferred features** (likes, comments, ratings, reports, notifications, premium, email flows, admin) are consistently excluded from MVP.
- [x] **No implementation artifacts** created; only documentation under `docs/phase-1/` plus this review.

---

## 4. Decisions Requiring Approval

Full detail (options, recommendation, reasoning, blocking status) is in `docs/phase-1/technical-decisions.md` §4. Summary:

### Required before foundation implementation
| ID | Decision | Recommendation |
|---|---|---|
| D1 | API Gateway (approved) | Nginx; Spring Cloud Gateway excluded |
| D2 | Exact version pinning | Spring Boot 4.2.1 approved; verify/pin remaining compatible stable versions at foundation start |
| D13 | Fonts hosting | Self-host OFL woff2 |
| D18 | Early test DB & test tools | Local PostgreSQL; approve MSW/Playwright/contract tool later |
| D19 | Git initialization | Git is already initialized |
| D12 | Derived design states/screens | Approved; derive from design system |

### Required before authentication phase
- Auth package (P1, P2, P10, P12), D10 refresh family cap, D11 profile fields/screens, D21 CSRF/throttling approach, D22 duplicate-email trade-off, confirm D17 deferral of email flows.

### Required before recipe phase
- D3 internal API auth (API key header), D4 image URL-only, D5 unit field + scaling rounding, D6 fixed categories + "Quick & easy" shortcut, D9 soft delete, D12 derived states, D15 cook's tip field + share behavior, D23 ownership status.

### Required before discovery/favorites phase
- D7 home curation source (seeded featured + favorite_count), D8 filter/search/sort semantics and page size, D3 internal auth, contract-testing tool if adopted.

### Non-blocking / later
- D10, D14 footer content, D16 optional features/admin bootstrap, D17 email flows, D20 legacy `database/migrations` folder, D21 hardening extras, D22, D23.

---

## 5. Implementation-Readiness Assessment

**Overall: conditionally ready to begin implementation after approval.**

| Area | Readiness | Notes |
|---|---|---|
| Architecture (services, gateway, boundaries) | Ready | Confirmed 3-service design; Nginx gateway approved (D1) |
| Authentication design | Ready | Validated config; awaits package approval and Phase 2 |
| Database design | Ready | Logical design complete; no blocking schema ambiguity except D5/D6/D9 confirmations |
| API contracts | Ready | Complete for MVP; confirm minor decisions (D22/D23) |
| Frontend architecture | Ready with design-gap decisions | Routes/components/tokens defined; missing states/screens and font hosting need approval |
| Service communication | Ready | Internal auth decision (D3) needed before cross-service implementation |
| Testing strategy | Ready | Local PostgreSQL and later tool approvals needed |
| Project structure | Ready | No application projects created yet; Git is already initialized |

**Verdict:** Phase 1 design is complete and internally consistent. Implementation of the foundation phase (as defined in `plan.md`, including backend/frontend skeletons, database connectivity, health checks, baseline tests) can start once the remaining required decisions in §4 are approved — including **D2 versions (Spring Boot 4.2.1 approved)**, **D13 fonts**, and **D18 testing DB**. **D1 Nginx gateway**, **D12 derived states**, and **D19 Git initialization (already initialized)** are approved. Recipe and authentication phases have additional feature decisions listed in §4.

**MVP scope confirmed by this design:** registration/login/logout/refresh, profile read/update/password change, recipe CRUD with draft/publish, categories (seeded), discovery/search/filter/sort/pagination, home lists, favorites. Everything else is deferred until explicitly approved.

---

## 6. Constraints Respected

- No React app, Spring Boot projects, dependencies, databases, schemas/tables, migrations, API implementations, auth code, Dockerfiles, Compose, CI/CD, or deployment artifacts were created.
- `design/RecipeHub redesign.html` was not modified.
- `plan.md` and `AGENTS.md` were not modified.
- No secrets were created or documented (only placeholders/descriptions).
- Phase 2 has not been started.

**Next step:** Review and approve this Phase 1 design and the decisions in `technical-decisions.md` §4. Wait for explicit approval before beginning any implementation phase.
