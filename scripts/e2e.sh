#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ ! -f "$ROOT/.env" ]; then
    echo "ERROR: .env not found. Copy .env.example to .env and configure local values." >&2
    exit 1
fi

set -a
# shellcheck disable=SC1091
. "$ROOT/.env"
set +a

# Supply a shared ephemeral internal key to child processes when the local
# environment has not configured one. This never edits or prints .env.
if [ -z "${INTERNAL_API_KEY:-}" ]; then
    INTERNAL_API_KEY="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
    export INTERNAL_API_KEY
fi
export RECIPE_AUTH_SERVICE_URL="${RECIPE_AUTH_SERVICE_URL:-http://127.0.0.1:8081}"
export INTERACTION_RECIPE_SERVICE_URL="${INTERACTION_RECIPE_SERVICE_URL:-http://127.0.0.1:8082}"
export AUTH_REFRESH_COOKIE_SECURE="${AUTH_REFRESH_COOKIE_SECURE:-false}"
export AUTH_ALLOWED_ORIGINS="${AUTH_ALLOWED_ORIGINS:-http://localhost:5173}"
ORIGIN="${AUTH_ALLOWED_ORIGINS%%,*}"

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/recipehub-e2e.XXXXXX")"
BODY_FILE="$TMP_DIR/body.json"
HEADER_FILE="$TMP_DIR/headers.txt"
COOKIE_JAR="$TMP_DIR/cookies.txt"
OLD_COOKIE_JAR="$TMP_DIR/old-cookies.txt"
LOG_DIR="$TMP_DIR/logs"
NGINX_PREFIX="$TMP_DIR/nginx"
mkdir -p "$LOG_DIR"
SERVICE_PIDS=()
NGINX_STARTED=0

stop_gateway() {
    if [ "$NGINX_STARTED" -eq 1 ]; then
        nginx -p "$NGINX_PREFIX/" -c nginx.conf -s quit >/dev/null 2>&1 || true
        local pidfile="$NGINX_PREFIX/logs/nginx.pid"
        if [ -f "$pidfile" ]; then
            local pid
            pid="$(cat "$pidfile" 2>/dev/null || true)"
            if [ -n "$pid" ]; then
                for _ in $(seq 1 50); do
                    kill -0 "$pid" 2>/dev/null || break
                    sleep 0.1
                done
                kill -0 "$pid" 2>/dev/null && kill "$pid" >/dev/null 2>&1 || true
            fi
        fi
        NGINX_STARTED=0
    fi
}

