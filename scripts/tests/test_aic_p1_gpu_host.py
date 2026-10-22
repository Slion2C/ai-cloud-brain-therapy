import json
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "scripts"))

import aic_p1_gpu_host as host


class GpuHostProbeTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.base = Path(self.tmp.name) / "aic-p1"
        self.root = self.base / "aic-p1-test"
        self.manifest = Path(self.tmp.name) / "manifest.json"
        self.manifest.write_text(json.dumps({"encoder": {"revision": "encoder-v1"}}), encoding="utf-8")
        self.log = Path(self.tmp.name) / "service.log"
        self.log.write_text("ModuleNotFoundError: No module named 'totalsegmentator'\nShutting down\n", encoding="utf-8")

    def test_root_isolated_and_receipts_remain_blocked(self):
        def fake_command(argv, timeout=5):
            if argv[0] == "nvidia-smi":
                return {"returnCode": 0, "stdout": "NVIDIA\n", "stderr": ""}
            if argv[0] == "docker":
                return {"returnCode": 127, "stdout": "", "stderr": "not found"}
            return {"returnCode": 0, "stdout": "LISTEN\n", "stderr": ""}

        with patch.object(host, "command", side_effect=fake_command), \
             patch.object(host, "module_status", return_value={
                 "torch": {"available": True}, "fastapi": {"available": True},
                 "uvicorn": {"available": True}, "totalsegmentator": {"available": False},
                 "tenacity": {"available": False},
             }), patch.object(host, "endpoint", return_value="CONNECTION_REFUSED"):
            result = host.probe(self.root, "aic-p1-test", "aic-p1-parent", "binding", "example", 44277,
                                self.manifest, self.log, self.base, "expected-encoder", "pipeline-v1",
                                {"cohortSha256": "c", "gallerySha256": "g", "candidatePoolSha256": "p"})
        self.assertEqual(result["status"], "BLOCKED")
        self.assertIn("GPU_ENDPOINT_UNAVAILABLE", result["blockers"])
        self.assertIn("PYTHON_DEPENDENCY_MISSING:totalsegmentator", result["blockers"])
        connection = json.loads((self.root / "gpu-connection.json").read_text())
        self.assertEqual(connection["bindingChecks"]["preprocessingStatus"], "UNVERIFIED")
        self.assertIn("PREPROCESSING_VERSION_MISMATCH_OR_UNBOUND", result["blockers"])
        self.assertEqual(json.loads((self.root / "infer-smoke.json").read_text())["newModelCalls"], 0)

    def test_correction_preserves_original_and_supersedes_by_hash(self):
        with patch.object(host, "command", return_value={"returnCode": 0, "stdout": "GPU", "stderr": ""}), \
             patch.object(host, "module_status", return_value={name: {"available": True} for name in host.REQUIRED_MODULES}), \
             patch.object(host, "endpoint", return_value="CONNECTION_REFUSED"):
            host.probe(self.root, "aic-p1-test", "aic-p1-parent", "binding", "example", 44277, self.manifest, self.log,
                       self.base, "expected-encoder", "pipeline-v1", {}, correction=False)
            original_hash = host.sha(self.root / "gpu-connection.json")
            host.probe(self.root, "aic-p1-test", "aic-p1-parent", "binding", "example", 44277, self.manifest, self.log,
                       self.base, "expected-encoder", "pipeline-v1", {}, correction=True)
        correction = json.loads((self.root / "gpu-connection-correction.json").read_text())
        self.assertEqual(correction["supersedesSha256"], original_hash)
        self.assertEqual(correction["bindingChecks"]["preprocessingStatus"], "UNVERIFIED")
        self.assertTrue((self.root / "gpu-connection.json").is_file())

    def test_root_cannot_escape_private_gpu_host_directory(self):
        with self.assertRaisesRegex(ValueError, "GPU_HOST_PRIVATE_ROOT_REQUIRED"):
            host.safe_root(Path(self.tmp.name) / "other" / "aic-p1-test", self.base)

    def test_seal_and_archive_include_only_allowlisted_receipts(self):
        with patch.object(host, "command", return_value={"returnCode": 0, "stdout": "GPU", "stderr": ""}), \
             patch.object(host, "module_status", return_value={name: {"available": True} for name in host.REQUIRED_MODULES}), \
             patch.object(host, "endpoint", return_value="CONNECTION_REFUSED"):
            host.probe(self.root, "aic-p1-test", "aic-p1-parent", "binding", "example", 44277, self.manifest, self.log,
                       self.base, "expected-encoder", "pipeline-v1", {}, correction=False)
            host.probe(self.root, "aic-p1-test", "aic-p1-parent", "binding", "example", 44277, self.manifest, self.log,
                       self.base, "expected-encoder", "pipeline-v1", {}, correction=True)
            host.record_limitations(self.root, self.base)
        self.assertEqual(host.seal(self.root, self.base)["fileCount"], 6)
        receipt = host.archive(self.root, self.base)
        archive = self.base / (self.root.name + "-private.tar.gz")
        self.assertEqual(receipt["status"], "ARCHIVED")
        if os.name != "nt":
            self.assertEqual(archive.stat().st_mode & 0o777, 0o600)

    def test_receipts_are_immutable(self):
        with patch.object(host, "command", return_value={"returnCode": 0, "stdout": "GPU", "stderr": ""}), \
             patch.object(host, "module_status", return_value={name: {"available": True} for name in host.REQUIRED_MODULES}), \
             patch.object(host, "endpoint", return_value="TCP_CONNECTED"):
            host.probe(self.root, "aic-p1-test", "aic-p1-parent", "binding", "example", 44277, None, None,
                       self.base, "expected-encoder", "pipeline-v1", {})
            with self.assertRaisesRegex(ValueError, "GPU_HOST_RECEIPT_ALREADY_EXISTS"):
                host.probe(self.root, "aic-p1-test", "aic-p1-parent", "binding", "example", 44277, None, None,
                           self.base, "expected-encoder", "pipeline-v1", {})


if __name__ == "__main__":
    unittest.main()
