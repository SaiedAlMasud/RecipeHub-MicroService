"""Run one lint command and write status without copying raw diagnostics."""
import json
import subprocess
import sys
import time
from pathlib import Path


def main():
    check = sys.argv[1]
    if check not in {"java", "eslint", "typescript", "shell", "dockerfile", "actions", "compose"}:
        raise SystemExit("Select a supported lint check")
    report = Path("backend/target/ci-quality") / f"{check}.json"
    report.parent.mkdir(parents=True, exist_ok=True)
    report.unlink(missing_ok=True)
    start = time.monotonic()
    status = subprocess.run(["./ci/lint.sh", check], check=False).returncode
    report.write_text(json.dumps(dict(check=check, status=status,
                                      elapsed_seconds=round(time.monotonic() - start, 3))) + "\n")
    return status


if __name__ == "__main__":
    sys.exit(main())
