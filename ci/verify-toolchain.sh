#!/usr/bin/env bash
set +x
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)"
cd "$ROOT"

# A launcher option can print inherited configuration before a JVM starts.
unset JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS
exec python3 -I - <<'PY'
import json
import os
import platform
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path


def require(condition, message):
    if not condition:
        raise SystemExit(f"ERROR: {message}")


def run(*command, timeout=30):
    try:
        return subprocess.run(
            command,
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            timeout=timeout,
        ).stdout
    except (OSError, subprocess.SubprocessError):
        raise SystemExit(f"ERROR: {command[0]} verification command failed") from None


def match_version(output, pattern, label):
    match = re.search(pattern, output)
    require(match is not None, f"could not determine {label} version")
    return match[1]


def version_tuple(value):
    return tuple(int(part) for part in value.split("."))


def check_version(label, actual, expected, minimum=False):
    meets_requirement = version_tuple(actual) >= version_tuple(expected) if minimum else actual == expected
    requirement = f"at least {expected}" if minimum else expected
    require(meets_requirement, f"{label} is {actual}; expected {requirement}")
    print(f"{label} {actual}", flush=True)


missing = [
    tool for tool in ("bash", "java", "node", "npm", "docker", "nginx", "psql", "openssl", "curl",
                      "git", "sha512sum", "timeout", "install")
    if shutil.which(tool) is None
]
require(not missing, f"missing required tools: {', '.join(missing)}")
lock = json.loads(Path("ci/toolchain.lock.json").read_text())
require(lock["schema_version"] == 1, "unsupported toolchain lock schema")
project = lock["project_versions"]
runner = lock["runner"]
assets = lock["linux_amd64_assets"]
hosted_context = os.environ.get("GITHUB_ACTIONS") == "true"
os_release = platform.freedesktop_os_release()
require(platform.machine() == "x86_64", "the Phase 1 fixture targets Linux AMD64")
if hosted_context:
    require(
        (os_release.get("ID"), os_release.get("VERSION_ID")) == ("ubuntu", "24.04"),
        "the Actions job requires Ubuntu 24.04",
    )
print(f"{'Actions job' if hosted_context else 'Local'} environment: {os_release['PRETTY_NAME']}")
print(f"Hosted runner target: {runner['label']} ({runner['platform']})")

for slug, action in lock["actions"].items():
    require(re.fullmatch(r"[0-9a-f]{40}", action["commit"]), f"{slug} needs a full commit SHA")
for name, asset in assets.items():
    require(re.fullmatch(r"[0-9a-f]{64}", asset["sha256"]), f"{name} needs a SHA-256 digest")
for name, image in lock["docker_images"].items():
    require(re.fullmatch(r"[^@]+@sha256:[0-9a-f]{64}", image), f"{name} needs an image digest")

wrapper = dict(
    line.split("=", 1) for line in Path("backend/.mvn/wrapper/maven-wrapper.properties").read_text().splitlines()
    if "=" in line and not line.lstrip().startswith("#")
)
distribution = lock["maven_distribution"]
require(
    wrapper["distributionUrl"] == distribution["url"]
    and wrapper.get("distributionSha512Sum") == distribution["sha512"]
    and re.fullmatch(r"[0-9a-f]{128}", distribution["sha512"]),
    "Maven Wrapper distribution URL or SHA-512 differs from the lock",
)
check_version("Maven Wrapper", wrapper["wrapperVersion"], project["maven_wrapper"])
check_version("Java", match_version(run("java", "-version"), r'version "([^"]+)"', "Java"), project["java"])
maven = run("./backend/mvnw", "-B", "-v", timeout=90)
check_version("Maven", match_version(maven, r"Apache Maven ([\d.]+)", "Maven"), project["maven"])
check_version("Maven JVM", match_version(maven, r"Java version: ([\d.]+)", "Maven JVM"), project["java"])

pom = ET.parse("backend/pom.xml").getroot()
boot = pom.findtext("{*}parent/{*}version")
check_version("Spring Boot parent", boot, project["spring_boot"])
require(Path(".nvmrc").read_text().strip() == project["node"], ".nvmrc differs from the lock")
check_version("Node.js", run("node", "--version").strip().removeprefix("v"), project["node"])
check_version("npm", run("npm", "--version").strip(), project["npm"])
frontend = json.loads(Path("frontend/package-lock.json").read_text())["packages"]
for name, expected in lock["frontend_packages"].items():
    require(f"node_modules/{name}" in frontend, f"{name} is missing from package-lock.json")
    check_version(f"Frontend lockfile {name}", frontend[f"node_modules/{name}"]["version"], expected)

check_version("Python", platform.python_version(), runner["minimum_python"], minimum=True)
docker = run("docker", "version", "--format", "{{.Client.Version}} {{.Server.Version}}").strip().split()
require(len(docker) == 2, "could not determine Docker client and server versions")
for role, version in zip(("client", "server"), docker):
    numeric = match_version(version, r"^(\d+\.\d+\.\d+)", f"Docker {role}")
    check_version(f"Docker Engine {role}", numeric, runner["minimum_docker_engine"], minimum=True)
require(
    run("docker", "info", "--format", "{{.OSType}}/{{.Architecture}}").strip() in ("linux/x86_64", "linux/amd64"),
    "the Docker daemon needs a Linux AMD64 environment",
)
for tool, command, pattern in (
    ("compose", ("docker", "compose", "version"), r"Compose version v?([\d.]+)"),
    ("buildx", ("docker", "buildx", "version"), r"buildx v?([\d.]+)"),
):
    actual = match_version(run(*command), pattern, tool)
    check_version(f"Docker {tool}", actual, assets[tool]["version"], minimum=not hosted_context)

config = json.loads(run("docker", "compose", "--env-file", "/dev/null", "config", "--format", "json"))
images = lock["docker_images"]
for service, pin in (("postgres", "postgres"), ("gateway", "nginx")):
    require(config["services"][service]["image"] == images[pin], f"Compose {service} image differs from the lock")
frontend_dockerfile = Path("frontend/Dockerfile").read_text()
for pin in ("node", "nginx"):
    require(f"FROM {images[pin]}" in frontend_dockerfile, f"frontend {pin} image differs from the lock")
client = match_version(run("psql", "--version"), r"PostgreSQL\) ([\d.]+)", "PostgreSQL client")
check_version("PostgreSQL client", client, "16.0", minimum=True)
nginx = match_version(run("nginx", "-v"), r"nginx/([\d.]+)", "Nginx")
if hosted_context:
    package = run("dpkg-query", "-W", "-f=${Version}", "nginx").strip()
    require(package == runner["nginx_package"], "hosted Nginx package differs from the lock")
print(f"Nginx host smoke tool {nginx}")
print(f"Pinned PostgreSQL server {project['postgresql']}; probe it with ci/postgres-test.sh.")
print("Toolchain and repository pins verified. Future-stage tools are recorded as publisher metadata.")
if not hosted_context:
    print("GitHub-hosted execution remains unverified.")
PY
