# RecipeHub — Phase 1: Project Folder Structure

**Status:** Phase 1 design deliverable — awaiting approval
**Date:** 2026-12-26
**Scope:** Proposed repository layout only. No application projects, modules, or folders beyond `docs/phase-1/` were created in this phase.

Related: `system-architecture.md`, `microservices-design.md`, `frontend-architecture.md`, `database-design.md`.

---

## 1. Design Goals

- Keep each responsibility in a clearly separated location:
  - frontend application,
  - API Gateway,
  - Auth & User Service,
  - Recipe Service,
  - Interaction Service,
  - documentation,
  - per-service database migrations,
  - design references,
  - future infrastructure (Docker, CI/CD).
- Backend services are independent Maven modules under one aggregator build for developer convenience while remaining independently buildable/runnable.
- Each service's Flyway migrations live inside that service.
- No shared database migration folder, no shared application code module (initially).
- Existing design references and approved planning docs stay untouched.

---

## 2. Target Repository Tree

```text
RecipeHub/
├── AGENTS.md                        # existing project instructions (unchanged)
├── plan.md                          # existing master plan (unchanged)
├── README.md                        # project overview + setup docs (to be completed in foundation phase)
├── .gitignore                       # to be completed (node, Maven, IDE, env secrets, build output)
├── .env.example                     # placeholder environment variables (added when env config exists; NO secrets)
│
├── design/                          # frontend design source of truth (existing; read-only reference)
│   ├── README.md
│   └── RecipeHub redesign.html      # never modified or imported into the app
│
├── docs/                            # project documentation
│   ├── phase-0-review.md            # existing Phase 0 record
│   ├── phase-1-review.md            # Phase 1 summary + readiness assessment
│   ├── phase-1/                     # Phase 1 design deliverables (this phase)
│   │   ├── system-architecture.md
│   │   ├── microservices-design.md
│   │   ├── authentication-design.md
│   │   ├── database-design.md
│   │   ├── api-contracts.md
│   │   ├── frontend-architecture.md
│   │   ├── service-communication.md
│   │   ├── testing-architecture.md
│   │   ├── project-structure.md
│   │   └── technical-decisions.md
│   ├── requirements/                # reserved for finalized requirements docs (future)
│   ├── architecture/                # reserved for architecture decision records (future)
│   ├── database/                    # reserved (future detailed data dictionaries if needed)
│   └── api/                         # reserved (future API convention docs / generated specs index)
│
├── frontend/                        # React + TypeScript + Vite application (created in foundation phase)
│   ├── index.html
│   ├── package.json
│   ├── package-lock.json
│   ├── tsconfig.json
│   ├── vite.config.ts
│   ├── eslint.config.js
│   ├── .env.example                 # VITE_API_BASE_URL placeholders only
│   ├── public/
│   └── src/
│       ├── main.tsx
│       ├── app/                     # router, providers, App
│       ├── components/
│       │   ├── layout/              # SiteHeader, SiteFooter, AuthLayout, PageContainer
│       │   └── ui/                  # shared design-system components
│       ├── features/
│       │   ├── auth/
│       │   ├── recipes/
│       │   ├── dashboard/
│       │   ├── favorites/
│       │   └── profile/
│       ├── lib/                     # apiClient, apiError, config, formatting
│       ├── types/
│       ├── styles/                  # Tailwind entry + design tokens + fonts
│       └── assets/
│
├── backend/                         # Java + Spring Boot multi-module Maven build
│   ├── pom.xml                      # parent/aggregator POM (dependency management, plugin config)
│   │
│   ├── api-gateway/                 # Spring Cloud Gateway (reactive) — NO database, NO business logic
│   │   ├── pom.xml
│   │   └── src/
│   │       ├── main/java/com/recipehub/gateway/
│   │       │   ├── GatewayApplication.java
│   │       │   ├── config/          # routes, CORS, security, error handling
│   │       │   └── filter/          # request ID, internal header stripping
│   │       ├── main/resources/
│   │       │   └── application.yml
│   │       └── test/java/com/recipehub/gateway/
│   │
│   ├── auth-service/                # Authentication & User Service
│   │   ├── pom.xml
│   │   └── src/
│   │       ├── main/java/com/recipehub/auth/
│   │       │   ├── AuthServiceApplication.java
│   │       │   ├── config/
│   │       │   ├── controller/
│   │       │   ├── internal/
│   │       │   ├── dto/
│   │       │   ├── entity/
│   │       │   ├── repository/
│   │       │   ├── service/
│   │       │   ├── security/
│   │       │   ├── validation/
│   │       │   └── exception/
│   │       ├── main/resources/
│   │       │   ├── application.yml
│   │       │   └── db/migration/    # Flyway migrations OWNED by auth-service
│   │       └── test/java/com/recipehub/auth/
│   │
│   ├── recipe-service/              # Recipe Service
│   │   ├── pom.xml
│   │   └── src/
│   │       ├── main/java/com/recipehub/recipe/
│   │       │   ├── RecipeServiceApplication.java
│   │       │   ├── config/
│   │       │   ├── controller/
│   │       │   ├── internal/
│   │       │   ├── client/          # AuthUserClient (internal REST)
│   │       │   ├── dto/
│   │       │   ├── entity/
│   │       │   ├── repository/
│   │       │   ├── service/
│   │       │   ├── security/
│   │       │   ├── validation/
│   │       │   └── exception/
│   │       ├── main/resources/
│   │       │   ├── application.yml
│   │       │   └── db/migration/    # Flyway migrations OWNED by recipe-service
│   │       └── test/java/com/recipehub/recipe/
│   │
│   └── interaction-service/         # Interaction Service (favorites)
│       ├── pom.xml
│       └── src/
│           ├── main/java/com/recipehub/interaction/
│           │   ├── InteractionServiceApplication.java
│           │   ├── config/
│           │   ├── controller/
│           │   ├── client/          # RecipeClient (internal REST)
│           │   ├── dto/
│           │   ├── entity/
│           │   ├── repository/
│           │   ├── service/
│           │   ├── security/
│           │   └── exception/
│           ├── main/resources/
│           │   ├── application.yml
│           │   └── db/migration/    # Flyway migrations OWNED by interaction-service
│           └── test/java/com/recipehub/interaction/
│
├── database/                        # existing placeholder directory; NOT used for migrations
│   ├── documentation/               # reserved (or deprecated; no shared SQL)
│   └── migrations/                  # DEPRECATED: do not add migrations here (see §4)
│
├── infrastructure/                  # future phases only (Docker, CI/CD, deployment)
│   ├── docker/                      # future Dockerfiles / Docker Compose (Phase 8)
│   └── scripts/                     # future local/dev scripts
│
└── .github/
    └── workflows/                   # future GitHub Actions CI/CD (Phase 8)
```

