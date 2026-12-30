#!/usr/bin/env bash
set -euo pipefail
set +x
umask 077

if [[ "$#" -ne 3 ]]; then
    echo 'Usage: ci/merge-coverage.sh UNIT_REPORT_ROOT INTEGRATION_REPORT_ROOT FRONTEND_COVERAGE_DIR' >&2
    exit 64
fi
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)"
UNIT_ROOT="$(realpath "$1")"
INTEGRATION_ROOT="$(realpath "$2")"
FRONTEND="$(realpath "$3")"
LOCK="$ROOT/ci/toolchain.lock.json"
TMP="$(mktemp -d "${TMPDIR:-/tmp}/recipehub-jacoco.XXXXXXXX")"
trap 'rm -rf -- "$TMP"' EXIT

python3 - "$LOCK" "$TMP/jacoco.zip" <<'PY'
import hashlib, json, pathlib, sys, urllib.request
lock=json.load(open(sys.argv[1]))['linux_amd64_assets']['jacoco']
path=pathlib.Path(sys.argv[2])
urllib.request.urlretrieve(lock['url'], path)
actual=hashlib.sha256(path.read_bytes()).hexdigest()
if actual != lock['sha256']:
    raise SystemExit('JaCoCo CLI checksum mismatch')
with __import__('zipfile').ZipFile(path) as z:
    matches=[n for n in z.namelist() if n.endswith('/lib/jacococli.jar') or n == 'lib/jacococli.jar']
    if len(matches) != 1: raise SystemExit('JaCoCo CLI archive layout mismatch')
    pathlib.Path(sys.argv[2] + '.jar').write_bytes(z.read(matches[0]))
PY
CLI="$TMP/jacoco.zip.jar"
BACKEND="$ROOT/backend"
OUT="$BACKEND/target/ci-coverage"
mkdir -p "$OUT"

# The report job must derive its class files from this checkout, not transfer
# compiled classes from either test runner.
"$ROOT/backend/mvnw" -B -f "$BACKEND/pom.xml" -DskipTests compile >/dev/null

python3 - "$UNIT_ROOT" "$INTEGRATION_ROOT" "$BACKEND" "$ROOT/frontend/target/ci-reports/frontend" <<'PY'
import hashlib, json, pathlib, subprocess, sys
unit, integ, backend, front_root = map(pathlib.Path, sys.argv[1:])
u=json.loads((unit/'backend/unit/manifest.json').read_text())
i=json.loads((integ/'backend/integration/manifest.json').read_text())
front=json.loads((front_root/'manifest.json').read_text())
if any(m['source_revision'] != u['source_revision'] or m['source_sha256'] != u['source_sha256'] or
       m['run_id'] != u['run_id'] or m['run_attempt'] != u['run_attempt']
       for m in (i, front)):
    raise SystemExit('coverage partitions came from different source revisions, source trees, or workflow runs')
for mod in ('auth-service','recipe-service','interaction-service'):
    expected=u['modules'][mod]['class_sha256']
    if expected != i['modules'][mod]['class_sha256']:
        raise SystemExit(f'coverage class fingerprint mismatch between partitions: {mod}')
    actual={p.relative_to(backend/mod/'target/classes').as_posix():hashlib.sha256(p.read_bytes()).hexdigest()
        for p in (backend/mod/'target/classes').rglob('*.class')}
    if actual != expected:
        raise SystemExit(f'checked-out compiled class fingerprint mismatch: {mod}')
print('PASS: coverage partitions share a source revision/tree and exact compiled class fingerprints')
PY

for module in auth-service recipe-service interaction-service; do
    unit="$UNIT_ROOT/backend/unit/$module/coverage.exec"
    integration="$INTEGRATION_ROOT/backend/integration/$module/coverage.exec"
    [[ -s "$unit" && -s "$integration" ]] || { echo "missing coverage data for $module" >&2; exit 1; }
    mkdir -p "$OUT/$module/html"
    java -jar "$CLI" merge "$unit" "$integration" --destfile "$OUT/$module/merged.exec" >/dev/null
    java -jar "$CLI" report "$OUT/$module/merged.exec" \
        --classfiles "$BACKEND/$module/target/classes" --sourcefiles "$BACKEND/$module/src/main/java" \
        --xml "$OUT/$module/jacoco.xml" --html "$OUT/$module/html" \
        --name "$module" >/dev/null
done

[[ -s "$FRONTEND/coverage-summary.json" && -s "$FRONTEND/lcov.info" && -s "$FRONTEND/index.html" ]] || {
    echo 'frontend coverage report contract incomplete' >&2; exit 1;
}
mkdir -p "$OUT/aggregate/html"
args=(report "$OUT/auth-service/merged.exec" "$OUT/recipe-service/merged.exec" "$OUT/interaction-service/merged.exec")
for module in auth-service recipe-service interaction-service; do
    args+=(--classfiles "$BACKEND/$module/target/classes" --sourcefiles "$BACKEND/$module/src/main/java")
done
java -jar "$CLI" "${args[@]}" --xml "$OUT/aggregate/jacoco.xml" \
    --html "$OUT/aggregate/html" --name 'RecipeHub backend aggregate' >/dev/null
python3 - "$OUT" <<'PY'
import pathlib, sys, xml.etree.ElementTree as ET
root=pathlib.Path(sys.argv[1])
for path in [*root.glob('*/jacoco.xml'), root/'aggregate/jacoco.xml']:
    xml=ET.parse(path).getroot()
    lines=xml.find("counter[@type='LINE']")
    branches=xml.find("counter[@type='BRANCH']")
    if lines is None or int(lines.attrib['covered']) <= 0 or branches is None:
        raise SystemExit(f'invalid or empty coverage report: {path.name}')
print('PASS: per-service and aggregate JaCoCo XML/HTML reports contain execution data')
PY
