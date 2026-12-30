#!/usr/bin/env bash
set -euo pipefail
set +x
umask 077
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
if ! git diff --quiet HEAD --; then
    echo 'Security validation requires committed tracked content' >&2
    exit 2
fi
[[ "$(git rev-parse --is-shallow-repository)" == false ]]
[[ "$(gitleaks version)" == "8.30.1" ]] || exit 2
out="${1:-backend/target/ci-security/secrets.json}"
mkdir -p "$(dirname "$out")"
rm -f -- "$out"
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
mkdir "$work/tracked"
git archive HEAD | tar -x -C "$work/tracked"
for scan in git dir; do
    target=("$work/tracked")
    if [[ "$scan" == git ]]; then target=(--log-opts=--all .); fi
    status=0
    gitleaks "$scan" --redact=100 --exit-code 42 --report-format json \
        --report-path "$work/$scan.json" "${target[@]}" >"$work/$scan.log" 2>&1 || status=$?
    printf '%s\n' "$status" >"$work/$scan.status"
    if [[ "$status" != 0 && "$status" != 42 ]]; then
        echo 'Gitleaks execution failed' >&2
        exit 2
    fi
    [[ -s "$work/$scan.json" ]] || exit 2
done
python3 -B - "$work" "$out" <<'PY'
import json, re, sys
from pathlib import Path
sys.path.insert(0, "ci/security")
from policy import exceptions

work, out = map(Path, sys.argv[1:])
approved = exceptions(json.loads(Path("ci/security/exceptions.json").read_text()))
report = []
for mode in ("dir", "git"):
    findings = json.loads((work / (mode + ".json")).read_text())
    status = int((work / (mode + ".status")).read_text())
    if not isinstance(findings, list) or bool(findings) != (status == 42):
        raise SystemExit(2)
    for item in findings:
        path = item["File"]
        if mode == "dir":
            path = Path(path).relative_to(work / "tracked").as_posix()
        rule = item["RuleID"]
        commit = item.get("Commit", "")
        if not re.fullmatch(r"[a-zA-Z0-9._/@-]+", path) or not re.fullmatch(r"[\w-]+", rule):
            raise SystemExit(2)
        if commit and not re.fullmatch(r"[a-f0-9]{40}", commit):
            raise SystemExit(2)
        fingerprint = item.get("Fingerprint")
        if ("gitleaks", fingerprint, rule, "8.30.1", path, "HIGH") not in approved:
            report.append(dict(scan=mode, path=path, rule=rule, commit=commit,
                               line=int(item["StartLine"])))
out.write_text(json.dumps(report, indent=2) + "\n")
sys.exit(bool(report))
PY