---

## 3. Directory Explanations

| Path | Responsibility | When created |
|---|---|---|
| `docs/phase-1/` | Approved design deliverables (this phase) | Now (created) |
| `docs/phase-1-review.md` | Phase 1 summary and readiness assessment | Now (created) |
| `design/` | Authoritative visual reference; never modified | Existing |
| `frontend/` | React SPA with feature-based structure | Foundation phase (after approval) |
| `backend/pom.xml` | Aggregator/parent POM; manages module list and compatible plugin/dependency versions | Foundation phase |
| `backend/api-gateway/` | Reactive edge gateway; config and filters only; no DB/Flyway | Foundation phase |
| `backend/auth-service/` | Owns `auth_db`, user/auth logic, its Flyway migrations | Foundation phase skeleton; logic in auth phase |
| `backend/recipe-service/` | Owns `recipe_db`, recipe/discovery logic, its Flyway migrations | Foundation phase skeleton; logic in recipe phases |
| `backend/interaction-service/` | Owns `interaction_db`, favorites, its Flyway migrations | Foundation phase skeleton; logic in interaction phase |
| `*/src/main/resources/db/migration/` | Per-service Flyway migrations (`V1__...sql`) | As schema work begins |
| `database/` | Legacy placeholder from initial workspace; no shared migrations | Existing; deprecated for new work |
| `infrastructure/` | Reserved for Docker/CI/deployment in later approved phases | Later |
| `.github/workflows/` | Reserved for GitHub Actions in Phase 8 | Later |

---

## 4. Handling Existing Placeholder Directories

- `frontend/`, `backend/`, `database/`, `infrastructure/`, `.github/workflows/` currently exist as empty directories; they are placeholders only.
- `database/migrations/` will **not** be used: each service owns its Flyway migrations under `src/main/resources/db/migration`. Removing the empty legacy directory is proposed for the foundation phase after approval (no files to migrate).
- `docs/requirements/`, `docs/architecture/`, `docs/database/`, `docs/api/` remain available for future documents; Phase 1 content lives in `docs/phase-1/`.
- `design/` content remains untouched.

---

## 5. Repository Initialization (Proposed, Not Done in Phase 1)

- The workspace is currently **not a Git repository**.
- Proposed for the foundation phase after approval: `git init`, complete `.gitignore` (Java/Maven, Node/Vite, IDE, build outputs, `.env*` except `.env.example`), initial commit.
- `.env.example` files contain placeholders only; real secrets are supplied via environment/external secret management.
- No generated code, build artifacts, `node_modules`, or `target/` are committed.

---

## 6. Naming Conventions

| Item | Convention |
|---|---|
| Backend Maven modules / folders | `api-gateway`, `auth-service`, `recipe-service`, `interaction-service` (kebab-case) |
| Java base packages | `com.recipehub.gateway`, `com.recipehub.auth`, `com.recipehub.recipe`, `com.recipehub.interaction` |
| Databases | `auth_db`, `recipe_db`, `interaction_db` |
| Flyway migrations | `V<version>__<lower_snake_description>.sql` |
| React components | PascalCase files (e.g. `RecipeCard.tsx`) |
| React hooks/utils | camelCase (e.g. `useAuth.ts`, `scaling.ts`) |
| Docs | kebab-case markdown under `docs/phase-1/` |

---

## 7. Not Created in Phase 1

No Maven POMs, Java sources, React/Vite files, package.json, application.yml, migrations, Dockerfiles, Compose files, CI workflows, `.env` files, databases, or git repository were created. Only the Phase 1 documentation files listed in `docs/phase-1-review.md` were added.
