# RecipeHub

RecipeHub is a recipe-sharing platform built as a React + TypeScript frontend, a
set of independent Spring Boot services, a local PostgreSQL database per service,
and an Nginx API Gateway.

The app includes registration, login, recipe discovery and publishing, and
favorites. Run the stack with Docker Compose or use the host development setup.

## Repository layout

```text
backend/                 Maven parent + auth-service, recipe-service, interaction-service
frontend/                React + TypeScript + Vite SPA foundation
infrastructure/nginx/    Local Nginx API Gateway config, snippets, and smoke tests
database/                Local PostgreSQL setup SQL; legacy migrations/ is unused and empty
design/                  Frontend design source of truth
docs/                    Planning, architecture decisions, and foundation notes
scripts/verify.sh        End-to-end foundation verification
```

Service responsibilities and ports:

| Service | Port | Database | Notes |
|---|---|---|---|
| `auth-service` | `8081` | `auth_db` | Auth endpoints, JWKS, local bearer JWT validation |
| `recipe-service` | `8082` | `recipe_db` | Recipe discovery, publishing, and local bearer JWT validation |
| `interaction-service` | `8083` | `interaction_db` | Favorites and local bearer JWT validation |
| Nginx gateway | `8080` | — | Proxies `/api/v1/**`, serves `/healthz` |
| Frontend (Vite) | `5173` | — | Proxies `/api` to the gateway |

## Run locally with Docker Compose

Install Docker with Compose v2 and BuildKit. The setup and end-to-end scripts
also need Bash, OpenSSL, Python 3, and curl.

```bash
./scripts/docker-setup.sh
docker compose --env-file .env.docker up --build --wait
```

