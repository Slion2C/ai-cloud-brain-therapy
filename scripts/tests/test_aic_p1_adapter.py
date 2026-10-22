import json
import sys
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "scripts"))

from aic_p0.core import digest, file_sha, write
from aic_p1.adapter import validate
from test_aic_p1_workflow import frozen


class P1AdapterValidationTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name) / "run"
        self.root.mkdir()
        self.run, self.cohort = frozen(self.root)
        self.adapter_root = Path(self.tmp.name) / "handoff"
        self.adapter_root.mkdir()
        self.executable = self.adapter_root / "adapter"
        self.executable.write_bytes(b"adapter")
        self.input = self.adapter_root / "roi.bin"
        self.input.write_bytes(b"authorized-roi")
        self.adapter = self.adapter_root / "adapter.json"
        write(self.adapter, {
            "schema": "aic-p1-gpu-adapter-v1",
            "bindingSha256": self.run["bindingSha256"],
            "verifiedGpu": True,
            "tokenVerified": True,
            "modelRevision": "revision",
            "preprocessing": "pipeline",
            "executable": "adapter",
            "executableSha256": file_sha(self.executable),
            "arguments": [],
            "rois": [{"caseId": q["caseId"], "sourceSha256": q["sourceSha256"],
                       "input": "roi.bin", "inputSha256": file_sha(self.input)}
                      for q in self.cohort["queries"]],
        })

    def test_valid_handoff_is_ready_without_dispatch(self):
        result = validate(self.adapter, self.root)
        self.assertEqual(result["status"], "LEGACY_HANDOFF_RUNTIME_UNVERIFIED")
        self.assertEqual(result["roiCount"], 2)

    def test_secret_and_path_tampering_are_rejected(self):
        config = json.loads(self.adapter.read_text())
        config["arguments"] = ["--token", "secret-value"]
        write(self.adapter, config)
        with self.assertRaisesRegex(ValueError, "SECRET"):
            validate(self.adapter, self.root)

        config["arguments"] = []
        config["rois"][0]["input"] = "../outside.bin"
        write(self.adapter, config)
        with self.assertRaisesRegex(ValueError, "PATH_OUTSIDE_PRIVATE_ROOT"):
            validate(self.adapter, self.root)

    def test_binding_and_roi_source_are_checked(self):
        config = json.loads(self.adapter.read_text())
        config["bindingSha256"] = digest("other-run")
        write(self.adapter, config)
        with self.assertRaisesRegex(ValueError, "BINDING_MISMATCH"):
            validate(self.adapter, self.root)

        config["bindingSha256"] = self.run["bindingSha256"]
        config["rois"][0]["sourceSha256"] = digest("foreign-source")
        write(self.adapter, config)
        with self.assertRaisesRegex(ValueError, "SOURCE_INVALID"):
            validate(self.adapter, self.root)


if __name__ == "__main__":
    unittest.main()
