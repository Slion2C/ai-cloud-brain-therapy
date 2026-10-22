import hashlib
import json
from pathlib import Path
import sys
import tempfile
import unittest

import numpy as np


SCRIPT_DIR = Path(__file__).resolve().parents[1] / "scripts"
sys.path.insert(0, str(SCRIPT_DIR))

import aic_p1_selfsup as selfsup
import train_ct_dino


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


class SelfSupervisionTests(unittest.TestCase):
    def _source_case(self, root, case_id="case-1", subject_id="patient-1", source_hash="a" * 64):
        tight = root / "tight.png"
        context = root / "context.png"
        tight.write_bytes(b"tight-image")
        context.write_bytes(b"context-image")
        row = {
            "caseId": case_id,
            "subjectId": subject_id,
            "evidenceId": "evidence-1",
            "partition": "gallery",
            "sourceSha256": source_hash,
            "attributes": {"proxyLabel": "must-not-enter-training"},
            "images": [{"slice": 4, "tightPath": str(tight), "tightSHA256": sha256(tight),
                        "contextPath": str(context), "contextSHA256": sha256(context)}],
        }
        cohort = {"queries": [{"subjectId": "query-patient"}], "gallery": [{
            "caseId": case_id, "subjectId": subject_id, "evidenceId": "evidence-1",
            "partition": "gallery", "authorized": True, "revoked": False,
            "sourceSha256": source_hash,
        }]}
        return row, cohort

    def test_manifest_projection_excludes_attributes_and_labels(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, cohort = self._source_case(root)
            manifest = root / "source.json"
            manifest.write_text(json.dumps([row]), encoding="utf-8")
            safe, _, _ = selfsup._safe_manifest_rows(manifest, root, cohort)
            self.assertNotIn("attributes", safe[0])
            self.assertNotIn("proxyLabel", json.dumps(safe[0]))
            self.assertEqual(set(safe[0]), {"caseId", "subjectId", "evidenceId", "partition", "images"})

    def test_manifest_rejects_revoked_source_and_changed_crop(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, cohort = self._source_case(root)
            manifest = root / "source.json"
            manifest.write_text(json.dumps([row]), encoding="utf-8")
            cohort["gallery"][0]["revoked"] = True
            with self.assertRaisesRegex(ValueError, "AUTHORIZATION_OR_SOURCE"):
                selfsup._safe_manifest_rows(manifest, root, cohort)

            cohort["gallery"][0]["revoked"] = False
            row["images"][0]["tightSHA256"] = "0" * 64
            manifest.write_text(json.dumps([row]), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "PATH_OR_HASH"):
                selfsup._safe_manifest_rows(manifest, root, cohort)

    def test_manifest_rejects_path_traversal(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, cohort = self._source_case(root)
            row["images"][0]["tightPath"] = "../outside.png"
            manifest = root / "source.json"
            manifest.write_text(json.dumps([row]), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "PATH_OR_HASH"):
                selfsup._safe_manifest_rows(manifest, root, cohort)

    def test_patient_split_is_deterministic_and_blocks_cross_partition_image(self):
        rows = []
        subjects = {}
        for index in range(100):
            case_id = f"case-{index}"
            subject_id = f"patient-{index}"
            subjects[case_id] = subject_id
            rows.append({"caseId": case_id, "subjectId": subject_id,
                         "images": [{"tightSHA256": f"{index:064x}",
                                     "contextSHA256": f"{index + 1000:064x}"}]})
        first = selfsup._split(rows, subjects)
        second = selfsup._split(rows, subjects)
        self.assertEqual(first[0], second[0])
        self.assertEqual(first[1], second[1])
        self.assertEqual(len(first[3]), 20)
        self.assertFalse({row["subjectId"] for row in first[0]} & {row["subjectId"] for row in first[1]})

        train_rows, holdout_rows, _, _ = first
        train_case = train_rows[0]["caseId"]
        holdout_case = holdout_rows[0]["caseId"]
        by_case = {row["caseId"]: row for row in rows}
        by_case[holdout_case]["images"][0]["tightSHA256"] = by_case[train_case]["images"][0]["tightSHA256"]
        with self.assertRaisesRegex(ValueError, "IMAGE_ASSET_CROSSES"):
            selfsup._split(rows, subjects)

    def test_trainer_rejects_proxy_label_fields(self):
        with tempfile.TemporaryDirectory() as temp:
            manifest = Path(temp) / "train.json"
            rows = [{"caseId": f"case-{index}", "subjectId": f"patient-{index}",
                     "evidenceId": f"evidence-{index}", "partition": "gallery",
                     "images": [], "attributes": {"label": 1}}
                    for index in range(100)]
            manifest.write_text(json.dumps(rows), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "non-image or label fields"):
                train_ct_dino.load_rows(manifest, "gallery", 0)

    def test_resume_is_bound_to_manifest_run_and_patient_split(self):
        report = {"manifestSHA256": "m", "runBindingSha256": "r", "sourceSplitSha256": "s"}
        train_ct_dino.validate_resume_binding(report, "m", "r", "s")
        with self.assertRaisesRegex(ValueError, "different manifest"):
            train_ct_dino.validate_resume_binding(report, "other", "r", "s")
        with self.assertRaisesRegex(ValueError, "another run"):
            train_ct_dino.validate_resume_binding(report, "m", "other", "s")

    def test_training_time_budget_preserves_evaluation_reserve(self):
        self.assertEqual(selfsup._training_budget(0, 0), selfsup.TRAIN_GPU_SECONDS)
        self.assertEqual(selfsup._training_budget(3 * 60 * 60, 0), 45 * 60)
        self.assertEqual(selfsup._training_budget(3 * 60 * 60, 3 * 60 * 60), 0)
        self.assertEqual(selfsup._training_budget(4 * 60 * 60, 0), 0)

    def test_pinned_initialization_source_record_matches_runtime_contract(self):
        evidence_path = selfsup.ROOT / "docs/evaluation/aic/p1-selfsup-model-source.json"
        evidence = selfsup._license_check(evidence_path)
        schema = json.loads((selfsup.ROOT / "docs/evaluation/aic/p1-selfsup-model-source.schema.json").read_text())
        self.assertEqual(evidence["trainingMembership"], "UNKNOWN")
        self.assertEqual(evidence["intendedUse"], "INITIALIZATION_ONLY")
        self.assertEqual(set(evidence), set(schema["required"]))

    def test_metrics_cover_bidirectional_identity_and_detect_collapse(self):
        first = np.eye(4, dtype=np.float32)
        second = first * 0.95 + 0.05
        metrics = selfsup._technical_metrics(first, second)
        self.assertEqual(metrics["directionCount"], 2)
        self.assertEqual(metrics["sameImageRecallAt1"], 1.0)
        self.assertEqual(metrics["sameImageRecallAt50"], 1.0)
        self.assertGreater(metrics["effectiveRank"], 1.0)
        self.assertIn("positiveCosineQuantiles", metrics)
        self.assertIn("meanVectorNorm", metrics)

        collapsed = selfsup._technical_metrics(np.ones((4, 3)), np.ones((4, 3)))
        self.assertTrue(collapsed["collapsed"])

    def test_metrics_reject_zero_and_nonfinite_vectors(self):
        with self.assertRaisesRegex(ValueError, "VECTOR_NORMS"):
            selfsup._technical_metrics(np.zeros((2, 3)), np.ones((2, 3)))
        bad = np.ones((2, 3))
        bad[0, 0] = np.nan
        with self.assertRaisesRegex(ValueError, "INVALID_SELF_SUPERVISED"):
            selfsup._technical_metrics(bad, np.ones((2, 3)))

    def test_public_package_verifier_rejects_identity_and_accepts_aggregate(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            report = {"schema": "aic-p1-selfsup-public-v1", "technicalOnly": True,
                      "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
                      "containsRawPatientData": False, "containsRawMedia": False,
                      "containsVectors": False, "containsModelResponses": False}
            report_path = root / "report.json"
            report_path.write_text(json.dumps(report), encoding="utf-8")
            (root / "checksums.json").write_text(json.dumps({
                "schema": "aic-p1-selfsup-public-checksums-v1",
                "files": {"report.json": sha256(report_path)},
            }), encoding="utf-8")
            self.assertEqual(selfsup.verify_public(root)["status"], "VALID")

            report["subjectId"] = "private-id"
            report_path.write_text(json.dumps(report), encoding="utf-8")
            (root / "checksums.json").write_text(json.dumps({
                "schema": "aic-p1-selfsup-public-checksums-v1",
                "files": {"report.json": sha256(report_path)},
            }), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "PRIVATE_FIELD"):
                selfsup.verify_public(root)


if __name__ == "__main__":
    unittest.main()
