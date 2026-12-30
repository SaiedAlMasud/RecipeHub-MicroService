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

echo "==> Secret hygiene checks"
if git ls-files --error-unmatch .env >/dev/null 2>&1; then
    echo "ERROR: .env must not be tracked" >&2
    exit 1
fi
if git ls-files secrets | grep -q .; then
    echo "ERROR: secret files under secrets/ must not be tracked" >&2
    exit 1
fi
if git ls-files | grep -E '(^|/)\.env($|\.)' | grep -qvE '(^|/)\.env\.example$'; then
    echo "ERROR: environment files containing secrets must not be tracked" >&2
    exit 1
fi
private_key_begin="-----BEGIN "
private_key_end="PRIVATE KEY-----"
# PEM labels are contiguous. A wildcard also matches Java string fragments
# concatenated at runtime for the parser and its synthetic test fixtures.
if git grep -I -E -e "${private_key_begin}[[:alnum:][:blank:]-]*$private_key_end" -- . >/dev/null; then
    echo "ERROR: private-key markers found in tracked files" >&2
    exit 1
else
    grep_status=$?
    if [ "$grep_status" -ne 1 ]; then
        echo "ERROR: private-key marker scan failed (git grep exit $grep_status)" >&2
        exit 1
    fi
fi

echo "==> Backend tests"
(cd "$ROOT/backend" && ./mvnw test)

echo "==> Frontend checks"
(cd "$ROOT/frontend" && npm run lint && npm run typecheck && npm test && npm run build)

echo "==> Gateway smoke tests"
"$ROOT/infrastructure/nginx/tests/smoke.sh"

echo "PASS: All verification checks passed"
