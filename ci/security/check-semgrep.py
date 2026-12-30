"""Write only allowlisted Semgrep metadata and enforce the SAST gate."""
import json
import sys
from pathlib import Path

from check_dependencies import safe
from policy import blocks, exceptions


def main(source, output):
    report = json.loads(Path(source).read_text())
    if report["errors"] or not report["paths"]["scanned"]:
        raise ValueError("Semgrep scan incomplete")
    allowed = exceptions(json.loads(Path("ci/security/exceptions.json").read_text()))
    records = []
    for match in report["results"]:
        extra = match["extra"]
        high = extra["severity"] == "ERROR" and extra.get("metadata", {}).get("confidence") == "HIGH"
        record = dict(scanner="semgrep", finding=safe(match["check_id"]),
                      component="source", version="1.164.0",
                      target=safe(match["path"]), severity="HIGH" if high else "LOW")
        record["line"] = int(match["start"]["line"])
        record["blocking"] = blocks(record, allowed)
        records.append(record)
    Path(output).write_text(json.dumps(records, indent=2) + "\n")
    return int(any(record["blocking"] for record in records))


if __name__ == "__main__":
    try:
        sys.exit(main(*sys.argv[1:]))
    except (ValueError, KeyError, OSError):
        sys.exit("Invalid or missing Semgrep scan input")