Open [RecipeHub](http://localhost:5173). The frontend sends `/api/` requests
through the gateway, which is also available at `http://127.0.0.1:8080`.
Both published ports bind to loopback. Compose sets `SERVER_ADDRESS=0.0.0.0`
on the three backend containers. PostgreSQL and the backends communicate over
the internal Compose network.

Setup creates the ignored `.env.docker` and `.env.docker.example` from
`infrastructure/docker/environment.example`. Both files contain HTTP settings.
`RECIPEHUB_DOCKER_ORIGIN` configures the frontend origin accepted by the gateway
and auth-service. Compose defaults `AUTH_REFRESH_COOKIE_SECURE` to `false` for
local HTTP. The application default is `true`.

Setup stores random credentials and JWT keys in the ignored, mode-0700
`.recipehub-docker/` directory. Compose mounts the private key read-only into
auth-service and mounts the public JWKS into all three backend services.
PostgreSQL initializes its service databases and roles using
`database/setup-local-postgresql.sql` on the first start of its named volume.
Keep the generated credentials with that volume. Rerunning setup preserves
existing settings and credentials.

```bash
docker compose --env-file .env.docker down
./scripts/docker-e2e.sh
```

The Docker end-to-end test needs ports 5173 and 8080–8083 free. It builds the
stack, runs the local end-to-end HTTP flow through the containerized gateway,
checks routing parity and frontend proxying, then removes its test containers,
network, database volume, and test image tags. Stop Compose and free ports 8080–8083 before
running the host verification and end-to-end scripts.

## Prerequisites

Versions below are the local/approved foundation toolchain (see
`docs/foundation/toolchain.md` and the pinned backend/frontend manifests).

| Tool | Version | Notes |
|---|---|---|
| Git | any current version | Repository is already initialized |
| Java | OpenJDK 21 (`21.0.13.1` verified) | Java 21 LTS |
| Maven | `3.9.12` via Maven Wrapper | Use `backend/./mvnw`; global Maven is not required |
| Node.js | `22.24.0` | Pinned by `.nvmrc`; use `nvm use` when nvm is available |
| npm | `10.9.9` | Bundled with the pinned Node.js version |
| PostgreSQL | `18.7` | Local server plus `psql` client |
| Nginx | `1.28.3` (Open Source) | Run from `infrastructure/nginx/` as a normal user |
| Python 3 + `curl` | any current version | Required by the Nginx gateway smoke tests |

If `npm` is not on your `PATH`, load nvm and select the pinned Node version
before running frontend commands:

```bash
nvm use
node -v   # v22.24.0
npm -v    # 10.9.9
```

## Environment configuration

Copy the root example file and replace every placeholder with local values:

```bash
cp .env.example .env
```

`.env` is gitignored and must never be committed. The root `.env` defines:

- `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD`
- `AUTH_TEST_DB_URL`, `AUTH_TEST_DB_USERNAME`, `AUTH_TEST_DB_PASSWORD`
- `AUTH_JWT_PRIVATE_KEY_PATH`, `AUTH_JWT_PUBLIC_JWKS_PATH`
- `AUTH_ALLOWED_ORIGINS`
- `AUTH_THROTTLE_HMAC_SECRET`
- `RECIPE_DB_URL`, `RECIPE_DB_USERNAME`, `RECIPE_DB_PASSWORD`
- `RECIPE_TEST_DB_URL`, `RECIPE_TEST_DB_USERNAME`, `RECIPE_TEST_DB_PASSWORD`
- `RECIPE_JWT_PUBLIC_JWKS_PATH`
- `INTERACTION_DB_URL`, `INTERACTION_DB_USERNAME`, `INTERACTION_DB_PASSWORD`
- `INTERACTION_TEST_DB_URL`, `INTERACTION_TEST_DB_USERNAME`, `INTERACTION_TEST_DB_PASSWORD`
- `INTERACTION_JWT_PUBLIC_JWKS_PATH`

Development URLs point at `*_db`; test URLs must point at `*_db_test`. The
services read these variables from the process environment. To load them into
your current shell without printing them:

```bash
set -a
. ./.env
set +a
```

`scripts/verify.sh` loads the root `.env` automatically and fails if it is
missing.

The frontend has its own optional `.env` (copy `frontend/.env.example`), with
the placeholder `VITE_API_BASE_URL=/api/v1`. Vite loads variables prefixed with
`VITE_`.

## Local PostgreSQL setup

The local PostgreSQL server must be running and you must be able to connect as
a role that can create roles and databases (for example the `postgres`
superuser). From the repository root, load `.env` and run
`database/setup-local-postgresql.sql` with the passwords piped through `psql`
stdin via `printf` from those environment variables — never typed literals,
never as `psql -v` / `sudo` command-line arguments, and never stored in a
tracked file:

```bash
set -a
. ./.env
set +a

{
  printf "\\set auth_password '%s'\n" "$AUTH_DB_PASSWORD"
  printf "\\set recipe_password '%s'\n" "$RECIPE_DB_PASSWORD"
  printf "\\set interaction_password '%s'\n" "$INTERACTION_DB_PASSWORD"
  cat database/setup-local-postgresql.sql
} | sudo -u postgres psql -d postgres
```

If your local setup connects as a PostgreSQL superuser without `sudo`, omit
`sudo -u postgres` and use `psql -d postgres`.

The script creates (or updates) least-privilege login roles
`recipehub_auth`, `recipehub_recipe`, and `recipehub_interaction`, plus the
development databases `auth_db`, `recipe_db`, `interaction_db` and test
databases `auth_db_test`, `recipe_db_test`, `interaction_db_test`. Each role
owns only its service's databases, `PUBLIC` connect is revoked, and only the
owning role is granted `CONNECT` on its databases. The `*_db_test` databases
keep the smoke-test tables isolated from development data. See
`database/documentation/local-postgresql.md` for the full setup guide.

The legacy `database/migrations/` directory is empty and unused. Per-service
Flyway migration locations are under each service's
`src/main/resources/db/migration/` (empty in Foundation). Test-only Flyway
fixtures live under each service's `src/test/resources/db/test-migration/`.

## Backend services

Load the root `.env` first (see above), then from `backend/`:

```bash
# Run all backend unit/context/health and PostgreSQL Flyway smoke tests
./mvnw test

# Start each service independently
./mvnw -pl auth-service spring-boot:run
./mvnw -pl recipe-service spring-boot:run
./mvnw -pl interaction-service spring-boot:run
```

Each service binds to `127.0.0.1` on its port and exposes
`/actuator/health` (e.g. `http://127.0.0.1:8081/actuator/health`).

All three services are stateless and deny requests by default. Only health and
local API documentation are public without a token. `recipe-service` and
`interaction-service` validate bearer access tokens locally from their
configured public JWKS file with the same RS256, `kid`, `exp`, issuer,
audience, UUID subject, and roles rules as `auth-service`; they never read the
private signing key and do not call `auth-service` at startup or per request.
Bearer APIs do not use auth-service's Origin/CSRF filter. Test-only protected
endpoints under `/test/security/**` exist only in test sources, not in running
services.

### Auth-service JWT keys for local development

`auth-service` loads a current RSA private key and a public-only JWKS from
absolute paths outside tracked source. Automated tests generate ephemeral keys
and do not need these files. For local `auth-service` startup, generate
gitignored development keys from the repository root:

```bash
./scripts/generate-auth-keys.sh
export AUTH_JWT_PRIVATE_KEY_PATH="$PWD/secrets/auth/private-key.pem"
export AUTH_JWT_PUBLIC_JWKS_PATH="$PWD/secrets/auth/public-jwks.json"
```

The script never prints private key material. `secrets/auth/` is ignored by
git and must not be committed. The `AUTH_JWT_PRIVATE_KEY_PATH` and
`AUTH_JWT_PUBLIC_JWKS_PATH` values must be absolute paths; the script prints
absolute paths you can use. Use `--rotate` to generate a new signing key while
preserving previous public keys in the JWKS during the transition; remove
retired public keys from the JWKS after the access-token lifetime and clock
skew have elapsed. `.env.example` lists the path variables only.

`recipe-service` and `interaction-service` receive only the public JWKS path
(`RECIPE_JWT_PUBLIC_JWKS_PATH` and `INTERACTION_JWT_PUBLIC_JWKS_PATH`). Do not
provide either service with a private-key path. Their issuer, audience, and
clock skew default to the values used by `auth-service` (`recipehub-auth`,
`recipehub-api`, `60s`) and can be overridden with
`RECIPE_JWT_ISSUER`/`RECIPE_JWT_AUDIENCE`/`RECIPE_JWT_CLOCK_SKEW` and the
corresponding `INTERACTION_JWT_*` variables.

State-changing `auth-service` requests require an exact allowed `Origin`. The
default local allowed origin is `http://localhost:5173`; override it with
`AUTH_ALLOWED_ORIGINS` (comma-separated) when the frontend origin differs.

Login throttling stores only HMAC-SHA-256 bucket identifiers, never raw emails
or IP addresses. `AUTH_THROTTLE_HMAC_SECRET` is a separate required secret for
`auth-service` startup; use a randomly generated value distinct from database
passwords and JWT keys. Automated tests generate an ephemeral test secret.

## Nginx API Gateway

From `infrastructure/nginx/`, validate and run Nginx as a normal user:

```bash
cd infrastructure/nginx
nginx -t -p "$PWD/" -c nginx.conf
nginx -p "$PWD/" -c nginx.conf
# Stop later with:
nginx -p "$PWD/" -c nginx.conf -s quit
```

The gateway listens on `127.0.0.1:8080` and proxies:

| Path prefix | Upstream |
|---|---|
| `/api/v1/auth/`, `/api/v1/users/`, `/.well-known/` | `auth-service` `127.0.0.1:8081` |
| `/api/v1/home`, `/api/v1/categories`, `/api/v1/recipes/**` | `recipe-service` `127.0.0.1:8082` |
| `/api/v1/favorites/**` | `interaction-service` `127.0.0.1:8083` |

`/healthz` is served by Nginx. `/internal/**`, `/actuator/**`, API documentation
paths (`/v3/api-docs/**`, `/swagger-ui/**`), unknown paths, and deferred routes return a
gateway 404. CORS allows the local frontend origin
`http://localhost:5173`. Nginx does not validate JWTs; each backend service
validates access tokens locally. See `infrastructure/nginx/README.md` for
details.

Gateway smoke tests (ports `8080`–`8083` must be free):

```bash
cd infrastructure/nginx
./tests/smoke.sh
```

## Frontend

Using Node.js `22.24.0` / npm `10.9.9` (see Prerequisites), from `frontend/`:

```bash
npm ci
npm run dev      # http://localhost:5173, proxies /api to 127.0.0.1:8080
```

Checks:

```bash
npm run lint
npm run typecheck
npm test
npm run build
```

The Foundation frontend contains design tokens, self-hosted Fraunces/Inter
fonts with OFL license notes, layout/header/footer shells, routing placeholders,
and the not-found page. No authentication or business pages are implemented.

### Formatting convention

Formatting is configured in `.editorconfig` at the repository root and requires
no formatter dependency:

- UTF-8, LF line endings, final newline, and no trailing whitespace (except
  Markdown, where trailing spaces can be meaningful).
- 2-space indentation for JS/TS, JSON, CSS, HTML, YAML, and Markdown.
- 4-space indentation for Java and XML.
- ESLint (`npm run lint`) is the automated lint check for the frontend.

## Verification

See the [local CI validation guide](docs/ci-cd/validation.md) for the lint, code quality, and security gates.

From the repository root, with `.env` configured and local PostgreSQL prepared:

```bash
./scripts/verify.sh
```

The script loads `.env`, activates `.nvmrc` through nvm when available, and
runs:

1. Backend Maven tests (`backend/./mvnw test`), including real PostgreSQL
   connectivity and Flyway smoke tests against `*_db_test` databases.
2. Frontend lint, typecheck, tests, and production build.
3. Nginx gateway smoke tests (`infrastructure/nginx/tests/smoke.sh`).

Ports `8080`–`8083` must be free while the gateway tests run.
