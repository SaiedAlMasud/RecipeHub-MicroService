# RecipeHub CI Foundation discovery report

## Repository and phase status

The application provides authentication, recipe discovery and publishing, and favorites through three Spring Boot services, a React SPA and an Nginx gateway. [AGENTS.md](../../AGENTS.md) and [plan.md](../../plan.md) require explicit authorization before implementation and treat deployment as a later phase. [README.md](../../README.md) describes the host and Compose entry points. The approved [Docker plan](../docker/docker-plan.md) and [Docker decision register](../docker/decision-register.md) apply to local builds and tests.

Discovery inspected branch/ref metadata, the commit history, tracked workflow/configuration paths, all four backend POMs, the Maven Wrapper, frontend manifest and lockfile, lint/TypeScript/Vite/Vitest configuration, both Dockerfiles and ignore files, Compose, both Nginx configurations and shared snippets, PostgreSQL initialization, test fixtures and suites, host scripts, and Docker setup/E2E. Historical Foundation and architecture documents were cross-checked against current code and the [recipe verification report](../recipe/recipe-phase-report.md).

| Item | Verified state |
|---|---|
| Git | Local `main` at `17f29f5`, seven commits ahead of cached `origin/main` at `3f3ecf2`. Cached `origin/HEAD` points to `origin/main`. No local or cached remote `master` at discovery. The configured GitHub remote is `SaiedAlMasud/RecipeHub-MicroService`. |
| Remote visibility and refs | Live state unavailable during discovery. Public GitHub Free and default `master` are approved targets. Live refs, actual visibility, account storage and existing repository rules require owner preflight. |
| Docker readiness | The two Dockerfiles, context exclusions, six-service Compose stack, role bootstrap, setup and E2E satisfy the approved local design. Read-only Compose validation and routing parity passed. The previous Docker phase recorded a passing stack and cleanup. The existing E2E entry point builds its images. |
| Host readiness | Prior logs show passing host Maven, frontend, gateway and HTTP checks with disposable exported credentials and environment loading bypassed. The host scripts normally source `.env`. No existing private configuration was opened or sourced in this planning phase. |
| CI readiness | No tracked GitHub Actions workflows or Dependabot configuration. No configured coverage collection, Java style/static-analysis rules, or CI security scanners. This planning phase adds four documents. |

## Tech stack and inventory

| Layer | Verified versions and behavior | Evidence |
|---|---|---|
| Backend | Java 21, locally verified OpenJDK 21.0.13.1, Spring Boot 4.2.1, Spring Security 7.2.1, Flyway 12.11.0 and PostgreSQL JDBC 42.7.15. Maven Wrapper 3.4.0 selects Maven 3.9.12. Parent POM passes a Mockito agent to Surefire. | [Backend POM](../../backend/pom.xml), three service POMs, [wrapper properties](../../backend/.mvn/wrapper/maven-wrapper.properties), [toolchain](../foundation/toolchain.md) |
| Frontend | Node 22.24.0 and documented npm 10.9.9. React 19.3.1, React Router 7.18.8, TypeScript 6.0.3, Vite 8.4.6, Tailwind 4.3.5, ESLint 10.17.0, Vitest 5.1.2, React Testing Library 16.3.2 and jsdom 31.3.0. Lockfile committed. Strict TypeScript and ESLint exist. The current Fast Refresh warning in `AuthContext.tsx` is non-blocking. | [Frontend manifest](../../frontend/package.json), [lockfile](../../frontend/package-lock.json), [Vite config](../../frontend/vite.config.ts), [ESLint config](../../frontend/eslint.config.js) |
| Database and gateway | PostgreSQL 18 digest-pinned in Compose. Local PostgreSQL 18.7 and local Nginx 1.28.3 are documented. Docker frontend and gateway use a digest-pinned Nginx 1.29 Alpine image, observed as Nginx 1.29.8 in the prior run. | [Compose](../../docker-compose.yml), [toolchain](../foundation/toolchain.md), [gateway ADR](../architecture/adr-0001-nginx-gateway.md) |
| Docker build | `auth-service:8081`, `recipe-service:8082` and `interaction-service:8083` use `backend/Dockerfile` with `SERVICE` and `SERVICE_PORT`. Maven dependency resolution precedes sources. The build skips tests and copies extracted Spring Boot runtime layers with `COPY --link`. Frontend builds from repository root with `npm ci`, then serves assets through Nginx. Existing Maven/npm BuildKit mounts benefit repeat builds on the same builder. Compose pulls PostgreSQL and gateway directly. | [Backend Dockerfile](../../backend/Dockerfile), [frontend Dockerfile](../../frontend/Dockerfile), [root Docker exclusions](../../.dockerignore), [backend Docker exclusions](../../backend/.dockerignore) |

### Recorded tests and gaps

