#!/usr/bin/env python3
"""Compare actual Surefire testcase identities with Phase 1's full inventory."""
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def reports(root, partition):
    found = {}
    if partition == "all":
        files = list(Path(root).glob("*/target/surefire-reports/TEST-*.xml"))
    else:
        files = list(Path(root).glob(f"*/target/surefire-reports/{partition}/TEST-*.xml"))
    if not files:
        raise ValueError(f"no Surefire XML reports under {root}")
    for path in files:
        suite = ET.parse(path).getroot()
        for case in suite.iter("testcase"):
            cls, name = case.get("classname", ""), case.get("name", "")
            ident = f"{cls}#{name}#1"
            if not cls or not name or ident in found:
                raise ValueError("missing or duplicate testcase identity")
            found[ident] = "skipped" if case.find("skipped") is not None else (
                "failed" if case.find("failure") is not None or case.find("error") is not None else "passed")
    return found


def main():
    if len(sys.argv) != 3:
        raise SystemExit("usage: verify-test-inventory.py BASELINE.json BACKEND_ROOT")
    baseline = json.loads(Path(sys.argv[1]).read_text())
    expected = {case for module in baseline["modules"].values() for case in module["cases"]}
    unit, integration = reports(sys.argv[2], "unit"), reports(sys.argv[2], "integration")
    unfiltered = reports(sys.argv[2], "all")
    overlap = set(unit) & set(integration)
    missing = expected - set(unit) - set(integration)
    extra = (set(unit) | set(integration)) - expected
    if overlap or missing or extra:
        raise SystemExit(f"partition mismatch: overlap={len(overlap)}, unclassified={len(missing)}, unexpected={len(extra)}")
    bad = {k: v for k, v in (unit | integration).items() if v != "passed"}
    if bad:
        raise SystemExit(f"partition has {len(bad)} failed or skipped cases")
    if set(unfiltered) != expected or len(unfiltered) != len(expected) or any(v != "passed" for v in unfiltered.values()):
        raise SystemExit("unfiltered test identities do not match the complete partition union")
    print(f"PASS: {len(unfiltered)} unfiltered = {len(unit)} unit + {len(integration)} integration unique passing cases; 0 overlap, 0 unclassified, 0 skipped")


if __name__ == "__main__":
    main()
