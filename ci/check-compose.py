"""Check security boundaries on normalized Compose configuration."""
import json
import re
import sys


def main(config):
    services = config["services"]
    expected = {"frontend", "gateway", "postgres", "auth-service", "recipe-service",
                "interaction-service"}
    if set(services) != expected or not config["networks"]["services"]["internal"]:
        raise ValueError("unexpected services or missing internal network")
    expected_ports = {"frontend": ("5173", 8080), "gateway": ("8080", 8080)}
    for name, service in services.items():
        if (service.get("privileged") or service.get("cap_add")
                or service.get("devices") or service.get("env_file")
                or any(service.get(key) == "host" for key in ("network_mode", "pid", "ipc"))):
            raise ValueError(f"unsupported isolation configuration for {name}")
        ports = [(str(p["published"]), p["target"]) for p in service.get("ports", [])
                 if p.get("host_ip") == "127.0.0.1" and p.get("protocol") == "tcp"]
        if ports != ([expected_ports[name]] if name in expected_ports else []) or len(ports) != len(service.get("ports", [])):
            raise ValueError(f"unexpected port exposure for {name}")
        for secret in service.get("secrets", []):
            source = secret["source"] if isinstance(secret, dict) else secret
            if source == "private_key" and name != "auth-service":
                raise ValueError("private key assigned outside auth-service")
        if name in {"postgres", "gateway"} and not re.fullmatch(
                r"[^@]+@sha256:[a-f0-9]{64}", service.get("image", "")):
            raise ValueError(f"missing pinned image for {name}")


if __name__ == "__main__":
    try:
        main(json.load(sys.stdin))
    except (ValueError, KeyError, TypeError):
        sys.exit("Compose structural validation failed")
