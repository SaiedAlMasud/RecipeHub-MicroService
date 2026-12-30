#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
LOCAL="$ROOT/infrastructure/nginx"
DOCKER="$ROOT/infrastructure/docker/nginx"

# Compare all route directives, including their order, shared snippets and errors.
diff -u "$LOCAL/conf.d/recipehub.conf" <(
    sed -e '/^    zone \(auth\|recipe\|interaction\)_service 64k;$/d' \
        -e 's/server auth-service:8081 resolve;/server 127.0.0.1:8081;/' \
        -e 's/server recipe-service:8082 resolve;/server 127.0.0.1:8082;/' \
        -e 's/server interaction-service:8083 resolve;/server 127.0.0.1:8083;/' \
        -e 's/listen 8080;/listen 127.0.0.1:8080;/' \
        "$DOCKER/conf.d/recipehub.conf"
)
diff -u "$LOCAL/nginx.conf" <(
    # shellcheck disable=SC2016 # Match the literal template placeholder.
    sed -e '/^    resolver 127[.]0[.]0[.]11 valid=5s ipv6=off;$/d' \
        -e 's|/var/run/nginx.pid|logs/nginx.pid|' \
        -e 's|/dev/stderr|logs/error.log|' \
        -e 's|/dev/stdout|logs/access.log|' \
        -e 's|/var/cache/nginx/|temp/|' \
        -e 's|${RECIPEHUB_DOCKER_ORIGIN}|http://localhost:5173|' \
        "$DOCKER/nginx.conf.template"
)
echo 'PASS: Docker and local Nginx routing and blocking rules match'
