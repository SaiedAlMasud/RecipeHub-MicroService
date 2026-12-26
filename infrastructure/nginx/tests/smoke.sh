#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mkdir -p "$ROOT/logs" "$ROOT/temp"
BODY_FILE="$(mktemp)"
HEADER_FILE="$(mktemp)"
STUB_PID=""

cleanup() {
    if [ -f "$ROOT/logs/nginx.pid" ]; then
        nginx -p "$ROOT/" -c nginx.conf -s quit >/dev/null 2>&1 || true
        rm -f "$ROOT/logs/nginx.pid"
    fi
    if [ -n "$STUB_PID" ]; then
        kill "$STUB_PID" >/dev/null 2>&1 || true
        wait "$STUB_PID" 2>/dev/null || true
    fi
    rm -f "$BODY_FILE" "$HEADER_FILE"
}
trap cleanup EXIT

fail() {
    echo "FAIL: $*" >&2
    exit 1
}

request() {
    local method="$1"
    local url="$2"
    shift 2
    curl -sS -o "$BODY_FILE" -D "$HEADER_FILE" -w '%{http_code}' \
        -X "$method" "$@" "http://127.0.0.1:8080$url"
}

assert_status() {
    local expected="$1"
    local actual="$2"
    [ "$actual" = "$expected" ] || fail "expected HTTP $expected, got $actual"
}

assert_json_field() {
    local field="$1"
    local expected="$2"
    python3 - "$BODY_FILE" "$field" "$expected" <<'PY'
import json
import sys

path, field, expected = sys.argv[1], sys.argv[2], sys.argv[3]
with open(path, encoding="utf-8") as fh:
    data = json.load(fh)
actual = str(data.get(field, ""))
if actual != expected:
    raise SystemExit(f"FAIL: expected {field}={expected!r}, got {actual!r}")
PY
}

assert_json_error() {
    local expected_status="$1"
    local expected_code="$2"
    local expected_path="$3"
    python3 - "$BODY_FILE" "$expected_status" "$expected_code" "$expected_path" <<'PY'
import json
import sys

path, status, code, expected_path = sys.argv[1:5]
with open(path, encoding="utf-8") as fh:
    data = json.load(fh)
if data.get("status") != int(status):
    raise SystemExit(f"FAIL: expected JSON status {status}, got {data.get('status')!r}")
if data.get("code") != code:
    raise SystemExit(f"FAIL: expected JSON code {code!r}, got {data.get('code')!r}")
if data.get("path") != expected_path:
    raise SystemExit(f"FAIL: expected JSON path {expected_path!r}, got {data.get('path')!r}")
for field in ("message", "requestId", "timestamp"):
    if not data.get(field):
        raise SystemExit(f"FAIL: JSON error envelope missing {field}")
PY
}

assert_header() {
    local name="$1"
    local expected="$2"
    local actual
    actual="$(grep -i "^${name}:" "$HEADER_FILE" | tail -1 | cut -d: -f2- | tr -d '\r' | sed 's/^ *//')"
    [ "$actual" = "$expected" ] || fail "expected header ${name}: ${expected}, got '${actual}'"
}

assert_header_absent() {
    local name="$1"
    if grep -qi "^${name}:" "$HEADER_FILE"; then
        fail "header ${name} should be absent"
    fi
}

assert_no_header_in_body() {
    local name="$1"
    if grep -qi "\"${name}\"" "$BODY_FILE"; then
        fail "upstream received stripped header ${name}"
    fi
}

# Validate the gateway config before starting any processes.
nginx -t -q -p "$ROOT/" -c nginx.conf

# Start stub upstreams on 8081-8083.
python3 "$ROOT/tests/stub_upstream.py" >/dev/null 2>&1 &
STUB_PID=$!

for _ in $(seq 1 50); do
    if curl -fsS http://127.0.0.1:8081/ready >/dev/null 2>&1; then
        break
    fi
    sleep 0.1