cleanup() {
    local code="$?"
    if [ "$code" -ne 0 ] && [ -d "$LOG_DIR" ]; then
        for logfile in "$LOG_DIR"/*.log; do
            [ -f "$logfile" ] || continue
            echo "--- last lines of $(basename "$logfile") ---" >&2
            tail -n 30 "$logfile" >&2 || true
        done
        if [ -f "$NGINX_PREFIX/logs/error.log" ]; then
            echo "--- last lines of nginx error.log ---" >&2
            tail -n 30 "$NGINX_PREFIX/logs/error.log" >&2 || true
        fi
    fi
    stop_gateway
    if [ "${#SERVICE_PIDS[@]}" -gt 0 ]; then
        for pid in "${SERVICE_PIDS[@]}"; do
            kill "$pid" >/dev/null 2>&1 || true
        done
        for pid in "${SERVICE_PIDS[@]}"; do
            wait "$pid" 2>/dev/null || true
        done
    fi
    rm -rf "$TMP_DIR"
    exit "$code"
}
trap cleanup EXIT

fail() {
    echo "FAIL: $*" >&2
    exit 1
}

require_free_ports() {
    python3 - <<'PY' || fail "ports 8080-8083 must be free before running e2e"
import socket
import sys

for port in (8080, 8081, 8082, 8083):
    sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        sock.bind(("127.0.0.1", port))
    except OSError:
        print(f"Port {port} is already in use", file=sys.stderr)
        sys.exit(1)
    finally:
        sock.close()
PY
}

request() {
    local method="$1"
    local path="$2"
    shift 2
    curl -sS -o "$BODY_FILE" -D "$HEADER_FILE" -w '%{http_code}' \
        -X "$method" "$@" "http://127.0.0.1:8080$path"
}

assert_status() {
    local label="$1"
    local expected="$2"
    local actual="$3"
    if [ "$actual" != "$expected" ]; then
        echo "Response body: $(cat "$BODY_FILE" 2>/dev/null || true)" >&2
        fail "$label: expected HTTP $expected, got $actual"
    fi
}

assert_error_code() {
    local expected_code="$1"
    python3 - "$BODY_FILE" "$expected_code" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    data = json.load(fh)
expected = sys.argv[2]
allowed = {part for part in expected.split("|") if part}
if data.get("code") not in allowed:
    raise SystemExit(f"FAIL: expected error code {expected!r}, got {data.get('code')!r}")
for field in ("status", "message", "path", "requestId", "timestamp"):
    if not data.get(field):
        raise SystemExit(f"FAIL: error envelope missing {field}")
PY
}

json_value() {
    python3 - "$BODY_FILE" "$1" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    data = json.load(fh)
value = data
for key in sys.argv[2].split("."):
    value = value[int(key)] if isinstance(value, list) else value[key]
print(value if value is not None else "")
PY
}

start_service() {
    local name="$1"
    local jar="$2"
    local health_url="$3"
    [ -f "$jar" ] || fail "missing built jar for $name: $jar"
    java -jar "$jar" >"$LOG_DIR/$name.log" 2>&1 &
    local pid=$!
    SERVICE_PIDS+=("$pid")
    for _ in $(seq 1 120); do
        if ! kill -0 "$pid" 2>/dev/null; then
            fail "$name exited before becoming healthy"
        fi
        if curl -fsS "$health_url" >/dev/null 2>&1; then
            return 0
        fi
        sleep 0.5
    done
    fail "$name did not become healthy at $health_url"
}

jar_path() {
    local service="$1"
    local jar
    jar="$(find "$ROOT/backend/$service/target" -maxdepth 1 -type f \
        -name "$service-*.jar" ! -name "*.original" | head -1)"
    [ -n "$jar" ] || fail "could not find built jar for $service"
    printf '%s\n' "$jar"
}

echo "==> Building backend service jars"
(cd "$ROOT/backend" && ./mvnw -q -DskipTests package)

require_free_ports

AUTH_JAR="$(jar_path auth-service)"
RECIPE_JAR="$(jar_path recipe-service)"
INTERACTION_JAR="$(jar_path interaction-service)"

echo "==> Starting services"
start_service auth-service "$AUTH_JAR" "http://127.0.0.1:8081/actuator/health"
start_service recipe-service "$RECIPE_JAR" "http://127.0.0.1:8082/actuator/health"
start_service interaction-service "$INTERACTION_JAR" "http://127.0.0.1:8083/actuator/health"

echo "==> Starting Nginx gateway"
mkdir -p "$NGINX_PREFIX"
cp -R "$ROOT/infrastructure/nginx/." "$NGINX_PREFIX/"
rm -f "$NGINX_PREFIX/logs/nginx.pid"
rm -f "$NGINX_PREFIX/logs/access.log" "$NGINX_PREFIX/logs/error.log"
nginx -t -q -p "$NGINX_PREFIX/" -c nginx.conf
nginx -p "$NGINX_PREFIX/" -c nginx.conf
NGINX_STARTED=1
for _ in $(seq 1 50); do
    if curl -fsS http://127.0.0.1:8080/healthz >/dev/null 2>&1; then
        break
    fi
    sleep 0.1
done
curl -fsS http://127.0.0.1:8080/healthz >/dev/null || fail "gateway did not become healthy"

echo "==> Real HTTP flow through Nginx"
EMAIL="e2e-$(date +%s)-$$@example.com"
PASSWORD="correct horse battery staple"
DISPLAY_NAME="E2E Cook"
UNIQUE_TITLE="E2E Lemon Pasta $$"
RECIPE_BODY="{\"title\":\"$UNIQUE_TITLE\",\"description\":\"Bright lemon pasta for the end-to-end check.\",\"categoryId\":\"CATEGORY_ID\",\"difficulty\":\"EASY\",\"prepMinutes\":10,\"cookMinutes\":15,\"servings\":2,\"cookTip\":\"Save a splash of pasta water.\",\"imageUrl\":null,\"status\":\"DRAFT\",\"ingredients\":[{\"quantity\":200,\"unit\":\"g\",\"item\":\"spaghetti\"},{\"quantity\":1,\"unit\":null,\"item\":\"lemon\"}],\"steps\":[\"Boil the pasta until al dente.\",\"Toss with lemon and pasta water.\"]}"

status="$(request POST /api/v1/auth/register \
    -H "Origin: $ORIGIN" \
    -H 'Content-Type: application/json' \
    -c "$COOKIE_JAR" \
    --data "{\"displayName\":\"$DISPLAY_NAME\",\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\",\"avatarUrl\":null}")"
assert_status "register" 201 "$status"
[ "$(json_value "user.email")" = "$EMAIL" ] || fail "register response email mismatch"
[ "$(json_value "accessToken")" != "" ] || fail "register response missing access token"

status="$(request POST /api/v1/auth/login \
    -H "Origin: $ORIGIN" \
    -H 'Content-Type: application/json' \
    -c "$COOKIE_JAR" \
    --data "{\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\"}")"
assert_status "login" 200 "$status"
ACCESS_TOKEN="$(json_value "accessToken")"
[ -n "$ACCESS_TOKEN" ] || fail "login response missing access token"

status="$(request POST /api/v1/auth/refresh \
    -H "Origin: $ORIGIN" \
    -H 'X-CSRF-Header: 1' \
    -b "$COOKIE_JAR" -c "$COOKIE_JAR")"
assert_status "refresh" 200 "$status"
ACCESS_TOKEN="$(json_value "accessToken")"
[ -n "$ACCESS_TOKEN" ] || fail "refresh response missing access token"

status="$(request GET /api/v1/categories)"
assert_status "categories" 200 "$status"
CATEGORY_ID="$(python3 - "$BODY_FILE" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    categories = json.load(fh)
for category in categories:
    if category.get("slug") == "dinner":
        print(category["id"])
        break
else:
    raise SystemExit("FAIL: dinner category missing")
PY
)"
[ -n "$CATEGORY_ID" ] || fail "could not resolve dinner category id"
RECIPE_BODY="${RECIPE_BODY/CATEGORY_ID/$CATEGORY_ID}"

status="$(request POST /api/v1/recipes \
    -H "Authorization: Bearer $ACCESS_TOKEN" \
    -H 'Content-Type: application/json' \
    --data "$RECIPE_BODY")"
assert_status "create recipe draft" 201 "$status"
RECIPE_ID="$(json_value "id")"
[ -n "$RECIPE_ID" ] || fail "create recipe response missing id"
[ "$(json_value "status")" = "DRAFT" ] || fail "new recipe should be DRAFT"

PUBLISH_BODY="${RECIPE_BODY/\"status\":\"DRAFT\"/\"status\":\"PUBLISHED\"}"
status="$(request PUT "/api/v1/recipes/$RECIPE_ID" \
    -H "Authorization: Bearer $ACCESS_TOKEN" \
    -H 'Content-Type: application/json' \
    --data "$PUBLISH_BODY")"
assert_status "publish recipe" 200 "$status"
[ "$(json_value "status")" = "PUBLISHED" ] || fail "recipe should be PUBLISHED"
[ "$(json_value "publishedAt")" != "" ] || fail "published recipe missing publishedAt"

ENCODED_TITLE="$(python3 -c 'import sys, urllib.parse; print(urllib.parse.quote(sys.argv[1]))' "$UNIQUE_TITLE")"
status="$(request GET "/api/v1/recipes?q=$ENCODED_TITLE&sort=newest&page=1&size=9")"
assert_status "browse recipe" 200 "$status"
python3 - "$BODY_FILE" "$RECIPE_ID" "$DISPLAY_NAME" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    page = json.load(fh)
recipe_id, display_name = sys.argv[2], sys.argv[3]
matches = [item for item in page.get("content", []) if item.get("id") == recipe_id]
if not matches:
    raise SystemExit("FAIL: created recipe not found in browse results")
recipe = matches[0]
if recipe.get("status") != "PUBLISHED":
    raise SystemExit("FAIL: browsed recipe is not PUBLISHED")
if recipe.get("author", {}).get("displayName") != display_name:
    raise SystemExit(
        f"FAIL: expected author displayName {display_name!r}, got {recipe.get('author')!r}"
    )
if recipe.get("totalMinutes") != 25:
    raise SystemExit("FAIL: expected totalMinutes 25")
PY

status="$(request GET "/api/v1/recipes/$RECIPE_ID")"
assert_status "recipe detail" 200 "$status"
[ "$(json_value "title")" = "$UNIQUE_TITLE" ] || fail "detail title mismatch"
python3 - "$BODY_FILE" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    recipe = json.load(fh)
if len(recipe.get("ingredients", [])) != 2 or len(recipe.get("steps", [])) != 2:
    raise SystemExit("FAIL: recipe detail children missing")
if recipe.get("cookTip") != "Save a splash of pasta water.":
    raise SystemExit("FAIL: recipe detail cookTip mismatch")
PY

status="$(request PUT "/api/v1/favorites/$RECIPE_ID" \
    -H "Authorization: Bearer $ACCESS_TOKEN")"
assert_status "add favorite" 204 "$status"

status="$(request GET "/api/v1/favorites?page=1&size=9" \
    -H "Authorization: Bearer $ACCESS_TOKEN")"
assert_status "list favorites" 200 "$status"
python3 - "$BODY_FILE" "$RECIPE_ID" "$UNIQUE_TITLE" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    page = json.load(fh)
recipe_id, title = sys.argv[2], sys.argv[3]
matches = [item for item in page.get("content", []) if item.get("recipeId") == recipe_id]
if not matches:
    raise SystemExit("FAIL: favorited recipe missing from favorites list")
if matches[0].get("recipe", {}).get("title") != title:
    raise SystemExit("FAIL: favorite recipe summary mismatch")
PY

status="$(request GET "/api/v1/favorites/status?recipeIds=$RECIPE_ID" \
    -H "Authorization: Bearer $ACCESS_TOKEN")"
assert_status "favorite status" 200 "$status"
[ "$(json_value "favoritedRecipeIds.0")" = "$RECIPE_ID" ] || fail "favorite status mismatch"

cp "$COOKIE_JAR" "$OLD_COOKIE_JAR"

status="$(request POST /api/v1/auth/logout \
    -H "Origin: $ORIGIN" \
    -H 'X-CSRF-Header: 1' \
    -b "$COOKIE_JAR" -c "$COOKIE_JAR")"
assert_status "logout" 204 "$status"

status="$(request POST /api/v1/auth/refresh \
    -H "Origin: $ORIGIN" \
    -H 'X-CSRF-Header: 1' \
    -b "$OLD_COOKIE_JAR")"
assert_status "refresh after logout" 401 "$status"
assert_error_code "INVALID_REFRESH_TOKEN|REFRESH_TOKEN_REUSED"

status="$(request GET /api/v1/users/me)"
assert_status "protected access without token after logout" 401 "$status"
assert_error_code "AUTHENTICATION_REQUIRED"

echo "PASS: RecipeHub end-to-end flow passed through Nginx"
