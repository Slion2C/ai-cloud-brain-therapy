import json
from pathlib import Path
import sys
import tempfile
import unittest

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import aic_p1_robustness as robust
import aic_p1_selfsup as ss


class RobustnessTests(unittest.TestCase):
    def test_seal_accepts_size_hash_receipts_and_rejects_changed_bytes(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "run.json").write_bytes(b"sealed")
            before = robust.snapshot(root)
            seal = {"files": {"run.json": {"bytes": 6, "sha256": before["run.json"]}}}
            robust.check_seal(before, seal, root)
            (root / "run.json").write_bytes(b"changed")
            with self.assertRaisesRegex(ValueError, "SOURCE_SEAL_CHANGED"):
                robust.check_seal(robust.snapshot(root), seal, root)

    def test_augmentations_are_fixed_and_noise_does_not_depend_on_order(self):
        values = np.arange(48 * 48 * 3, dtype=np.uint8).reshape(48, 48, 3)
        image = Image.fromarray(values)
        first = np.array(robust.augmented(image, "noise8", "a" * 64))
        robust.augmented(image, "noise8", "b" * 64)
        self.assertTrue(np.array_equal(first, np.array(robust.augmented(image, "noise8", "a" * 64))))
        self.assertFalse(np.array_equal(first, np.array(robust.augmented(image, "noise8", "b" * 64))))
        for name in robust.VIEWS:
            self.assertEqual(robust.augmented(image, name, "a" * 64).size, image.size)
        with self.assertRaisesRegex(ValueError, "UNKNOWN_VIEW"):
            robust.augmented(image, "unregistered", "a" * 64)

    def test_pixel_duplicates_detect_reencoded_files(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            image = Image.fromarray(np.arange(64 * 64, dtype=np.uint8).reshape(64, 64))
            image.save(root / "a.png", compress_level=0)
            image.save(root / "b.png", compress_level=9)
            self.assertNotEqual(ss.file_sha(root / "a.png"), ss.file_sha(root / "b.png"))
            self.assertEqual(robust.fingerprint(root / "a.png")[0], robust.fingerprint(root / "b.png")[0])

    def test_near_duplicate_requires_hash_and_pixel_distance(self):
        train = [{"path": "a"}, {"path": "b"}]
        holdout = [{"path": "c"}]
        bits = np.zeros(8, dtype=np.uint8)
        fp = {"a": ("1", bits, np.ones((32, 32))), "b": ("2", bits, np.zeros((32, 32))),
              "c": ("3", bits, np.full((32, 32), 0.99))}
        matches = robust._near_pairs(train, holdout, fp)
        self.assertEqual(len(matches), 1)
        self.assertEqual(matches[0]["train"]["path"], "a")

    def test_image_manifest_rejects_changed_files_and_extra_fields(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            path = root / "image.png"
            Image.new("L", (16, 16), 80).save(path)
            image = {"slice": 1, "tightPath": str(path), "contextPath": str(path),
                     "tightSHA256": ss.file_sha(path), "contextSHA256": ss.file_sha(path)}
            # Separate legal paths for the two crop channels.
            other = root / "context.png"
            other.write_bytes(path.read_bytes())
            image["contextPath"] = str(other)
            row = {"caseId": "c", "subjectId": "p", "evidenceId": "e", "partition": "gallery", "images": [image]}
            self.assertEqual(len(robust._all_images([row], "train", root)), 2)
            row["label"] = 1
            with self.assertRaisesRegex(ValueError, "UNEXPECTED_MANIFEST"):
                robust._all_images([row], "train", root)
            del row["label"]
            path.write_bytes(b"changed")
            with self.assertRaisesRegex(ValueError, "IMAGE_HASH_CHANGED"):
                robust._all_images([row], "train", root)

    def test_partial_contraction_flag_is_separate_from_collapse(self):
        before = {"effectiveRank": 28.8, "meanNegativeCosine": 0.67}
        after = {"effectiveRank": 13.2, "meanNegativeCosine": 0.77, "collapsed": False}
        result = robust.contraction(before, after)
        self.assertTrue(result["partialContractionWarning"])
        self.assertFalse(result["collapsed"])

    def test_bidirectional_identity_ties_and_bootstrap_are_reproducible(self):
        vectors = np.eye(4)
        ranks = robust.identity_ranks(vectors, vectors)
        self.assertTrue((ranks == 1).all())
        first = np.array([[2, 2], [2, 2], [1, 1], [1, 1]])
        a = robust.paired_bootstrap(first, ranks, ["p1", "p1", "p2", "p3"])
        b = robust.paired_bootstrap(first, ranks, ["p1", "p1", "p2", "p3"])
        self.assertEqual(a, b)
        self.assertEqual(a["samplingUnit"], "PATIENT")
        unchanged = robust.paired_bootstrap(ranks, ranks, ["p1", "p1", "p2", "p3"])
        self.assertEqual(unchanged["status"], "IMPROVEMENT_NOT_PROVEN")
        with self.assertRaisesRegex(ValueError, "DENOMINATOR"):
            robust.paired_bootstrap(first[:2], ranks, ["p1"] * 4)

    def test_training_log_ignores_warnings_and_keeps_sampled_loss(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "candidate").mkdir()
            (root / "candidate/training-report.json").write_text(json.dumps({"steps": 10, "lossFirst": 5, "lossLast": 1}))
            (root / "training.log").write_text('warning: old dependency\n{"step": 10, "loss": 1}\n')
            report = robust.training_curve(root)
            self.assertEqual(report["loggedPoints"], 1)
            self.assertEqual(report["lastLoss"], 1)

    def test_public_package_rejects_private_fields_paths_and_tampering(self):
        for value in ({"subjectId": "private"}, {"path": "/private"}, {"note": "C:\\private"}, {"value": float("nan")}):
            with self.assertRaises(ValueError):
                robust.validate_public(value)
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            report = {"schema": "aic-p1-selfsup-robustness-public-v1", "technicalOnly": True,
                      "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None, "independentValidation": False}
            ss.write(root / "report.json", report)
            ss.write(root / "checksums.json", {"files": {"report.json": ss.file_sha(root / "report.json")}})
            self.assertEqual(robust.verify_public(root)["status"], "VALID")
            report["extra"] = "changed"
            ss.write(root / "report.json", report)
            with self.assertRaisesRegex(ValueError, "CHECKSUM"):
                robust.verify_public(root)
            (root / "private.npz").write_bytes(b"private")
            with self.assertRaisesRegex(ValueError, "UNEXPECTED_PUBLIC_FILES"):
                robust.verify_public(root)


if __name__ == "__main__":
    unittest.main()
