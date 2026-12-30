"""Allow only the reviewed DL3008 warning on the backend curl package."""
import json
import subprocess
import sys
from pathlib import Path

run = subprocess.run(
    ["hadolint", "--format", "json", "backend/Dockerfile", "frontend/Dockerfile"],
    stdout=subprocess.PIPE, check=False, text=True,
)
try:
    findings = json.loads(run.stdout)
    if not isinstance(findings, list) or run.returncode not in (0, 1) or (run.returncode != 0 and not findings):
        sys.exit(2)
    failures = 0
    for item in findings:
        file, code, line = item["file"], item["code"], int(item["line"])
        print(f"{file}:{line}: {code} ({item['level']})")
        allowed = (file == "backend/Dockerfile" and code == "DL3008"
                   and line == Path(file).read_text().splitlines().index("RUN apt-get update \\") + 1)
        failures += not allowed
except (KeyError, OSError, ValueError, TypeError):
    sys.exit(2)
sys.exit(bool(failures))
