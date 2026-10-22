import json
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from aic_p0.core import digest, file_sha, write
from audit_aic_p1_smoke_inputs import audit


class SmokeInputAuditTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.private = self.root / "private"
        self.private.mkdir()
        (self.private / "roi.png").write_bytes(b"test-image")
        sha = file_sha(self.private / "roi.png")
        self.source = {
            "caseId": "case-a", "subjectId": "private-patient", "partition": "development",
            "evidenceId": "evidence-a", "pipeline": "pipeline",
            "images": [{"tightPath": "/source/roi.png", "contextPath": "/source/roi.png",
                        "tightSHA256": sha, "contextSHA256": sha},
                       {"tightPath": "/source/other.png", "contextPath": "/source/other.png",
                        "tightSHA256": "a" * 64, "contextSHA256": "a" * 64}],
        }
        source_sha = digest(self.source)
        row = {k: self.source[k] for k in ("caseId", "subjectId", "partition", "evidenceId")}
        row.update(sourceSha256=source_sha, authorized=True, revoked=False, queryId="q", pool=[])
        self.cohort = {"queries": [row], "gallery": []}
        self.run = {
            "runId": "test-child", "parentRunId": "test-parent", "parentBindingSha256": "b" * 64,
            "cohortSha256": digest(self.cohort), "gallerySha256": digest([]),
            "candidatePoolSha256": digest([{"queryId": "q", "pool": []}]),
            "versions": {"preprocessing": "pipeline"},
        }
        self.run["bindingSha256"] = digest(self.run)
        write(self.root / "run.json", self.run)
        write(self.root / "cohort.json", self.cohort)
        self.manifest = self.root / "source.json"
        write(self.manifest, [self.source])
        write(self.private / "input.json", {"preprocessing": "pipeline", "images": [
            {"tight": "roi.png", "context": "roi.png"}]})
        (self.private / "adapter.py").write_bytes(b"historical-adapter")
        self.adapter = self.private / "adapter.json"
        write(self.adapter, {"bindingSha256": self.run["bindingSha256"], "executable": "adapter.py",
              "rois": [{"caseId": "case-a", "sourceSha256": source_sha, "input": "input.json",
                        "inputSha256": file_sha(self.private / "input.json")}]})
        write(self.root / "infer-smoke.json", {"status": "SUCCEEDED", "dispatchAttempts": 1, "newModelCalls": 1})
        write(self.root / "smoke-output/0-1.json", {"vector": [1.0] * 1024, "device": "cuda"})

    def test_success_receipt_does_not_hide_partial_inputs_or_attestation_gap(self):
        result = audit(self.root, self.adapter, self.manifest)
        self.assertEqual(result["matchingSourceRows"], 1)
        self.assertEqual(result["roiInputChecks"][0]["matchingImageHashes"], 2)
        self.assertEqual(result["acceptanceStatus"], "BLOCKED")
        self.assertFalse(result["cudaExecutionVerified"])
        self.assertIn("FROZEN_REPRESENTATIVE_SLICES_INCOMPLETE", result["blockers"])
        self.assertIsNone(result["clinicalMetrics"])
        self.assertNotIn("private-patient", json.dumps(result))

    def test_image_tampering_is_recorded_without_shrinking_denominator(self):
        (self.private / "roi.png").write_bytes(b"changed")
        result = audit(self.root, self.adapter, self.manifest)
        self.assertEqual(result["cohortRows"], 1)
        self.assertEqual(result["roiInputChecks"][0]["matchingImageHashes"], 0)
        self.assertIn("ROI_INPUT_AUDIT_FAILED", result["blockers"])

    def test_cohort_tampering_is_rejected(self):
        self.cohort["queries"][0]["subjectId"] = "other-patient"
        write(self.root / "cohort.json", self.cohort)
        with self.assertRaisesRegex(ValueError, "COHORT_OR_POOL_TAMPERED"):
            audit(self.root, self.adapter, self.manifest)


if __name__ == "__main__":
    unittest.main()
