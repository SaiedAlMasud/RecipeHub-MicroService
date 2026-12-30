#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
if [[ "$#" -lt 2 ]]; then
    echo 'Usage: ci/docker-images.sh OUTPUT CACHE [--verify-rebuild]' >&2
    exit 2
fi
output="$1"
cache="$2"
shift 2
umask 077
work="$(mktemp -d)"
builder="recipehub-ci-${work##*.}"
cleanup() {
    local status=$?
    docker buildx rm "$builder" >/dev/null 2>&1 || { [[ "$status" != 0 ]] || status=2; }
    rm -rf -- "$work"
    exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
image="$(python3 -c 'import json; print(json.load(open("ci/toolchain.lock.json"))["docker_images"]["buildkit"])')"
docker buildx create --name "$builder" --driver docker-container --driver-opt "image=$image" >/dev/null
python3 -B ci/image-contract.py "$output" --cache "$cache" --builder "$builder" "$@"
