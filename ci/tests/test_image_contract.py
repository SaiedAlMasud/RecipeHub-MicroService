import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("image_contract", Path(__file__).parents[1] / "image-contract.py")
contract = importlib.util.module_from_spec(spec)
spec.loader.exec_module(contract)


class ImageContractTest(unittest.TestCase):
    def test_report_bindings_and_presence(self):
        image = "sha256:" + "1" * 64
        raw = {"Metadata": {"ImageID": image}, "Results": [{"Packages": [{"Name": "fixture"}]}]}
        sbom = {"bomFormat": "CycloneDX", "components": [{"name": "fixture"}],
                "metadata": {"component": {"properties": [
                    {"name": "aquasecurity:trivy:ImageID", "value": image}]}}}
        contract.validate_reports(raw, sbom, image)
        with self.assertRaises(ValueError):
            contract.validate_reports(raw, sbom, "sha256:" + "2" * 64)
        with self.assertRaises(ValueError):
            contract.validate_reports(raw, dict(sbom, components=[]), image)
        with self.assertRaises(ValueError):
            contract.validate_reports(dict(raw, Results=[]), sbom, image)
