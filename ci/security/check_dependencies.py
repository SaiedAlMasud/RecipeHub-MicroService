"""Evaluate Trivy JSON using exact package inventory and exception keys."""
import json
import re
import sys
from pathlib import Path

from inventory import maven, npm, verify
from policy import SEVERITIES, blocks, check_database, exceptions


def read(path):
    return json.loads(Path(path).read_text())


def safe(value):
    if not isinstance(value, str) or not re.fullmatch(r"[\w:@/+.,~() =-]{1,255}", value):
        raise ValueError("invalid report field")
    return value


def main(directory, output):
    root = Path(directory)
    approved = exceptions(read("ci/security/exceptions.json"))
    check_database(read(root / "db/db/metadata.json"), 2, 24)
    check_database(read(root / "db/java-db/metadata.json"), 1, 48)
    result, inventory = [], {}
    for target in ("auth-service", "recipe-service", "interaction-service", "npm", "dockerfile"):
        report = read(root / (target + ".json"))
        if target == "npm":
            expected = npm(read("frontend/package-lock.json"))
        elif target == "dockerfile":
            expected = None
            if {row["Target"] for row in report["Results"]} != {"backend/Dockerfile", "frontend/Dockerfile"}:
                raise ValueError("incomplete Dockerfile scan")
        else:
            expected = maven(read(root / target / "tree.json"), read(root / target / "bom.json"))
        if expected is not None:
            inventory[target] = verify(expected, report)
        for row in report["Results"]:
            findings = row.get("Vulnerabilities", []) if expected is not None else row.get("Misconfigurations", [])
            for item in findings:
                severity = item["Severity"]
                if severity not in SEVERITIES:
                    raise ValueError("invalid Trivy severity")
                record = dict(scanner="trivy", severity=severity)
                if expected is None:
                    if item["Status"] != "FAIL":
                        continue
                    record.update(finding=safe(item["ID"]), target=safe(row["Target"]),
                                  component="Dockerfile", version="0.77.0")
                else:
                    record.update(finding=safe(item["VulnerabilityID"]), target=target,
                                  component=safe(item["PkgName"]), version=safe(item["InstalledVersion"]))
                record["blocking"] = blocks(record, approved)
                result.append(record)
    Path(output).write_text(json.dumps(dict(inventory=inventory, findings=result), indent=2) + "\n")
    return int(any(item["blocking"] for item in result))


if __name__ == "__main__":
    try:
        sys.exit(main(*sys.argv[1:]))
    except (TypeError, ValueError, OSError, KeyError):
        sys.exit("Invalid or missing security scan input")
