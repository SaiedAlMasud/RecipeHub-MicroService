# Local PostgreSQL Setup

**Scope:** Local Foundation development and test databases for RecipeHub.
PostgreSQL is the only approved application database. No Docker or
Testcontainers setup is part of this phase.

## Databases and roles

The setup script `database/setup-local-postgresql.sql` creates or updates three
least-privilege login roles and one owner per service database. Each role can
connect only to its own service's development and test databases; `PUBLIC`
connect is revoked on all six databases.

| Service | Role | Development DB | Test DB |
|---|---|---|---|
| `auth-service` | `recipehub_auth` | `auth_db` | `auth_db_test` |
| `recipe-service` | `recipehub_recipe` | `recipe_db` | `recipe_db_test` |
| `interaction-service` | `recipehub_interaction` | `interaction_db` | `interaction_db_test` |

The roles are login-only: no `SUPERUSER`, `CREATEDB`, or `CREATEROLE`.

The `*_db_test` databases are dedicated to automated tests. They keep the
smoke-test tables created by the test-only Flyway fixture (for example
`flyway_smoke_test`) isolated from the development databases. Never point a
test URL at the corresponding development database, and never store real
application data in test databases.

## Environment configuration

Copy the tracked placeholder file and set local values in the ignored `.env`:

```bash
cp .env.example .env
```

Relevant variables:

- Development: `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD`,
  `RECIPE_DB_URL`, `RECIPE_DB_USERNAME`, `RECIPE_DB_PASSWORD`,
  `INTERACTION_DB_URL`, `INTERACTION_DB_USERNAME`, `INTERACTION_DB_PASSWORD`.
- Tests: `AUTH_TEST_DB_URL`, `AUTH_TEST_DB_USERNAME`, `AUTH_TEST_DB_PASSWORD`,
  `RECIPE_TEST_DB_URL`, `RECIPE_TEST_DB_USERNAME`, `RECIPE_TEST_DB_PASSWORD`,
  `INTERACTION_TEST_DB_URL`, `INTERACTION_TEST_DB_USERNAME`,
  `INTERACTION_TEST_DB_PASSWORD`.

Development URLs point at `*_db`; test URLs must point at `*_db_test`. Never
commit `.env` or real credentials.

## Applying the setup script

The local PostgreSQL server must be running, and you must connect as a role
that can create roles and databases (for example the `postgres` superuser).

Load `.env`, then pipe the passwords through `psql` stdin using `printf` from
those environment variables. Never type literal passwords on the command line
or store them in a tracked file, and never pass them as `psql -v` or `sudo`
arguments:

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

If your local environment connects as a PostgreSQL superuser without `sudo`,
use `psql -d postgres` instead of `sudo -u postgres psql -d postgres`.

`scripts/verify.sh` loads `.env` automatically and fails if the file is
missing.

## Verifying connectivity

From the repository root, load `.env` and connect to each database using the
corresponding environment variables. For example:

```bash
set -a
. ./.env
set +a

PGPASSWORD="$AUTH_DB_PASSWORD" psql -h localhost -U "$AUTH_DB_USERNAME" -d auth_db -c 'SELECT 1'
PGPASSWORD="$RECIPE_DB_PASSWORD" psql -h localhost -U "$RECIPE_DB_USERNAME" -d recipe_db -c 'SELECT 1'
PGPASSWORD="$INTERACTION_DB_PASSWORD" psql -h localhost -U "$INTERACTION_DB_USERNAME" -d interaction_db -c 'SELECT 1'
```

Each role should be able to connect only to its own service's databases.

## Tests and Flyway smoke fixtures

- Backend tests run against the real local `*_db_test` databases, not H2.
- Production migration directories under each service's
  `src/main/resources/db/migration/` remain empty in Foundation.
- Test-only Flyway fixtures live under each service's
  `src/test/resources/db/test-migration/` and apply the smoke-test schema to
  the corresponding `*_db_test` database.
- The legacy `database/migrations/` directory is empty and unused.
- Run the backend tests after loading `.env`:

```bash
cd backend
./mvnw test
```

Integration tests fail with an actionable message if `.env` is not loaded or
the local test databases have not been created; they do not fall back to an
in-memory database.
