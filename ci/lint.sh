#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

case "${1:-}" in
    java) exec ./backend/mvnw -B -f backend/pom.xml -Pci-quality checkstyle:check ;;
    eslint) exec npm --prefix frontend run lint ;;
    typescript) exec npm --prefix frontend run typecheck ;;
    shell)
        git ls-files -z '*.sh' | xargs -0 -r shellcheck
        ;;
    dockerfile) exec python3 -B ci/hadolint.py ;;
    actions) exec actionlint ci/tests/fixtures/workflow.yml ;;
    compose)
        docker compose --env-file /dev/null config --quiet
        docker compose --env-file /dev/null config --format json | python3 -B ci/check-compose.py
        exec infrastructure/docker/nginx/test-parity.sh
        ;;
    '')
        for check in java eslint typescript shell dockerfile actions compose; do
            "$0" "$check"
        done
        ;;
    *) echo 'Usage: ci/lint.sh [java|eslint|typescript|shell|dockerfile|actions|compose]' >&2
       exit 2 ;;
esac
