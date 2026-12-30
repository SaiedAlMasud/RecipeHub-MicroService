import datetime as dt
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "security"))
from inventory import verify
from policy import blocks, check_database, exceptions


class SecurityPolicyTest(unittest.TestCase):
    def setUp(self):
        self.today = dt.date(2026, 1, 5)
        self.finding = dict(scanner="trivy", finding="CVE-SYNTHETIC",
                            component="test:library", version="1", target="auth-service",
                            severity="HIGH")

    def test_high_critical_and_medium(self):
        for severity, expected in [("HIGH", True), ("CRITICAL", True), ("MEDIUM", False)]:
            self.assertEqual(blocks(dict(self.finding, severity=severity), set()), expected)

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

    def test_sanitized_report_rejects_missing_and_scanner_error(self):
        import importlib.util
        import json
        import tempfile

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