done
curl -fsS http://127.0.0.1:8081/ready >/dev/null 2>&1 || fail "stub upstreams failed to start (ports 8081-8083 must be free)"

nginx -p "$ROOT/" -c nginx.conf

for _ in $(seq 1 50); do
    if curl -fsS http://127.0.0.1:8080/healthz >/dev/null 2>&1; then
        break
    fi
    sleep 0.1
done

# Gateway health and request ID.
status="$(request GET /healthz)"
assert_status 200 "$status"
assert_json_field status UP
assert_header X-Request-Id "$(grep -i '^X-Request-Id:' "$HEADER_FILE" | head -1 | cut -d: -f2- | tr -d '\r' | sed 's/^ *//')"

# Routing table.
for route in "/api/v1/auth/login:auth-service" \
             "/api/v1/users/me:auth-service" \
             "/.well-known/jwks.json:auth-service" \
             "/api/v1/home:recipe-service" \
             "/api/v1/categories:recipe-service" \
             "/api/v1/recipes:recipe-service" \
             "/api/v1/recipes/abc:recipe-service" \
             "/api/v1/favorites:interaction-service" \
             "/api/v1/favorites/abc:interaction-service" \
             "/api/v1/favorites/status?recipeIds=abc:interaction-service"; do
    path="${route%%:*}"
    service="${route##*:}"
    status="$(request GET "$path")"
    assert_status 200 "$status"
    assert_json_field service "$service"
done

# Blocking internal APIs and actuator; JSON 404 envelope.
for path in /internal /internal/users /actuator /actuator/health /v3/api-docs /v3/api-docs.yaml /swagger-ui.html /swagger-ui/index.html /api/v1/unknown; do
    status="$(request GET "$path")"
    assert_status 404 "$status"
    assert_header Content-Type application/json
    assert_json_error 404 RESOURCE_NOT_FOUND "$path"
done

# Forwarded headers, request ID propagation, and stripping X-Internal-Api-Key.
status="$(request GET /api/v1/auth/login -H 'X-Internal-Api-Key: secret' -H 'X-Request-Id: smoke-req-123')"
assert_status 200 "$status"
assert_header X-Request-Id smoke-req-123
python3 - "$BODY_FILE" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    headers = json.load(fh)["headers"]
checks = {
    "x-request-id": "smoke-req-123",
    "x-real-ip": "127.0.0.1",
    "x-forwarded-proto": "http",
}
for name, expected in checks.items():
    if headers.get(name) != expected:
        raise SystemExit(f"FAIL: upstream header {name}={headers.get(name)!r}, expected {expected!r}")
if "127.0.0.1" not in headers.get("x-forwarded-for", ""):
    raise SystemExit("FAIL: missing X-Forwarded-For client address")
if "x-internal-api-key" in headers:
    raise SystemExit("FAIL: X-Internal-Api-Key was forwarded to upstream")
PY

# CORS allowed origin and preflight.
status="$(request OPTIONS /api/v1/auth/login -H 'Origin: http://localhost:5173' -H 'Access-Control-Request-Method: POST')"
assert_status 204 "$status"
assert_header Access-Control-Allow-Origin http://localhost:5173
assert_header Access-Control-Allow-Credentials true
assert_header Access-Control-Expose-Headers X-Request-Id

# CORS disallowed origin is rejected (no Access-Control-Allow-Origin).
status="$(request GET /healthz -H 'Origin: http://evil.example')"
assert_status 200 "$status"
assert_header_absent Access-Control-Allow-Origin

# Upstream unavailable -> 503 JSON envelope.
kill "$STUB_PID" >/dev/null 2>&1 || true
wait "$STUB_PID" 2>/dev/null || true
STUB_PID=""
sleep 0.2
status="$(request GET /api/v1/auth/login)"
assert_status 503 "$status"
assert_header Content-Type application/json
assert_json_error 503 DEPENDENCY_UNAVAILABLE /api/v1/auth/login

echo "PASS: Nginx gateway smoke tests passed"
