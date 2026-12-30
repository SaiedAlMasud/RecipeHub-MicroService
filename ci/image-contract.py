#!/usr/bin/env python3
"""Build and scan the exact locally loaded Linux AMD64 images."""
import argparse
import collections
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "ci/security"))
from check_dependencies import vulnerability
from policy import check_database, exceptions

BACKENDS = {"auth-service": 8081, "recipe-service": 8082, "interaction-service": 8083}
APPS = (*BACKENDS, "frontend")
PINS = ("gateway", "postgres")
DIGEST = re.compile(r"sha256:[0-9a-f]{64}")


def run(*args, **kwargs):
    return subprocess.run(args, cwd=ROOT, check=True, **kwargs)


def output(*args):
    return run(*args, stdout=subprocess.PIPE, text=True).stdout.strip()


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read(path):
    return json.loads(path.read_text())


def write(path, data):
    temporary = path.with_suffix(".tmp")
    temporary.write_text(json.dumps(data, indent=2) + "\n")
    temporary.replace(path)


def inspect(ref, expected=None):
    image, = json.loads(output("docker", "image", "inspect", ref))
    identity = image["Id"]
    require(DIGEST.fullmatch(identity) and (expected is None or expected == identity), "Image ID mismatch")
    require((image["Os"], image["Architecture"]) == ("linux", "amd64"), "Unexpected image platform")
    return identity, image["Size"]


def build(service, sha, out, lock, builder):
    tag = f"recipehub-ci/{service}:{sha}"
    with tempfile.TemporaryDirectory(prefix="image-build-", dir=out) as directory:
        scratch = Path(directory)
        # Use the immutable Git snapshot and avoid all untracked local credentials.
        archive = scratch / "source.tar"
        with archive.open("wb") as file:
            run("git", "archive", sha, stdout=file)
        source = scratch / "source"
        source.mkdir()
        run("tar", "-xf", archive, "-C", source)
        context = source / "backend" if service in BACKENDS else source
        dockerfile = context / "Dockerfile" if service in BACKENDS else source / "frontend/Dockerfile"
        require(dockerfile.is_file(), "Dockerfile missing")
        # The normal Dockerfiles use an external syntax directive. CI uses
        # the bundled frontend from its digest-pinned BuildKit container.
        original = dockerfile.read_text()
        directive, separator, body = original.partition("\n")
        require(separator and directive == "# syntax=docker/dockerfile:1",
                "Unexpected Dockerfile syntax directive")
        dockerfile.write_text(body)
        args = ["--build-arg",
                f"SOURCE_DATE_EPOCH={output('git', 'show', '-s', '--format=%ct', sha)}"]
        if service in BACKENDS:
            args += ["--build-arg", f"SERVICE={service}", "--build-arg",
                     f"SERVICE_PORT={BACKENDS[service]}", "--build-arg",
                     f"MAVEN_IMAGE={lock['docker_images']['backend_builder']}", "--build-arg",
                     f"JRE_IMAGE={lock['docker_images']['backend_runtime']}"]
        start = time.monotonic()
        run("docker", "buildx", "build", "--builder", builder, "--platform", "linux/amd64", "--load",
            "--provenance=false", "--metadata-file", scratch / "metadata.json",
            "--file", dockerfile, "--tag", tag, *args,
            context)
        metadata = read(scratch / "metadata.json")
        manifest = metadata.get("containerimage.digest", "")
        config = metadata.get("containerimage.config.digest", "")
        require(DIGEST.fullmatch(manifest), "Missing Buildx manifest digest")
        identity, size = inspect(tag)
        require(identity == manifest or (DIGEST.fullmatch(config) and identity == config),
                "Loaded image does not match the Buildx manifest or config digest")
        return dict(service=service, ref=tag, image_id=identity, bytes=size,
                    build_seconds=round(time.monotonic() - start, 2))


def pull_pin(service, compose, lock):
    ref = compose["services"][service]["image"]
    require(ref == lock["docker_images"]["nginx" if service == "gateway" else service],
            f"{service}: Compose pin differs from toolchain lock")
    index = json.loads(output("docker", "buildx", "imagetools", "inspect", "--raw", ref))
    matches = [m["digest"] for m in index["manifests"]
               if m["platform"]["os"] == "linux" and m["platform"]["architecture"] == "amd64"]
    digest, = matches
    require(DIGEST.fullmatch(digest), "Invalid platform manifest digest")
    platform_ref = ref.split("@")[0] + "@" + digest
    run("docker", "pull", "--platform", "linux/amd64", platform_ref)
    identity, size = inspect(platform_ref)
    return dict(service=service, ref=platform_ref, compose_ref=ref, image_id=identity, bytes=size)


