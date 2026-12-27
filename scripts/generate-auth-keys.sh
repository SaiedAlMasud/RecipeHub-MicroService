#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROTATE=0
OUT_DIR=""

usage() {
    cat <<'EOF'
Usage: scripts/generate-auth-keys.sh [--rotate] [output-directory]

Generates an RSA 2048-bit PKCS#8 private key and a public-only JWKS containing
the new current key. With --rotate, existing public keys in the JWKS are
preserved as accepted previous keys.

Default output directory: <repository>/secrets/auth (gitignored).
The script never prints private key material.
EOF
}

for arg in "$@"; do
    case "$arg" in
        --rotate)
            ROTATE=1
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        --*)
            echo "ERROR: unknown option: $arg" >&2
            usage >&2
            exit 2
            ;;
        *)
            if [[ -n "$OUT_DIR" ]]; then
                echo "ERROR: only one output directory may be provided" >&2
                exit 2
            fi
            OUT_DIR="$arg"
            ;;
    esac
done

OUT_DIR="${OUT_DIR:-$ROOT/secrets/auth}"
command -v openssl >/dev/null 2>&1 || {
    echo "ERROR: openssl is required" >&2
    exit 1
}
command -v python3 >/dev/null 2>&1 || {
    echo "ERROR: python3 is required" >&2
    exit 1
}

OUT_REAL="$(python3 -c 'import os, sys; print(os.path.realpath(sys.argv[1]))' "$OUT_DIR")"
ROOT_REAL="$(cd "$ROOT" && pwd -P)"

case "$OUT_REAL/" in
    */src/main/resources/*)
        echo "ERROR: refusing to write key material under src/main/resources: $OUT_DIR" >&2
        exit 1
        ;;
esac

if [[ "$OUT_REAL/" == "$ROOT_REAL/"* ]]; then
    if ! git -C "$ROOT" check-ignore -q "$OUT_REAL/private-key.pem" \
            || ! git -C "$ROOT" check-ignore -q "$OUT_REAL/public-jwks.json"; then
        echo "ERROR: refusing to write key material to a directory not ignored by git: $OUT_DIR" >&2
        exit 1
    fi
fi

mkdir -p "$OUT_REAL"

PRIVATE_KEY_PATH="$OUT_REAL/private-key.pem"
JWKS_PATH="$OUT_REAL/public-jwks.json"
if [[ -e "$PRIVATE_KEY_PATH" || -e "$JWKS_PATH" ]]; then
    if [[ "$ROTATE" -ne 1 ]]; then
        echo "ERROR: key files already exist in $OUT_DIR; use --rotate to add a new signing key" >&2
        exit 1
    fi
fi

chmod 700 "$OUT_REAL"
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/recipehub-auth-keys.XXXXXX")"
trap 'rm -rf "$TMP_DIR"' EXIT
chmod 700 "$TMP_DIR"
umask 077

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 \
    -out "$TMP_DIR/private-key.pem" >/dev/null 2>&1
openssl pkey -in "$TMP_DIR/private-key.pem" -pubout -outform DER \
    -out "$TMP_DIR/public-key.der" >/dev/null 2>&1

KID="$(python3 - "$TMP_DIR/public-key.der" "$TMP_DIR/public-jwks.json" "$JWKS_PATH" "$ROTATE" <<'PY'
import base64
import hashlib
import json
import sys
from pathlib import Path

der_path, new_jwks_path, existing_jwks_path, rotate = sys.argv[1:5]


def read_tlv(data, offset):
    if offset >= len(data):
        raise ValueError("truncated DER")
    tag = data[offset]
    offset += 1
    if offset >= len(data):
        raise ValueError("truncated DER")
    length = data[offset]
    offset += 1
    if length & 0x80:
        count = length & 0x7F
        if count == 0 or offset + count > len(data):
            raise ValueError("invalid DER length")
        length = int.from_bytes(data[offset:offset + count], "big")
        offset += count
    end = offset + length
    if end > len(data):
        raise ValueError("truncated DER value")
    return tag, data[offset:end], end


def b64u(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def int_b64u(value):
    raw = value.to_bytes((value.bit_length() + 7) // 8 or 1, "big")
    return b64u(raw)


spki = Path(der_path).read_bytes()
tag, spki_body, end = read_tlv(spki, 0)
if tag != 0x30 or end != len(spki):
    raise ValueError("unexpected public key encoding")
tag, _algorithm, offset = read_tlv(spki_body, 0)
if tag != 0x30:
    raise ValueError("unexpected public key algorithm")
tag, bit_string, _ = read_tlv(spki_body, offset)
if tag != 0x03 or not bit_string or bit_string[0] != 0:
    raise ValueError("unexpected public key bit string")
tag, rsa_public_key, _ = read_tlv(bit_string[1:], 0)
if tag != 0x30:
    raise ValueError("unexpected RSA public key encoding")
tag, modulus_bytes, offset = read_tlv(rsa_public_key, 0)
if tag != 0x02:
    raise ValueError("missing RSA modulus")
tag, exponent_bytes, _ = read_tlv(rsa_public_key, offset)
if tag != 0x02:
    raise ValueError("missing RSA exponent")
modulus = int.from_bytes(modulus_bytes, "big")
exponent = int.from_bytes(exponent_bytes, "big")
n = int_b64u(modulus)
e = int_b64u(exponent)
thumbprint_input = json.dumps(
    {"e": e, "kty": "RSA", "n": n},
    separators=(",", ":"),
    sort_keys=True,
).encode("ascii")
kid = b64u(hashlib.sha256(thumbprint_input).digest())
new_jwk = {
    "kty": "RSA",
    "use": "sig",
    "alg": "RS256",
    "kid": kid,
    "n": n,
    "e": e,
}
keys = [new_jwk]
existing_path = Path(existing_jwks_path)
if rotate == "1" and existing_path.exists():
    existing = json.loads(existing_path.read_text(encoding="utf-8"))
    existing_keys = existing.get("keys", [])
    if not isinstance(existing_keys, list):
        raise ValueError("existing JWKS keys must be a list")
    for existing_key in existing_keys:
        if not isinstance(existing_key, dict):
            raise ValueError("existing JWKS key must be an object")
        if existing_key.get("kid") == kid:
            continue
        keys.append(existing_key)
Path(new_jwks_path).write_text(
    json.dumps({"keys": keys}, indent=2) + "\n",
    encoding="utf-8",
)
print(kid)
PY
)"

install -m 600 "$TMP_DIR/private-key.pem" "$PRIVATE_KEY_PATH"
install -m 600 "$TMP_DIR/public-jwks.json" "$JWKS_PATH"

echo "Generated JWT signing key in: $OUT_REAL"
echo "Current kid: $KID"
echo "Set AUTH_JWT_PRIVATE_KEY_PATH=$PRIVATE_KEY_PATH"
echo "Set AUTH_JWT_PUBLIC_JWKS_PATH=$JWKS_PATH"
if [[ "$ROTATE" -eq 1 ]]; then
    echo "Previous public keys were preserved in: $JWKS_PATH"
fi
