"""Validate security exceptions and evaluate normalized findings."""
import datetime as dt
import re

IDENTITY = ("scanner", "finding", "component", "version", "target", "severity")
REQUIRED = {*IDENTITY, "id", "risk", "justification", "mitigation", "issue",
            "owner", "approved_on", "expires_on"}
SCANNERS = {"trivy", "semgrep", "gitleaks", "spotbugs"}
SEVERITIES = {"LOW", "MEDIUM", "HIGH", "CRITICAL", "UNKNOWN"}


def identity(record):
    return tuple(record[key] for key in IDENTITY)


def exceptions(records, today=None):
    if not isinstance(records, list):
        raise ValueError("exception records must be an array")
    today = today or dt.datetime.now(dt.timezone.utc).date()
    keys, ids = set(), set()
    for record in records:
        if not isinstance(record, dict) or set(record) != REQUIRED or any(
            not isinstance(value, str) or not value.strip() or value != value.strip()
            for value in record.values()
        ):
            raise ValueError("incomplete security exception")
        key = identity(record)
        if (record["scanner"] not in SCANNERS or record["severity"] not in SEVERITIES
                or any(re.search(r"[\x00-\x1f*?]", item) for item in key)
                or record["target"] in {".", "/", "all"}
                or key in keys or record["id"] in ids):
            raise ValueError("invalid, broad or duplicate security exception")
        if record["scanner"] == "trivy" and record["component"] != "Dockerfile":
            raise ValueError("Trivy exceptions apply only to blocking infrastructure findings")
        if record["scanner"] == "gitleaks" and not re.fullmatch(
            r"[a-f0-9]{40}:.+:[\w-]+:[1-9][0-9]*", record["finding"]
        ):
            raise ValueError("Gitleaks exceptions require an exact historical fingerprint")
        approved, expiry = (dt.date.fromisoformat(record[k])
                            for k in ("approved_on", "expires_on"))
        if not approved <= today < expiry or (expiry - approved).days > 30:
            raise ValueError("inactive or overlong security exception")
        keys.add(key)
        ids.add(record["id"])
    return keys


def blocks(record, allowed):
    if record["scanner"] == "trivy" and record.get("category") == "vulnerability":
        return False
    return record["severity"] in {"CRITICAL", "HIGH"} and identity(record) not in allowed


def check_database(metadata, version, max_hours, now=None):
    now = now or dt.datetime.now(dt.timezone.utc)
    updated = dt.datetime.fromisoformat(metadata["UpdatedAt"].replace("Z", "+00:00"))
    next_update = dt.datetime.fromisoformat(metadata["NextUpdate"].replace("Z", "+00:00"))
    if (metadata["Version"] != version or next_update <= now
            or not dt.timedelta(0) <= now - updated <= dt.timedelta(hours=max_hours)):
        raise ValueError("unsupported, stale or invalid Trivy database")
