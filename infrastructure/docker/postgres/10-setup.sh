#!/bin/sh
set -eu

AUTH_DB_PASSWORD="$(cat /run/secrets/auth_db_password)"
RECIPE_DB_PASSWORD="$(cat /run/secrets/recipe_db_password)"
INTERACTION_DB_PASSWORD="$(cat /run/secrets/interaction_db_password)"
export AUTH_DB_PASSWORD RECIPE_DB_PASSWORD INTERACTION_DB_PASSWORD

psql -X --username "$POSTGRES_USER" --dbname postgres --set ON_ERROR_STOP=1 \
    --file - --file /opt/recipehub/setup-local-postgresql.sql <<'SQL'
\getenv auth_password AUTH_DB_PASSWORD
\getenv recipe_password RECIPE_DB_PASSWORD
\getenv interaction_password INTERACTION_DB_PASSWORD
SQL
