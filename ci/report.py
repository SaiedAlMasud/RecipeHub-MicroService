#!/usr/bin/env python3
"""Create allowlisted, credential-free test report bundles from local reports."""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

MODULES = ("auth-service", "recipe-service", "interaction-service")
SAFE = re.compile(r"^[\w.$-]+$")


def sanitize_junit(source, target):
    original = ET.parse(source).getroot()
    suite = ET.Element("testsuite", name="RecipeHub sanitized tests")
    counts = {"tests": 0, "passed": 0, "failed": 0, "skipped": 0}
    identities = []
    for i, case in enumerate(original.iter("testcase"), 1):
        cls, name = case.get("classname", "test"), case.get("name", f"case-{i}")
        cls = cls if SAFE.fullmatch(cls) else "redacted-test-class"
        name = name if SAFE.fullmatch(name) else f"case-{i}"
        safe = ET.SubElement(suite, "testcase", classname=cls, name=name,
                             time=case.get("time", "0"))
        counts["tests"] += 1
        status = "passed"
        if case.find("skipped") is not None:
            ET.SubElement(safe, "skipped")
            counts["skipped"] += 1
            status = "skipped"
        elif case.find("failure") is not None or case.find("error") is not None:
            ET.SubElement(safe, "failure", message="failure details withheld from portable report")
            counts["failed"] += 1
            status = "failed"
        else:
            counts["passed"] += 1
        identities.append({"id": f"{cls}#{name}#1", "status": status})
    suite.attrib.update({"tests": str(counts["tests"]), "failures": str(counts["failed"]),
                         "errors": "0", "skipped": str(counts["skipped"])})
    Path(target).parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(suite).write(target, encoding="utf-8", xml_declaration=True)
    return counts, identities


def source_digest():
    """Hash only explicit tracked source/config paths; never read env or secret files."""
    root = Path(__file__).resolve().parent.parent
    paths = subprocess.check_output(
        ["git", "ls-files", "-z", "--", "backend", "frontend/src", "frontend/package.json",
         "frontend/package-lock.json", "frontend/vite.config.ts", "ci/test-inventory.json"],
        cwd=root, text=False).split(b"\0")
    digest = hashlib.sha256()
    for raw in sorted(x for x in paths if x):
        rel = raw.decode()
        parts = Path(rel).parts
        if any(p == "secrets" or p.startswith(".env") for p in parts):
            continue
        path = root / rel
        digest.update(raw + b"\0")
        digest.update(path.read_bytes())
    return digest.hexdigest()


def backend(partition, source_revision, backend_root, out):
    all_ids, manifest = [], {"schema_version": 1, "partition": partition,
                            "source_revision": source_revision, "source_sha256": source_digest(),
                            "run_id": os.environ.get("GITHUB_RUN_ID", "local"),
                            "run_attempt": os.environ.get("GITHUB_RUN_ATTEMPT", "local"), "modules": {}}
    for module in MODULES:
        mod = backend_root / module
        files = sorted((mod / "target/surefire-reports" / partition).glob("TEST-*.xml"))
        if not files:
            raise ValueError(f"missing {partition} test reports for {module}")
        ids, totals = [], {"tests": 0, "passed": 0, "failed": 0, "skipped": 0}
        for file in files:
            dest = out / "backend" / partition / module / "junit" / file.name
            counts, cases = sanitize_junit(file, dest)
            ids.extend(cases)
            for key in totals: totals[key] += counts[key]
        classes = {}
        for file in sorted((mod / "target/classes").rglob("*.class")):
            rel = file.relative_to(mod / "target/classes").as_posix()
            classes[rel] = hashlib.sha256(file.read_bytes()).hexdigest()
        manifest["modules"][module] = {"counts": totals, "cases": ids, "class_sha256": classes}
        all_ids.extend(ids)
        execfile = mod / f"target/jacoco/{partition}.exec"
        if execfile.is_file():
            dest = out / "backend" / partition / module / "coverage.exec"
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(execfile, dest)
    if len({x["id"] for x in all_ids}) != len(all_ids):
        raise ValueError("duplicate testcase identity in backend partition")
    dest = out / "backend" / partition / "manifest.json"
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(json.dumps(manifest, indent=2) + "\n")
    if any(v["counts"]["failed"] or v["counts"]["skipped"] for v in manifest["modules"].values()):
        return 1
    return 0


def frontend(command, cwd, out):
    result = subprocess.run(command, cwd=cwd, check=False)
    raw = cwd / "coverage/junit.raw.xml"
    safe = out / "frontend/junit.xml"
    if raw.is_file():
        counts, cases = sanitize_junit(raw, safe)
        manifest = {"schema_version": 1, "partition": "frontend", "counts": counts,
                    "cases": cases, "source_revision": git_revision(cwd),
                    "source_sha256": source_digest(),
                    "run_id": os.environ.get("GITHUB_RUN_ID", "local"),
                    "run_attempt": os.environ.get("GITHUB_RUN_ATTEMPT", "local")}
        safe.with_name("manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    elif result.returncode == 0:
        raise ValueError("Vitest succeeded without its required JUnit report")
    cov = cwd / "coverage"
    for filename in ("coverage-summary.json", "lcov.info", "index.html"):
        if (cov / filename).is_file():
            dest = out / "frontend/coverage" / filename
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(cov / filename, dest)
    return result.returncode


def git_revision(path):
    return subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=path, text=True).strip()


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="mode", required=True)
    b = sub.add_parser("backend")
    b.add_argument("--partition", choices=("unit", "integration"), required=True)
    b.add_argument("--source-revision", default=None)
    b.add_argument("--backend-root", type=Path, default=Path("backend"))
    b.add_argument("--out", type=Path, default=Path("backend/target/ci-reports"))
    f = sub.add_parser("frontend")
    f.add_argument("--out", type=Path, default=Path("target/ci-reports"))
    f.add_argument("command", nargs=argparse.REMAINDER)
    args = parser.parse_args()
    if args.mode == "backend":
        return backend(args.partition, args.source_revision or git_revision(Path.cwd()),
                       args.backend_root.resolve(), args.out.resolve())
    command = args.command[1:] if args.command and args.command[0] == "--" else args.command
    if not command: parser.error("frontend requires -- COMMAND")
    return frontend(command, Path.cwd(), args.out.resolve())


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, ET.ParseError) as exc:
        print(f"ERROR: safe test report generation failed ({type(exc).__name__})", file=sys.stderr)
        raise SystemExit(2)
