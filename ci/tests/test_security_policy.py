import datetime as dt
import json
import tempfile
from unittest.mock import patch
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "security"))
from inventory import verify
from check_dependencies import main as dependency_gate, vulnerability
from policy import blocks, check_database, exceptions


class SecurityPolicyTest(unittest.TestCase):
    def setUp(self):
        self.today = dt.date(2026, 1, 5)
        self.finding = dict(scanner="trivy", finding="DS-SYNTHETIC",
                            component="Dockerfile", version="0.77.0", target="frontend/Dockerfile",
                            severity="HIGH")

    def test_high_critical_and_medium(self):
        for severity, expected in [("HIGH", True), ("CRITICAL", True), ("MEDIUM", False)]:
            self.assertEqual(blocks(dict(self.finding, severity=severity), set()), expected)

    def test_all_vulnerability_severities_are_reported(self):
        for target in ("auth-service", "npm", "gateway", "postgres"):
            for severity in ("LOW", "MEDIUM", "HIGH", "CRITICAL", "UNKNOWN"):
                for fixed in ("", "2.0"):
                    with self.subTest(target=target, severity=severity, fixed=fixed):
                        finding = vulnerability(dict(
                            Severity=severity, VulnerabilityID="CVE-SYNTHETIC",
                            PkgName="fixture", InstalledVersion="1.0", FixedVersion=fixed,
                        ), target)
                        self.assertFalse(finding["blocking"])
                        self.assertFalse(blocks(finding, set()))
                        self.assertEqual(finding["severity"], severity)
                        self.assertEqual(finding["fixed_version"], fixed)

    def test_exact_exception(self):
        record = dict(self.finding, id="SYNTHETIC-1", risk="fixture", justification="fixture",
                      mitigation="fixture", issue="#1", owner="fixture",
                      approved_on="2026-01-01", expires_on="2026-01-10")
        approved = exceptions([record], self.today)
        self.assertFalse(blocks(self.finding, approved))
        self.assertTrue(blocks(dict(self.finding, version="2"), approved))
        for modified in [dict(record, target="*"), dict(record, expires_on="2026-01-05"),
                         dict(record, expires_on="2026-02-02"), self.finding]:
            with self.assertRaises(ValueError):
                exceptions([modified], self.today)
        with self.assertRaises(ValueError):
            exceptions([dict(record, component="test:library")], self.today)
        with self.assertRaises(ValueError):
            exceptions([record, record], self.today)

    def test_database_and_inventory(self):
        now = dt.datetime(2026, 1, 5, tzinfo=dt.timezone.utc)
        metadata = dict(Version=2, UpdatedAt="2026-01-04T12:00:00Z",
                        NextUpdate="2026-01-05T12:00:00Z")
        check_database(metadata, 2, 24, now)
        with self.assertRaises(ValueError):
            check_database(dict(metadata, UpdatedAt="2026-01-03T00:00:00Z"), 2, 24, now)
        with self.assertRaises(ValueError):
            verify({("test:library", "1")}, {"Results": [{"Packages": []}]})

    def test_dependency_gate_preserves_findings_and_requires_reports(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            reports = {
                "ci/security/exceptions.json": [],
                "frontend/package-lock.json": {"packages": {"node_modules/fixture": {"version": "1"}}},
                str(root / "db/db/metadata.json"): {"Version": 2},
                str(root / "db/java-db/metadata.json"): {"Version": 1},
                str(root / "npm.json"): {"Results": [{"Packages": [{"Name": "fixture", "Version": "1"}],
                    "Vulnerabilities": [dict(Severity="CRITICAL", VulnerabilityID="CVE-SYNTHETIC",
                                             PkgName="fixture", InstalledVersion="1")]}]},
                str(root / "dockerfile.json"): {"Results": [
                    {"Target": "backend/Dockerfile"}, {"Target": "frontend/Dockerfile"}]},
            }
            for module in ("auth-service", "recipe-service", "interaction-service"):
                reports[str(root / module / "tree.json")] = {
                    "children": [{"groupId": "test", "artifactId": "fixture", "version": "1"}]}
                reports[str(root / module / "bom.json")] = {
                    "components": [{"group": "test", "name": "fixture", "version": "1"}]}
                reports[str(root / (module + ".json"))] = {
                    "Results": [{"Packages": [{"Name": "test:fixture", "Version": "1"}]}]}
            with patch("check_dependencies.read", side_effect=lambda path: reports[str(path)]), \
                    patch("check_dependencies.check_database"):
                out = root / "summary.json"
                self.assertEqual(dependency_gate(root, out), 0)
                finding, = json.loads(out.read_text())["findings"]
                self.assertEqual((finding["severity"], finding["fixed_version"]), ("CRITICAL", ""))
                reports[str(root / "dockerfile.json")]["Results"][0]["Misconfigurations"] = [
                    {"ID": "DS-SYNTHETIC", "Severity": "HIGH", "Status": "FAIL"}]
                self.assertEqual(dependency_gate(root, out), 1)
                del reports[str(root / "npm.json")]
                with self.assertRaises(KeyError):
                    dependency_gate(root, out)

    def test_sanitized_report_rejects_missing_and_scanner_error(self):
        import importlib.util

        spec = importlib.util.spec_from_file_location(
            "semgrep_report", Path(__file__).resolve().parents[1] / "security/check-semgrep.py")
        scanner = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(scanner)
        with tempfile.TemporaryDirectory() as directory:
            path, out = [Path(directory) / filename for filename in ("raw.json", "safe.json")]
            with self.assertRaises(FileNotFoundError):
                scanner.main(path, out)
            path.write_text(json.dumps(dict(errors=[{"message": "SYNTHETIC"}],
                                            paths={"scanned": ["src.java"]})))
            with self.assertRaises(ValueError):
                scanner.main(path, out)
            self.assertFalse(out.exists())
            path.write_text(json.dumps(dict(errors=[], paths={"scanned": ["src.java"]}, results=[
                dict(check_id="test-rule", path="src.java", start={"line": 1},
                     extra={"severity": "ERROR", "metadata": {"confidence": "HIGH"},
                            "lines": "SYNTHETIC_PAYLOAD"})
            ])))
            self.assertEqual(scanner.main(path, out), 1)
            self.assertNotIn("SYNTHETIC_PAYLOAD", out.read_text())
