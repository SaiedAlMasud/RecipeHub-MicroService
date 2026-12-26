#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if [ ! -f "$ROOT/.env" ]; then
    echo "ERROR: .env not found. Copy .env.example to .env and configure local values." >&2
    exit 1
fi

# Load local environment values without printing them.
set -a
# shellcheck disable=SC1091
. "$ROOT/.env"
set +a

# Use the Node.js version pinned by .nvmrc when nvm is available.
if [ -s "${NVM_DIR:-$HOME/.nvm}/nvm.sh" ]; then
    export NVM_DIR="${NVM_DIR:-$HOME/.nvm}"
    # shellcheck disable=SC1091
    . "$NVM_DIR/nvm.sh"
    nvm use >/dev/null
fi

echo "==> Backend tests"
(cd "$ROOT/backend" && ./mvnw test)

echo "==> Frontend checks"
(cd "$ROOT/frontend" && npm run lint && npm run typecheck && npm test && npm run build)

echo "==> Gateway smoke tests"
"$ROOT/infrastructure/nginx/tests/smoke.sh"

echo "PASS: All verification checks passed"
