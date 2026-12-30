#!/usr/bin/env python3
"""Install locked Linux AMD64 validation executables into a caller-owned directory."""
import hashlib
import json
import platform
import shutil
import subprocess
import sys
import tarfile
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BINARIES = {"actionlint": "actionlint", "shellcheck": "shellcheck",
            "hadolint": "hadolint", "gitleaks": "gitleaks", "trivy": "trivy", "cosign": "cosign"}


def download(url, filename):
    subprocess.run(["curl", "--fail", "--silent", "--show-error", "--location",
                    "--retry", "2", "--max-time", "180", "--output", filename, url], check=True)


def main(destination):
    if platform.system() != "Linux" or platform.machine() != "x86_64":
        raise SystemExit("Expected Linux AMD64")
    install = Path(destination).resolve()
    install.mkdir(parents=True, exist_ok=True)
    assets = json.loads((ROOT / "ci/toolchain.lock.json").read_text())["linux_amd64_assets"]
    with tempfile.TemporaryDirectory() as directory:
        directory = Path(directory)
        for name in ("cosign", "actionlint", "shellcheck", "hadolint", "gitleaks", "trivy"):
            asset = assets[name]
            url = asset["url"]
            archive = directory / url.split("/")[-1]
            download(url, archive)
            with archive.open("rb") as stream:
                if hashlib.file_digest(stream, "sha256").hexdigest() != asset["sha256"]:
                    raise SystemExit(f"{name}: checksum mismatch")
            if name == "trivy":
                bundle = directory / "trivy.bundle.json"
                download(url + ".sigstore.json", bundle)
                subprocess.run([install / "cosign", "verify-blob", "--bundle", bundle,
                                "--certificate-identity",
                                "https://github.com/aquasecurity/trivy/.github/workflows/reusable-release.yaml@refs/tags/v" + asset["version"],
                                "--certificate-oidc-issuer", "https://token.actions.githubusercontent.com",
                                archive], check=True)
            binary = directory / BINARIES[name]
            if url.endswith((".tar.gz", ".tar.xz")):
                with tarfile.open(archive) as content:
                    member, = (entry for entry in content.getmembers()
                               if entry.isfile() and Path(entry.name).name == BINARIES[name])
                    with content.extractfile(member) as source, binary.open("wb") as target:
                        shutil.copyfileobj(source, target)
            else:
                shutil.copyfile(archive, binary)
            binary.chmod(0o755)
            shutil.copy2(binary, install / name)
            print(f"Verified {name} {asset['version']}", flush=True)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: ci/install-validation-tools.py DESTINATION")
    main(sys.argv[1])
