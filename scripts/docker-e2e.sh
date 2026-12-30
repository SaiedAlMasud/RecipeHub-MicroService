#!/usr/bin/env bash
set -euo pipefail
set +x

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
umask 077

"$ROOT/infrastructure/docker/nginx/test-parity.sh"
python3 - <<'PY'
import socket

for port in (5173, 8080, 8081, 8082, 8083):
    with socket.socket() as sock:
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            sock.bind(("127.0.0.1", port))
        except OSError:
            raise SystemExit(f"Port {port} must be free before Docker e2e")
PY

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/recipehub-docker-e2e.XXXXXX")"
export RECIPEHUB_DOCKER_STATE="$TMP_DIR/.recipehub-docker"
export RECIPEHUB_DOCKER_ORIGIN=http://localhost:5173
export AUTH_REFRESH_COOKIE_SECURE=false
COMPOSE=(docker compose --project-name "recipehub-e2e-$$" --env-file "$TMP_DIR/.env.docker")
COMPOSE_READY=0

cleanup() {
    local code="$?"
    if (( COMPOSE_READY )) && ! "${COMPOSE[@]}" down --volumes --remove-orphans --rmi local; then
        echo 'Docker e2e teardown failed.' >&2
        code=1
    fi
    rm -rf -- "$TMP_DIR"
    exit "$code"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

"$ROOT/scripts/docker-setup.sh" "$TMP_DIR"
COMPOSE_READY=1
"${COMPOSE[@]}" build
"${COMPOSE[@]}" up --no-build --wait --wait-timeout 180

ORIGIN="$RECIPEHUB_DOCKER_ORIGIN"
BODY_FILE="$TMP_DIR/body.json"
HEADER_FILE="$TMP_DIR/headers.txt"
# shellcheck disable=SC2034 # Used by the sourced HTTP assertions.
COOKIE_JAR="$TMP_DIR/cookies.txt"
# shellcheck disable=SC2034 # Used by the sourced HTTP assertions.
OLD_COOKIE_JAR="$TMP_DIR/old-cookies.txt"

fail() {
    echo "FAIL: $*" >&2
    exit 1
}

request() {
    local method="$1" path="$2"
    shift 2
    curl -sS -o "$BODY_FILE" -D "$HEADER_FILE" -w '%{http_code}' \
        -X "$method" "$@" "http://127.0.0.1:8080$path"
}

assert_status() {
    local label="$1" expected="$2" actual="$3"
    [[ "$actual" == "$expected" ]] || fail "$label: expected HTTP $expected, got $actual"
}

# Reuse the unchanged local script's HTTP assertions and flow without its
# host-side environment loading, service startup, or cleanup.
awk '
    /^assert_error_code\(\) \{/ { helpers = 1; found_helpers = 1 }
    /^start_service\(\) \{/ { helpers = 0 }
    /^echo "==> Real HTTP flow through Nginx"$/ { flow = 1 }
    helpers || flow { print }
    END { if (!found_helpers || !flow) exit 1 }
' "$ROOT/scripts/e2e.sh" > "$TMP_DIR/http-flow.sh"
# shellcheck source=/dev/null
source "$TMP_DIR/http-flow.sh"

assert_status 'blocked internal API' 404 "$(request GET /internal/health)"
assert_status 'blocked actuator' 404 "$(request GET /actuator/health)"
assert_status 'blocked Swagger' 404 "$(request GET /swagger-ui/index.html)"
assert_status 'allowed preflight' 204 "$(request OPTIONS /api/v1/auth/login -H "Origin: $ORIGIN")"
grep -Fqi "Access-Control-Allow-Origin: $ORIGIN" "$HEADER_FILE" || fail 'missing CORS origin'
curl -fsS http://127.0.0.1:5173/recipes/example -o "$BODY_FILE" || fail 'frontend SPA request failed'
grep -Fq 'id="root"' "$BODY_FILE" || fail 'missing SPA fallback'
curl -fsS http://127.0.0.1:5173/api/v1/categories -o /dev/null || fail 'frontend API proxy failed'
echo 'PASS: Docker gateway and frontend checks passed'
