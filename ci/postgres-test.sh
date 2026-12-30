#!/usr/bin/env bash
set +x
set -euo pipefail
set +m
umask 077

if [[ "$#" -lt 2 || "$1" != -- ]]; then
    echo 'Usage: ci/postgres-test.sh -- COMMAND [ARG...]' >&2
    exit 64
fi
shift

# Refuse TCP and SSH Docker endpoints before making any daemon calls.
if [[ -n "${DOCKER_HOST:-}" && "$DOCKER_HOST" != unix://* ]]; then
    echo 'ERROR: the PostgreSQL fixture requires a local Unix Docker socket.' >&2
    exit 1
fi
DOCKER_ENDPOINT="$(docker context inspect --format '{{.Endpoints.docker.Host}}' "$(docker context show)")"
if [[ "$DOCKER_ENDPOINT" != unix://* ]]; then
    echo 'ERROR: the PostgreSQL fixture requires a local Unix Docker context.' >&2
    exit 1
fi
ENGINE_VERSION="$(timeout 10s docker version --format '{{.Server.Version}}')"
# Engines before 28 had a documented L2 reachability issue for loopback publishes.
if [[ ! "$ENGINE_VERSION" =~ ^([0-9]+)[.] ]] || (( BASH_REMATCH[1] < 28 )); then
    echo 'ERROR: the PostgreSQL fixture requires Docker Engine 28 or newer.' >&2
    exit 1
fi

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)"
WORK_DIR="$(mktemp -d "${TMPDIR:-/tmp}/recipehub-ci-postgres.XXXXXXXXXX")"
CONTAINER="${WORK_DIR##*/}"
LABEL='org.recipehub.ci.postgres'
CONTAINER_ID=''
CHILD_PID=''

fail() {
    printf 'ERROR: %s\n' "$*" >&2
    exit 1
}

monotonic_ms() {
    python3 -I -c 'import time; print(time.monotonic_ns() // 1_000_000)'
}

# shellcheck disable=SC2329 # Registered as the EXIT trap below.
cleanup() {
    local status=$?
    trap - EXIT
    trap '' INT TERM HUP
    if [[ -n "$CHILD_PID" ]]; then
        # The direct PID also covers interruption before the child calls setsid.
        kill -TERM -- "-$CHILD_PID" 2>/dev/null || kill -TERM "$CHILD_PID" 2>/dev/null || true
        for _ in {1..20}; do
            if ! kill -0 -- "-$CHILD_PID" 2>/dev/null && ! kill -0 "$CHILD_PID" 2>/dev/null; then
                break
            fi
            sleep 0.1
        done
        kill -KILL -- "-$CHILD_PID" 2>/dev/null || kill -KILL "$CHILD_PID" 2>/dev/null || true
        wait "$CHILD_PID" 2>/dev/null || true
    fi

    if [[ -z "$CONTAINER_ID" && -s "$WORK_DIR/container.id" ]]; then
        read -r CONTAINER_ID < "$WORK_DIR/container.id" || true
    fi
    if [[ -z "$CONTAINER_ID" ]]; then
        # A create interrupted before writing the ID may have registered the name.
        local owned_label
        owned_label="$(timeout 8s docker inspect --type container \
            --format "{{index .Config.Labels \"$LABEL\"}}" "$CONTAINER" 2>/dev/null)" || true
        if [[ "$owned_label" == "$CONTAINER" ]]; then
            CONTAINER_ID="$CONTAINER"
        fi
    fi
    if [[ -n "$CONTAINER_ID" ]]; then
        if ! timeout 15s docker rm --force --volumes "$CONTAINER_ID" >/dev/null 2>&1; then
            echo 'ERROR: could not remove the job-owned PostgreSQL container and volume.' >&2
            (( status != 0 )) || status=1
        fi
    fi
    if ! rm -rf -- "$WORK_DIR"; then
        echo 'ERROR: could not remove the PostgreSQL fixture directory.' >&2
        (( status != 0 )) || status=1
    fi
    exit "$status"
}

trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP

IMAGE="$(docker compose --env-file /dev/null --file "$ROOT/docker-compose.yml" config --format json |
    python3 -c 'import json, sys; print(json.load(sys.stdin)["services"]["postgres"]["image"])')"
[[ "$IMAGE" =~ ^postgres:18-alpine@sha256:[0-9a-f]{64}$ ]] ||
    fail 'the Compose PostgreSQL image must be the digest-pinned PostgreSQL 18 Alpine image'

if ! timeout 15s docker image inspect "$IMAGE" >/dev/null 2>&1; then
    timeout 180s docker pull "$IMAGE" >/dev/null 2>&1 ||
        fail 'could not fetch the pinned PostgreSQL image'
fi

CREDENTIALS="$WORK_DIR/credentials"
mkdir -m 755 "$CREDENTIALS"
for name in postgres_password auth_db_password recipe_db_password interaction_db_password; do
    openssl rand -hex 32 > "$CREDENTIALS/$name"
    # The host parent is mode 0700. The container's postgres UID reads the mount.
    chmod 444 "$CREDENTIALS/$name"
done

BOOTSTRAP="$WORK_DIR/bootstrap"
mkdir -m 755 "$BOOTSTRAP"
install -m 444 "$ROOT/database/setup-local-postgresql.sql" \
    "$ROOT/infrastructure/docker/postgres/10-setup.sh" "$BOOTSTRAP/"

timeout 30s docker create --pull never --cidfile "$WORK_DIR/container.id" \
    --name "$CONTAINER" --label "$LABEL=$CONTAINER" \
    --publish '127.0.0.1::5432' --volume /var/lib/postgresql \
    --env POSTGRES_USER=postgres --env POSTGRES_PASSWORD_FILE=/run/secrets/postgres_password \
    --mount "type=bind,src=$CREDENTIALS,dst=/run/secrets,readonly" \
    --mount "type=bind,src=$BOOTSTRAP,dst=/opt/recipehub,readonly" \
    "$IMAGE" >/dev/null 2>&1 || fail 'could not create the disposable PostgreSQL container'
CONTAINER_ID="$(< "$WORK_DIR/container.id")"
[[ "$CONTAINER_ID" =~ ^[0-9a-f]{64}$ ]] || fail 'invalid Docker container ID'

STARTED_MS="$(monotonic_ms)"
READY_DEADLINE=$((STARTED_MS + 90000))
timeout 15s docker start "$CONTAINER_ID" >/dev/null 2>&1 ||
    fail 'could not start the disposable PostgreSQL container'
PORT_MAPPING="$(timeout 5s docker port "$CONTAINER_ID" 5432/tcp 2>/dev/null)" ||
    fail 'could not resolve the allocated PostgreSQL TCP port'
[[ "$PORT_MAPPING" =~ ^127[.]0[.]0[.]1:([1-9][0-9]{0,4})$ ]] ||
    fail 'PostgreSQL must publish exactly one IPv4 loopback port'
PORT="${BASH_REMATCH[1]}"
(( PORT <= 65535 )) || fail 'invalid PostgreSQL TCP port'

# The official entrypoint starts a socket-only server for initialization.
# A TCP probe in the container waits for the final server instead.
until timeout 3s docker exec --user postgres "$CONTAINER_ID" \
    pg_isready -q -h 127.0.0.1 -p 5432 -U postgres -d postgres 2>/dev/null; do
    (( $(monotonic_ms) < READY_DEADLINE )) || fail 'PostgreSQL readiness timed out after 90s'
    sleep 1
done
printf 'PostgreSQL ready on %s in %s ms.\n' "$PORT_MAPPING" "$(( $(monotonic_ms) - STARTED_MS ))"

INIT_STARTED_MS="$(monotonic_ms)"
timeout 30s docker exec --user postgres "$CONTAINER_ID" \
    sh /opt/recipehub/10-setup.sh >/dev/null 2>&1 ||
    fail 'PostgreSQL role and database initialization failed'
printf 'PostgreSQL roles and databases initialized in %s ms.\n' "$(( $(monotonic_ms) - INIT_STARTED_MS ))"

TEST_ENV=()
for service in auth recipe interaction; do
    prefix="${service^^}"
    database="${service}_db_test"
    role="recipehub_$service"
    password="$(< "$CREDENTIALS/${service}_db_password")"
    printf '127.0.0.1:%s:%s:%s:%s\n' "$PORT" "$database" "$role" "$password" >> "$WORK_DIR/pgpass"
    TEST_ENV+=("${prefix}_TEST_DB_URL=jdbc:postgresql://$PORT_MAPPING/$database"
        "${prefix}_TEST_DB_USERNAME=$role" "${prefix}_TEST_DB_PASSWORD=$password")
done
unset password

for service in auth recipe interaction; do
    database="${service}_db_test"
    role="recipehub_$service"
    # One authenticated host connection proves the allocated port is usable.
    # Inspect ownership, role attributes and the other services' CONNECT ACLs.
    identity="$(timeout 5s env -i PATH="$PATH" PGPASSFILE="$WORK_DIR/pgpass" PGCONNECT_TIMEOUT=3 \
        psql -X -w -qAt -h 127.0.0.1 -p "$PORT" -U "$role" -d "$database" 2>/dev/null <<'SQL'
SELECT concat_ws('|', current_database(), current_user, pg_get_userbyid(db.datdba),
    (r.rolcanlogin AND NOT (r.rolsuper OR r.rolcreatedb OR r.rolcreaterole
        OR r.rolreplication OR r.rolbypassrls))::int,
    has_schema_privilege(current_user, 'public', 'CREATE')::int,
    (SELECT count(*) FROM pg_database
        WHERE datname IN ('auth_db_test', 'recipe_db_test', 'interaction_db_test')
          AND datname <> current_database()
          AND has_database_privilege(current_user, oid, 'CONNECT')),
    current_setting('server_version_num'))
FROM pg_database db CROSS JOIN pg_roles r
WHERE db.datname = current_database() AND r.rolname = current_user;
SQL
    )" || fail "cannot authenticate as the $service test role over loopback"
    server_version="${identity##*|}"
    [[ "$server_version" =~ ^18[0-9]{4}$ && "${identity%|*}" == "$database|$role|$role|1|1|0" ]] ||
        fail "PostgreSQL version, ownership or isolation check failed for $service"
    printf '%s: authenticated PostgreSQL 18.%d connection, database owner and sibling CONNECT isolation verified.\n' \
        "$database" "$((10#${server_version:2}))"
done

# Start a separate process group so interruption also stops the test JVMs.
# Do not pass inherited database, Spring, or auth configuration to the command.
(
    export "${TEST_ENV[@]}"
    exec python3 -I -c '
import os
import subprocess
import sys

os.setsid()
keys = ["PATH", "HOME", "JAVA_HOME", "CI"]
keys += [
    f"{service}_TEST_DB_{field}"
    for service in ("AUTH", "RECIPE", "INTERACTION")
    for field in ("URL", "USERNAME", "PASSWORD")
]
environment = {key: os.environ[key] for key in keys if key in os.environ}
environment["LANG"] = "C.UTF-8"
passwords = [value.encode() for key, value in environment.items() if key.endswith("_DB_PASSWORD")]
with subprocess.Popen(sys.argv[1:], env=environment, stdout=subprocess.PIPE, stderr=subprocess.STDOUT) as child:
    for line in child.stdout:
        for password in passwords:
            line = line.replace(password, b"[redacted]")
        sys.stdout.buffer.write(line)
        sys.stdout.buffer.flush()
    status = child.wait()
sys.exit(status if status >= 0 else 128 - status)
' "$@"
) &
CHILD_PID=$!
if wait "$CHILD_PID"; then
    child_status=0
else
    child_status=$?
fi
if ! kill -0 -- "-$CHILD_PID" 2>/dev/null; then
    CHILD_PID=''
fi
exit "$child_status"
