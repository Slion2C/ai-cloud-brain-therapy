import json
from pathlib import Path
import sys
import tempfile
import unittest

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import aic_p1_controls as controls
import aic_p1_selfsup as ss


class ControlTests(unittest.TestCase):
    def test_matched_sampling_is_deterministic_and_does_not_drop_holdout(self):
        train = [{"caseId": f"train-{i}", "subjectId": f"t-{i // 2}"} for i in range(20)]
        hold = [{"caseId": f"hold-{i}", "subjectId": f"h-{i // 2}"} for i in range(8)]
        first = controls.select_rows(train, hold)
        self.assertEqual(first, controls.select_rows(list(reversed(train)), list(reversed(hold))))
        self.assertEqual(len(first["train"]), len(hold))
        self.assertEqual({x["caseId"] for x in first["holdout"]}, {x["caseId"] for x in hold})
        hold[0]["subjectId"] = train[0]["subjectId"]
        with self.assertRaisesRegex(ValueError, "PATIENT_SPLIT_OVERLAP"):
            controls.select_rows(train, hold)

    def test_donors_are_a_permutation_with_different_patient(self):
        subjects = ["p1", "p1", "p2", "p3", "p3", "p4"]
        selected = controls.donors(subjects)
        self.assertEqual(sorted(selected), list(range(len(subjects))))
        self.assertTrue(all(subjects[i] != subjects[j] for i, j in enumerate(selected)))
        self.assertEqual(selected, controls.donors(subjects))
        with self.assertRaisesRegex(ValueError, "NO_CROSS_PATIENT"):
            controls.donors(["one"] * 3)

    def test_neighbor_is_distinct_and_missing_is_not_replaced_by_central(self):
        def image(i, sha):
            return {"slice": i, "tightPath": f"tight-{i}", "contextPath": f"context-{i}", "tightSHA256": sha}
        rows = [{"caseId": "case1", "subjectId": "s1", "evidenceId": "e1", "images": [image(5, "five")]},
                {"caseId": "case2", "subjectId": "s2", "evidenceId": "e2", "images": [image(4, "same"), image(5, "same"), image(8, "other")]}]
        result = controls.samples_for(rows)
        self.assertIsNone(result[0]["neighbor"])
        self.assertEqual(result[1]["reference"], "tight-5")
        self.assertEqual(result[1]["neighbor"], "tight-8")
        self.assertEqual(result[1]["sliceDistance"], 3)

    def test_geometric_swap_keeps_center_and_replaces_only_surroundings(self):
        original = Image.new("RGB", (224, 224), (40, 80, 120))
        donor = Image.new("RGB", (224, 224), (200, 180, 160))
        swapped = np.asarray(controls.geometric(original, "swapped", donor))
        self.assertTrue((swapped[56:168, 56:168] == (40, 80, 120)).all())
        self.assertTrue((swapped[:56] == (200, 180, 160)).all())
        outer = np.asarray(controls.geometric(original, "outer"))
        self.assertTrue((outer[56:168, 56:168] == 135).all())
        self.assertEqual(int(np.all(outer == 135, axis=-1).sum()), 224 * 224 // 4)
        center = np.asarray(controls.geometric(original, "center"))
        self.assertTrue((center[:56] == 135).all())
        with self.assertRaisesRegex(ValueError, "DONOR_REQUIRED"):
            controls.geometric(original, "swapped")

    def test_identity_and_shuffled_targets_are_not_both_credited(self):
        gallery = np.eye(4)
        own = controls.ranks_for(gallery, gallery, np.arange(4))
        wrong = controls.ranks_for(gallery, gallery, [1, 2, 3, 0])
        self.assertTrue((own == 1).all())
        self.assertTrue((wrong > 1).all())
        with self.assertRaisesRegex(ValueError, "ZERO_CONTROL"):
            controls.ranks_for(gallery, np.zeros((1, 4)), [0])
        with self.assertRaisesRegex(ValueError, "INVALID_CONTROL"):
            controls.ranks_for(gallery, gallery, [0, 1, 2, 8])

    def test_missing_pairs_keep_full_denominator_and_null_full_metrics(self):
        gallery = np.eye(4)
        queries = gallery.copy()
        queries[2] = np.nan
        result, valid, ranks = controls.task_result(gallery, queries, np.arange(4), 4)
        self.assertEqual(result["denominator"], 4)
        self.assertEqual(result["availablePairs"], 3)
        self.assertEqual(result["missingPairs"], 1)
        self.assertIsNone(result["metrics"])
        self.assertEqual(result["availablePairMetrics"]["top1"], 1.0)
        self.assertEqual(len(ranks), 3)

    def test_patient_cluster_gap_is_reproducible_and_not_contamination_verdict(self):
        result = controls.gap_bootstrap(np.array([1, 1, 1, 1]), np.array([2, 2, 2, 2]),
                                        ["t1", "t1", "t2", "t2"], ["h1", "h1", "h2", "h2"])
        self.assertEqual(result["trainMinusHoldoutTop1"], 1)
        self.assertEqual(result["ci95"], [1, 1])
        self.assertIn("NOT_PROOF", result["interpretation"])
        with self.assertRaisesRegex(ValueError, "DENOMINATOR"):
            controls.gap_bootstrap(np.array([1, 2]), np.array([1]), ["t"], ["h"])

    def test_public_contract_rejects_private_fields_tampering_and_promotion(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            report = {"schema": "aic-p1-selfsup-controls-public-v1", "technicalOnly": True,
                      "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
                      "independentValidation": False, "modelSelectionAllowed": False}
            def save():
                ss.write(root / "report.json", report)
                ss.write(root / "checksums.json", {"files": {"report.json": ss.file_sha(root / "report.json")}})
            save()
            self.assertEqual(controls.verify_public(root)["status"], "VALID")
            report["subjectId"] = "private"
            save()
            with self.assertRaisesRegex(ValueError, "PRIVATE_FIELD"):
                controls.verify_public(root)
            del report["subjectId"]
            report["independentValidation"] = True
            save()
            with self.assertRaisesRegex(ValueError, "PUBLIC_CONTRACT"):
                controls.verify_public(root)
            report["independentValidation"] = False
            save()
            (root / "report.json").write_text(json.dumps({**report, "note": "tampered"}))
            with self.assertRaisesRegex(ValueError, "CHECKSUM"):
                controls.verify_public(root)


if __name__ == "__main__":
    unittest.main()
