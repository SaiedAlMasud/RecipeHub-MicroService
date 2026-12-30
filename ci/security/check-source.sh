#!/usr/bin/env bash
set -euo pipefail
set +x
umask 077
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
if ! git diff --quiet HEAD --; then
    echo 'Security validation requires committed tracked content' >&2
    exit 2
fi
[[ "$(trivy --version | sed -n '1p')" == "Version: 0.77.0" ]] || exit 2
out="${1:-backend/target/ci-security}"
mkdir -p "$out"
rm -f -- "$out/trivy.json" "$out/semgrep.json"
mkdir -p backend/target
work="$(mktemp -d "$PWD/backend/target/source-scan.XXXXXXXX")"
temp_db=
# shellcheck disable=SC2329 # Registered as the EXIT trap below.
cleanup() {
    rm -rf -- "$work"
    if [[ -n "$temp_db" ]]; then rm -rf -- "$temp_db"; fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
snapshot="$work/source"
mkdir "$snapshot"
git archive HEAD | tar -x -C "$snapshot"
# Read the candidate from a committed checkout so the scanned bytes can be
# associated with its revision. Never pass the working tree or Docker socket.
image="$(python3 -c 'import json; print(json.load(open("ci/toolchain.lock.json"))["docker_images"]["semgrep"])')"
docker run --rm --network none --read-only --cap-drop ALL --security-opt no-new-privileges --tmpfs /tmp --user "$(id -u):$(id -g)" \
    --mount "type=bind,src=$snapshot,dst=/src,readonly" \
    --mount "type=bind,src=$PWD/ci/security/semgrep,dst=/rules,readonly" \
    --env SEMGREP_SEND_METRICS=off --env SEMGREP_ENABLE_VERSION_CHECK=0 --env HOME=/tmp \
    --workdir /src --entrypoint semgrep "$image" scan --config /rules/rules.yml \
    --metrics off --disable-version-check --disable-nosem --strict --json \
    . >"$work/semgrep.json" 2>"$work/semgrep.log"
sast_status=0
python3 -B ci/security/check-semgrep.py "$work/semgrep.json" "$out/semgrep.json" || sast_status=$?
[[ -s "$out/semgrep.json" ]] || exit 2
(
    cd "$snapshot/backend"
    ./mvnw -B -Pci-dependency-inventory \
        org.cyclonedx:cyclonedx-maven-plugin:2.9.1:makeBom \
        org.apache.maven.plugins:maven-dependency-plugin:3.10.0:tree \
        -DoutputType=json -DoutputFile=target/tree.json
) >"$work/maven.log" 2>&1
db="${TRIVY_CACHE_DIR:-$work/db}"
if [[ "$db" != "$work/db" ]]; then
    mkdir -p "$db"
    db="$(realpath "$db")"
    ln -s "$db" "$work/db"
fi
database_ready() {
    PYTHONPATH=ci/security python3 -B - "$db" "$1" "$2" "$3" <<'PYTHON'
import json, sys
from pathlib import Path
from policy import check_database
directory, name, version, hours = sys.argv[1:]
try:
    folder = Path(directory) / name
    binary = folder / ("trivy.db" if name == "db" else "trivy-java.db")
    if binary.stat().st_size == 0:
        raise ValueError()
    check_database(json.loads((folder / "metadata.json").read_text()), int(version), int(hours))
except (OSError, ValueError, KeyError, TypeError):
    sys.exit(1)
PYTHON
}
if ! database_ready db 2 24; then
    timeout --kill-after=10s 600 trivy fs --cache-dir "$db" \
        --db-repository ghcr.io/aquasecurity/trivy-db:2 --download-db-only --quiet
fi
if ! database_ready java-db 1 48; then
    temp_db="$(mktemp -d "$db/download.XXXXXXXX")"
    TMPDIR="$temp_db" GODEBUG=http2client=0 timeout --kill-after=10s 600 trivy fs \
        --cache-dir "$db" --java-db-repository public.ecr.aws/aquasecurity/trivy-java-db:1 \
        --download-java-db-only --quiet || exit 2
    rm -rf -- "$temp_db"
    temp_db=
fi
if ! database_ready db 2 24 || ! database_ready java-db 1 48; then
    echo 'Required Trivy databases are missing or stale' >&2
    exit 2
fi
scan=(--cache-dir "$db" --skip-db-update --skip-java-db-update --offline-scan --list-all-pkgs --format json --quiet)
for service in auth-service recipe-service interaction-service; do
    cp -r "$snapshot/backend/$service/target" "$work/$service"
    trivy sbom "${scan[@]}" --output "$work/$service.json" "$work/$service/bom.json"
done
trivy fs "${scan[@]}" --scanners vuln --include-dev-deps --output "$work/npm.json" "$snapshot/frontend"
(
    cd "$snapshot"
    trivy config --cache-dir "$db" --format json --quiet --output "$work/dockerfile.json" .
)
python3 -B ci/security/check_dependencies.py "$work" "$out/trivy.json"
exit "$sast_status"
