-- RecipeHub local PostgreSQL foundation setup.
-- Run as a PostgreSQL role that can create roles and databases (for example a superuser).
-- Passwords are supplied from environment variables loaded from the ignored
-- .env file and piped through psql stdin (never as typed literals or
-- command-line arguments), and are never stored in this file. From the
-- repository root:
--
--   set -a
--   . ./.env
--   set +a
--   {
--     printf "\\set auth_password '%s'\n" "$AUTH_DB_PASSWORD"
--     printf "\\set recipe_password '%s'\n" "$RECIPE_DB_PASSWORD"
--     printf "\\set interaction_password '%s'\n" "$INTERACTION_DB_PASSWORD"
--     cat database/setup-local-postgresql.sql
--   } | sudo -u postgres psql -d postgres
--
-- Omit `sudo -u postgres` when connecting directly as a PostgreSQL superuser.

\set ON_ERROR_STOP on

-- Service roles (least privilege: login only, no createdb/createrole/superuser).
SELECT format('CREATE ROLE recipehub_auth LOGIN PASSWORD %L', :'auth_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'recipehub_auth')\gexec
ALTER ROLE recipehub_auth WITH LOGIN PASSWORD :'auth_password';

SELECT format('CREATE ROLE recipehub_recipe LOGIN PASSWORD %L', :'recipe_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'recipehub_recipe')\gexec
ALTER ROLE recipehub_recipe WITH LOGIN PASSWORD :'recipe_password';

SELECT format('CREATE ROLE recipehub_interaction LOGIN PASSWORD %L', :'interaction_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'recipehub_interaction')\gexec
ALTER ROLE recipehub_interaction WITH LOGIN PASSWORD :'interaction_password';

-- Development databases, one owner per service.
SELECT 'CREATE DATABASE auth_db OWNER recipehub_auth'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'auth_db')\gexec
ALTER DATABASE auth_db OWNER TO recipehub_auth;

SELECT 'CREATE DATABASE recipe_db OWNER recipehub_recipe'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'recipe_db')\gexec
ALTER DATABASE recipe_db OWNER TO recipehub_recipe;

SELECT 'CREATE DATABASE interaction_db OWNER recipehub_interaction'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'interaction_db')\gexec
ALTER DATABASE interaction_db OWNER TO recipehub_interaction;

-- Test databases used by the local PostgreSQL integration/Flyway smoke tests.
-- These dedicated test databases keep the smoke-test tables isolated from the
-- development databases.
SELECT 'CREATE DATABASE auth_db_test OWNER recipehub_auth'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'auth_db_test')\gexec
ALTER DATABASE auth_db_test OWNER TO recipehub_auth;

SELECT 'CREATE DATABASE recipe_db_test OWNER recipehub_recipe'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'recipe_db_test')\gexec
ALTER DATABASE recipe_db_test OWNER TO recipehub_recipe;

SELECT 'CREATE DATABASE interaction_db_test OWNER recipehub_interaction'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'interaction_db_test')\gexec
ALTER DATABASE interaction_db_test OWNER TO recipehub_interaction;

-- Revoke PUBLIC CONNECT so no role can connect to another service's database.
REVOKE CONNECT ON DATABASE auth_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE recipe_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE interaction_db FROM PUBLIC;
REVOKE CONNECT ON DATABASE auth_db_test FROM PUBLIC;
REVOKE CONNECT ON DATABASE recipe_db_test FROM PUBLIC;
REVOKE CONNECT ON DATABASE interaction_db_test FROM PUBLIC;

-- Grant CONNECT only to each database's owning service role.
GRANT CONNECT ON DATABASE auth_db TO recipehub_auth;
GRANT CONNECT ON DATABASE auth_db_test TO recipehub_auth;
GRANT CONNECT ON DATABASE recipe_db TO recipehub_recipe;
GRANT CONNECT ON DATABASE recipe_db_test TO recipehub_recipe;
GRANT CONNECT ON DATABASE interaction_db TO recipehub_interaction;
GRANT CONNECT ON DATABASE interaction_db_test TO recipehub_interaction;
