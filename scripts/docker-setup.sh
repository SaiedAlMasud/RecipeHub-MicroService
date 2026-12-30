#!/usr/bin/env bash
set -euo pipefail
# Never trace generated values, even if the caller used bash -x.
set +x

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK_DIR="${1:-$ROOT}"
STATE="$WORK_DIR/.recipehub-docker"
TEMPLATE="$ROOT/infrastructure/docker/environment.example"
umask 077

if [[ ! -d "$WORK_DIR" ]]; then
    echo 'Docker setup needs an existing output directory.' >&2
    exit 1
fi

# Keep custom settings in place when setup is run again.
for filename in .env.docker.example .env.docker; do
    if [[ ! -e "$WORK_DIR/$filename" ]]; then
        (set -o noclobber; cat "$TEMPLATE" > "$WORK_DIR/$filename")
    fi
done

credentials=(
    postgres-password auth-db-password recipe-db-password interaction-db-password
    internal-api-key auth-throttle-secret private-key.pem public-jwks.json
)
if [[ -e "$STATE" ]]; then
    if [[ ! -d "$STATE" || -L "$STATE" || "$(stat -c %a "$STATE")" != 700 ]]; then
        echo 'Existing Docker credentials must be in a private directory (mode 0700).' >&2
        exit 1
    fi
    for credential in "${credentials[@]}"; do
        if [[ ! -s "$STATE/$credential" ]]; then
            echo 'Existing Docker credentials are incomplete.' >&2
            exit 1
        fi
    done
else
    STAGING="$(mktemp -d "$WORK_DIR/.recipehub-docker.XXXXXX")"
    trap 'rm -rf -- "$STAGING"' EXIT
    "$ROOT/scripts/generate-auth-keys.sh" "$STAGING" >/dev/null
    for credential in "${credentials[@]:0:6}"; do
        openssl rand -hex 32 > "$STAGING/$credential"
    done

    # Compose bind-mounts individual files into containers with different UIDs.
    # The enclosing 0700 directory protects them on the host.
    chmod 444 "$STAGING/"*
    mv -T "$STAGING" "$STATE"
fi

echo 'Local Docker configuration and credentials are ready.'
