#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mkdir -p "$ROOT/logs" "$ROOT/temp"
BODY_FILE="$(mktemp)"
HEADER_FILE="$(mktemp)"
STUB_PID=""
TEMP_PREFIX=""

stop_gateway() {
    local prefix="$1"
    local pidfile="$prefix/logs/nginx.pid"
    if [ -f "$pidfile" ]; then
        local pid
        pid="$(cat "$pidfile" 2>/dev/null || true)"
        nginx -p "$prefix/" -c nginx.conf -s quit >/dev/null 2>&1 || true
        if [ -n "$pid" ]; then
            for _ in $(seq 1 50); do
                kill -0 "$pid" 2>/dev/null || break
                sleep 0.1
            done
        fi
        rm -f "$pidfile"
    fi
}

cleanup() {
    stop_gateway "$ROOT"
    if [ -n "$TEMP_PREFIX" ]; then
        stop_gateway "$TEMP_PREFIX"
        rm -rf "$TEMP_PREFIX"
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

assert_header_count() {
    local name="$1"
    local expected="$2"
    local actual
    actual="$(grep -ci "^${name}:" "$HEADER_FILE" || true)"
    [ "$actual" = "$expected" ] || fail "expected ${name} header count ${expected}, got ${actual}"
}

assert_header_absent() {
    local name="$1"
    if grep -qi "^${name}:" "$HEADER_FILE"; then
        fail "header ${name} should be absent"
    fi
}

assert_security_headers() {
    assert_header X-Content-Type-Options nosniff
    assert_header Referrer-Policy strict-origin-when-cross-origin
    assert_header X-Frame-Options DENY
    assert_header_count X-Content-Type-Options 1
    assert_header_count Referrer-Policy 1
    assert_header_count X-Frame-Options 1
}

assert_cors_headers_allowed() {
    local origin="$1"
    assert_header Access-Control-Allow-Origin "$origin"
    assert_header Access-Control-Allow-Credentials true
    assert_header Access-Control-Allow-Methods "GET, POST, PUT, PATCH, DELETE, OPTIONS"
    assert_header Access-Control-Allow-Headers "Authorization, Content-Type, X-CSRF-Header, X-Request-Id"
    assert_header Access-Control-Expose-Headers X-Request-Id
    assert_header Vary Origin
    for name in Access-Control-Allow-Origin Access-Control-Allow-Credentials \
                Access-Control-Allow-Methods Access-Control-Allow-Headers \
                Access-Control-Expose-Headers Vary; do
        assert_header_count "$name" 1
    done
}

assert_cors_headers_absent() {
    for name in Access-Control-Allow-Origin Access-Control-Allow-Credentials \
                Access-Control-Allow-Methods Access-Control-Allow-Headers \
                Access-Control-Expose-Headers; do
        assert_header_absent "$name"
    done
}

start_stub() {
    python3 "$ROOT/tests/stub_upstream.py" >/dev/null 2>&1 &
    STUB_PID=$!
    for _ in $(seq 1 50); do
        if curl -fsS http://127.0.0.1:8081/ready >/dev/null 2>&1; then
            return 0
        fi
        sleep 0.1
    done
    fail "stub upstreams failed to start (ports 8081-8083 must be free)"
}

# Validate the gateway config before starting any processes.
nginx -t -q -p "$ROOT/" -c nginx.conf

# Start stub upstreams on 8081-8083.
start_stub

nginx -p "$ROOT/" -c nginx.conf

for _ in $(seq 1 50); do
    if curl -fsS http://127.0.0.1:8080/healthz >/dev/null 2>&1; then
        break
    fi
    sleep 0.1
done

# Gateway health, request ID, and baseline security headers.
status="$(request GET /healthz)"
assert_status 200 "$status"
assert_json_field status UP
assert_header_count X-Request-Id 1
assert_header X-Request-Id "$(grep -i '^X-Request-Id:' "$HEADER_FILE" | head -1 | cut -d: -f2- | tr -d '\r' | sed 's/^ *//')"
assert_security_headers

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
    assert_header_count X-Request-Id 1
    assert_security_headers
done

# Hostile paths must still produce parseable JSON and never reflect unsafe input.
for path in '/hostile%22%3A%22injected' '/hostile%5Cpath' '/hostile%7B%22x%22%7D'; do
    status="$(request GET "$path")"
    assert_status 404 "$status"
    assert_header Content-Type application/json
    assert_json_error 404 RESOURCE_NOT_FOUND "/"
    assert_header_count X-Request-Id 1
    assert_security_headers
done

# Hostile request IDs are replaced with a gateway-generated safe ID.
status="$(request GET /api/v1/unknown -H 'X-Request-Id: hostile"id')"
assert_status 404 "$status"
assert_json_error 404 RESOURCE_NOT_FOUND /api/v1/unknown
assert_header_count X-Request-Id 1
python3 - "$BODY_FILE" "$HEADER_FILE" <<'PY'
import json
import re
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    data = json.load(fh)
with open(sys.argv[2], encoding="utf-8") as fh:
    headers = fh.read().splitlines()
request_ids = [
    line.split(":", 1)[1].strip()
    for line in headers
    if line.lower().startswith("x-request-id:")
]
if len(request_ids) != 1:
    raise SystemExit(f"FAIL: expected one X-Request-Id header, got {request_ids!r}")
request_id = request_ids[0]
if request_id != data.get("requestId"):
    raise SystemExit("FAIL: response X-Request-Id does not match JSON requestId")
if request_id == 'hostile"id' or not re.fullmatch(r"[A-Za-z0-9._:-]{1,128}", request_id):
    raise SystemExit(f"FAIL: unsafe request ID was not replaced: {request_id!r}")
PY

# Forwarded headers, request ID propagation, CORS, auth headers, and duplicate suppression.
status="$(request GET /api/v1/auth/login \
    -H 'X-Internal-Api-Key: secret' \
    -H 'X-Request-Id: smoke-req-123' \
    -H 'X-Forwarded-For: 203.0.113.9, 198.51.100.7' \
    -H 'X-Real-IP: 203.0.113.9' \
    -H 'X-Forwarded-Proto: https' \
    -H 'X-Forwarded-Host: forged.example' \
    -H 'X-Forwarded-Port: 444' \
    -H 'Forwarded: for=203.0.113.9;proto=https' \
    -H 'Origin: http://localhost:5173' \
    -H 'X-CSRF-Header: 1' \
    -H 'Authorization: Bearer smoke-token')"
assert_status 200 "$status"
assert_header X-Request-Id smoke-req-123
assert_header_count X-Request-Id 1
assert_header Cache-Control no-store
assert_header_count Cache-Control 1
assert_security_headers
assert_cors_headers_allowed http://localhost:5173
python3 - "$BODY_FILE" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as fh:
    headers = json.load(fh)["headers"]
checks = {
    "x-request-id": "smoke-req-123",
    "x-real-ip": "127.0.0.1",
    "x-forwarded-for": "127.0.0.1",
    "x-forwarded-proto": "http",
    "x-forwarded-host": "127.0.0.1",
    "x-forwarded-port": "8080",
    "origin": "http://localhost:5173",
    "x-csrf-header": "1",
    "authorization": "Bearer smoke-token",
}
for name, expected in checks.items():
    if headers.get(name) != expected:
        raise SystemExit(f"FAIL: upstream header {name}={headers.get(name)!r}, expected {expected!r}")
for stripped in ("x-internal-api-key", "forwarded"):
    if stripped in headers:
        raise SystemExit(f"FAIL: {stripped} was forwarded to upstream")
PY

# CORS preflight for the configured origin only.
status="$(request OPTIONS /api/v1/auth/login \
    -H 'Origin: http://localhost:5173' \
    -H 'Access-Control-Request-Method: POST' \
    -H 'Access-Control-Request-Headers: Authorization, X-CSRF-Header')"
assert_status 204 "$status"
assert_cors_headers_allowed http://localhost:5173
assert_header Cache-Control no-store
assert_header_count Cache-Control 1
assert_security_headers

# Disallowed or missing origins get no CORS allow headers (and are not rejected here).
for origin in 'http://evil.example' 'http://localhost:5173.evil.example' 'null'; do
    status="$(request OPTIONS /api/v1/auth/login \
        -H "Origin: $origin" \
        -H 'Access-Control-Request-Method: POST')"
    assert_status 204 "$status"
    assert_cors_headers_absent

    status="$(request GET /api/v1/auth/login -H "Origin: $origin")"
    assert_status 200 "$status"
    assert_cors_headers_absent
    assert_header Cache-Control no-store
    assert_header_count Cache-Control 1
done

# Upstream unavailable -> 503 JSON envelope, no-store on auth, and one request ID.
kill "$STUB_PID" >/dev/null 2>&1 || true
wait "$STUB_PID" 2>/dev/null || true
STUB_PID=""
sleep 0.2
status="$(request GET /api/v1/auth/login)"
assert_status 503 "$status"
assert_header Content-Type application/json
assert_json_error 503 DEPENDENCY_UNAVAILABLE /api/v1/auth/login
assert_header Cache-Control no-store
assert_header_count Cache-Control 1
assert_header_count X-Request-Id 1
assert_security_headers

# Upstream timeout -> 504 JSON envelope. Use the same config with a short test timeout.
start_stub
stop_gateway "$ROOT"
TEMP_PREFIX="$(mktemp -d)"
mkdir -p "$TEMP_PREFIX/logs" "$TEMP_PREFIX/temp"
cp "$ROOT/nginx.conf" "$TEMP_PREFIX/nginx.conf"
cp -R "$ROOT/conf.d" "$TEMP_PREFIX/conf.d"
cp -R "$ROOT/snippets" "$TEMP_PREFIX/snippets"
python3 - "$TEMP_PREFIX/snippets/timeouts.conf" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
text = path.read_text()
old = "proxy_read_timeout 30s;"
if old not in text:
    raise SystemExit(f"FAIL: expected {old!r} in {path}")
path.write_text(text.replace(old, "proxy_read_timeout 300ms;", 1))
PY
nginx -t -q -p "$TEMP_PREFIX/" -c nginx.conf
nginx -p "$TEMP_PREFIX/" -c nginx.conf
for _ in $(seq 1 50); do
    if curl -fsS http://127.0.0.1:8080/healthz >/dev/null 2>&1; then
        break
    fi
    sleep 0.1
done
status="$(request GET /api/v1/auth/slow)"
assert_status 504 "$status"
assert_header Content-Type application/json
assert_json_error 504 GATEWAY_TIMEOUT /api/v1/auth/slow
assert_header Cache-Control no-store
assert_header_count Cache-Control 1
assert_header_count X-Request-Id 1
assert_security_headers
stop_gateway "$TEMP_PREFIX"
rm -rf "$TEMP_PREFIX"
TEMP_PREFIX=""

echo "PASS: Nginx gateway smoke tests passed"
