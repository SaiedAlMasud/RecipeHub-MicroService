#!/bin/sh
set -eu

if ! printf '%s\n' "$RECIPEHUB_DOCKER_ORIGIN" | grep -Eq '^https?://[A-Za-z0-9.-]+(:[0-9]+)?$' ||
    [ "$(printf '%s' "$RECIPEHUB_DOCKER_ORIGIN" | wc -l)" -ne 0 ]; then
    echo 'RECIPEHUB_DOCKER_ORIGIN must be a single HTTP or HTTPS origin' >&2
    exit 1
fi

# shellcheck disable=SC2016 # envsubst requires the literal variable name.
envsubst '${RECIPEHUB_DOCKER_ORIGIN}' \
    < /etc/nginx/nginx.conf.template > /etc/nginx/nginx.conf
exec nginx -g 'daemon off;'