| Layer | Recorded evidence | CI gap |
|---|---|---|
| Auth | 133 tests. JWT loading/validation, JWKS, internal user lookup, registration, logging and throttling, login, refresh/replay, logout, profile/password, schema and Flyway. | JUnit/Surefire unit and integration tests currently share a run. |
| Recipe | 52 tests. JWT and internal header validation, author client, seeded browse/categories, draft visibility and ownership, internal summaries and schema. | Gateway E2E publishes directly after draft creation. It needs the proposed second-account assertions. |
| Interaction | 44 tests. JWT validation, favorite lifecycle and dependency failure handling, schema and migration tests. The interaction Flyway smoke test uses its own schema at HEAD. | Keep database cleanup isolated from cached Spring contexts. Preserve serial execution against each database. |
| Frontend | 105 tests across nine files. Vitest/RTL covers rendering, auth state, routing, API client behavior and recipe/favorite views. | JUnit XML and V8 coverage are CI additions. No browser E2E is planned. |
| Gateway and E2E | Host Nginx smoke uses stub upstreams to verify routing, errors and boundary controls. Docker parity compares local/Docker routing. Docker E2E uses real HTTP through the stack and checks auth, publish, discover, favorite, logout, gateway blocking, SPA fallback and frontend proxy. | Opt-in prebuilt execution and runtime image attestation checks are needed. The existing E2E startup always builds. |

The backend suite baseline is **229 tests**, with no recorded coverage percentage. Real PostgreSQL is required for integration tests. The existing bootstrap creates separate app and test DBs for three least-privilege service roles and revokes cross-service/public connect. Auth has three production migrations, recipe V1 creates `pg_trgm` and seeds categories, and interaction V1 creates favorites. See [database bootstrap](../../database/setup-local-postgresql.sql), [local database setup](../../database/documentation/local-postgresql.md), [host verification](../../scripts/verify.sh), [HTTP flow](../../scripts/e2e.sh), and [Docker E2E](../../scripts/docker-e2e.sh).

## Security baseline and configuration names

- Services validate signed JWTs independently. Auth owns the signing key and mounts it read-only in Compose. Each service receives public JWKS. Auth applies refresh rotation, cookie/Origin/CSRF checks, and login throttling. Services protect internal calls with `INTERNAL_API_KEY`. Nginx blocks internal, actuator and API docs routes, strips client-supplied internal credentials, and applies CORS, headers and request ID handling. Only loopback frontend/gateway ports are exposed in Compose. The application defaults to secure cookies, with disposable HTTP test overrides. [Auth security matrix](../authentication/security-matrix.md) · [Docker Compose](../../docker-compose.yml)
- CI integration needs `AUTH_TEST_DB_{URL,USERNAME,PASSWORD}`, `RECIPE_TEST_DB_{URL,USERNAME,PASSWORD}`, and `INTERACTION_TEST_DB_{URL,USERNAME,PASSWORD}`. Shell brace notation denotes three names for each prefix. PostgreSQL bootstrap uses `AUTH_DB_PASSWORD`, `RECIPE_DB_PASSWORD`, `INTERACTION_DB_PASSWORD` and `POSTGRES_PASSWORD_FILE` or equivalent private admin setup. Test fixtures provide test JWT material and the test profile's internal API key. A host-wide `INTERNAL_API_KEY` override can break key-specific integration assertions.
- Compose runtime configuration uses `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `RECIPE_DB_URL`, `RECIPE_DB_USERNAME`, `INTERACTION_DB_URL`, `INTERACTION_DB_USERNAME`, config-tree credentials, `AUTH_JWT_PRIVATE_KEY_PATH`, `AUTH_JWT_PUBLIC_JWKS_PATH`, `RECIPE_JWT_PUBLIC_JWKS_PATH`, `INTERACTION_JWT_PUBLIC_JWKS_PATH`, `RECIPE_AUTH_SERVICE_URL`, `INTERACTION_RECIPE_SERVICE_URL`, `AUTH_ALLOWED_ORIGINS`, `AUTH_REFRESH_COOKIE_SECURE`, `RECIPEHUB_DOCKER_ORIGIN`, `RECIPEHUB_DOCKER_STATE`, `SERVER_ADDRESS`, and `SPRING_CONFIG_IMPORT`. JWT issuer and audience overrides exist for each service. `VITE_API_BASE_URL` is the frontend override. The approved CI uses disposable generated values with no repository secrets.
- Existing exclusions and key generation support CI, but the host verification markers are not a historical scanner. The full Gitleaks prepublication gate is future owner-authorized work. Maven Wrapper currently has no checked-in distribution checksum, the backend base image defaults are version tags, and both Dockerfiles currently request a floating Dockerfile frontend channel. The CI plan pins these inputs through verified downloads and BuildKit configuration.

## Risks and verification still required

| Risk or dependency | Planned resolution |
|---|---|
| Actual GitHub default branch, visibility and quota unverified | Verify remotely only in the authorized rollout. Audit the full history and intended Git refs before public access. Preserve all local-only commits and retain `main`. |
| Baseline security findings and scanner coverage unknown | Validate tool release provenance, confirm effective Maven and npm inventories, inspect all six runtime images with fresh databases, and remediate high/critical findings before rollout. Use only individually approved policy exceptions. |
| Partition/coverage correctness and reproducible class identity | Capture unfiltered JUnit identities in a fresh environment, compare disjoint partitions and verify class hashes across jobs before merging JaCoCo execution data. |
| Remote pipeline and image archive sizing | GitHub-hosted runs and download/reload evidence are pending implementation. Local clean Compose build was 158.722 s and Maven tests took about 71 s. Neither identifies hosted runtime, archive bytes, disk high-water mark or monthly storage. |
| Frontend proxy tests and Nginx configuration coverage | Preserve the existing Nginx route smoke and Compose parity checks. Validate the prebuilt model and exercise the two-user HTTP flow using the final images. |

The approved choices are in the [decision register](decision-register.md). The [pipeline architecture](pipeline-architecture.md) defines the design and the [implementation plan](ci-cd-plan.md) establishes the gates for validating it.