def validate_reports(raw, sbom, identity):
    require(raw["Metadata"]["ImageID"] == identity, "Trivy scanned a different image")
    require(isinstance(raw["Results"], list) and any(r.get("Packages") for r in raw["Results"]),
            "Missing Trivy image inventory")
    require(sbom["bomFormat"] == "CycloneDX" and bool(sbom["components"]), "Missing CycloneDX inventory")
    properties = sbom["metadata"]["component"]["properties"]
    require(any(p["name"] == "aquasecurity:trivy:ImageID" and p["value"] == identity
                for p in properties), "SBOM image ID mismatch")


def scan(image, out, cache):
    identity = image["image_id"]
    inspect(image["ref"], identity)
    with tempfile.TemporaryDirectory(prefix="image-scan-", dir=out) as directory:
        scratch = Path(directory)
        common = ["trivy", "image", "--cache-dir", cache, "--skip-db-update", "--skip-java-db-update",
                  "--offline-scan", "--image-src", "docker", "--quiet"]
        start = time.monotonic()
        run(*common, "--scanners", "vuln,secret", "--list-all-pkgs", "--format", "json",
            "--output", scratch / "scan.json", identity)
        run(*common, "--scanners", "vuln", "--format", "cyclonedx", "--output", scratch / "sbom.json", identity)
        raw, sbom = read(scratch / "scan.json"), read(scratch / "sbom.json")
        validate_reports(raw, sbom, identity)
        inspect(image["ref"], identity)
        findings = [vulnerability(item, image["service"]) for result in raw["Results"]
                    for item in result.get("Vulnerabilities", [])]
        secret_count = sum(len(result.get("Secrets", [])) for result in raw["Results"])
        report = dict(image=image, findings=findings, secret_count=secret_count,
                      severities=collections.Counter(item["severity"] for item in findings),
                      scan_seconds=round(time.monotonic() - start, 2))
        # Trivy's CycloneDX document may contain image environment and history.
        # Retain the package inventory and image identity without image config.
        component = sbom["metadata"]["component"]
        component["properties"] = [p for p in component["properties"] if p["name"] == "aquasecurity:trivy:ImageID"]
        write(out / f"{image['service']}.sbom.json", sbom)
        write(out / f"{image['service']}.vulnerabilities.json", report)
        return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("output", type=Path)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--verify-rebuild", action="store_true")
    parser.add_argument("--builder", required=True, help="Buildx builder using the locked BuildKit image")
    args = parser.parse_args()
    out, cache = args.output.resolve(), args.cache.resolve()
    out.mkdir(mode=0o700, parents=True, exist_ok=True)
    require(not any(out.iterdir()), "Use a new empty report directory")
    sha = output("git", "rev-parse", "HEAD")
    require(not output("git", "status", "--porcelain", "--untracked-files=no"), "Commit tracked changes before scanning")
    lock = read(ROOT / "ci/toolchain.lock.json")
    require(output("trivy", "--version").splitlines()[0] == "Version: 0.77.0", "Unexpected Trivy version")
    exceptions(read(ROOT / "ci/security/exceptions.json"))
    compose = json.loads(output("docker", "compose", "--env-file", "/dev/null", "config", "--format", "json"))
    images = []
    for service in (*APPS, *PINS):
        image = build(service, sha, out, lock, args.builder) if service in APPS else pull_pin(service, compose, lock)
        if args.verify_rebuild and service in APPS:
            repeated = build(service, sha, out, lock, args.builder)
            require(repeated["image_id"] == image["image_id"], f"{service}: repeated build has a different image ID")
            image["repeat_build_seconds"] = repeated["build_seconds"]
        image["source_sha"] = sha
        images.append(image)
    for name, file, schema, hours in (("db", "trivy.db", 2, 24), ("java-db", "trivy-java.db", 1, 48)):
        require((cache / name / file).stat().st_size > 0, "Missing database content")
        check_database(read(cache / name / "metadata.json"), schema, hours)
    reports = []
    for image in images:
        service = image["service"]
        report = scan(image, out, cache)
        reports.append(dict(service=service, image_id=image["image_id"], severities=report["severities"],
                            secret_count=report["secret_count"], scan_seconds=report["scan_seconds"]))
    write(out / "summary.json", dict(source_sha=sha, platform="linux/amd64", images=reports))
    return int(any(report["secret_count"] for report in reports))


if __name__ == "__main__":
    os.umask(0o077)
    try:
        sys.exit(main())
    except (OSError, ValueError, KeyError, TypeError, subprocess.CalledProcessError) as error:
        detail = str(error) if type(error) is ValueError else type(error).__name__
        print(f"Image validation failed: {detail}", file=sys.stderr)
        sys.exit(2)
