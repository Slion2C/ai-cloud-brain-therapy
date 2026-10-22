import copy
from pathlib import Path
import sys
import tempfile
import unittest

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import aic_p1_source_audit as audit
import aic_p1_selfsup as ss


class SourceAuditTests(unittest.TestCase):
    def row(self):
        return {"caseId": "case", "subjectId": "mapped", "evidenceId": "ev", "partition": "gallery",
                "images": [{"slice": 1, "sourceSOPInstanceUID": "slice1"}],
                "pipeline": "ct-nodule-roi-v2-axial3-lung1500-600-margin10mm-w06-fit512",
                "box": [20, 20, 0, 40, 40, 3], "spacing": [1, 1, 1]}

    def geometry(self):
        return {"patientId": "original", "studyInstanceUID": "study", "seriesInstanceUID": "series",
                "sourceInstances": ["slice0", "slice1", "slice2"], "shape": [100, 100, 3], "spacing": [1, 1, 1]}

    def public(self):
        keys = ("mappedSubject", "dicomSubject", "study", "series", "sourceSlice", "file", "decodedGrayPixels")
        group = {k: set() for k in keys}
        counts = {p: {"cases": 1, "subjects": 1, "cropFiles": 2} for p in ("train", "holdout", "queries")}
        details = {"counts": counts, "intersections": audit.intersections({p: group for p in counts}),
                   "crossFov": {p: {"cases": 1, "tightContextSameSliceBoundCases": 1, "outputSizes": {"(512, 512)": 2},
                                    "registeredTightContextAreaRatioQuantiles": [.25] * 5} for p in counts},
                   "neighborCoverage": {p: {"denominator": 1, "reasons": {"SINGLE_REPRESENTATIVE_SLICE": 1}} for p in counts}}
        return audit.public_result({"runId": "aic-p1-selfsup-source-test", "bindingSha256": "a" * 64,
                                    "sourceBindingSha256": "b" * 64, "sourceManifestSha256": "c" * 64}, details, 1)

    def test_source_binding_blocks_hash_change_revocation_and_duplicate(self):
        row = self.row()
        ref = {k: row[k] for k in ("caseId", "subjectId", "evidenceId", "partition")}
        ref.update(authorized=True, revoked=False, sourceSha256=ss.digest(row))
        self.assertEqual(audit.bind_rows([row], [ref]), [row])
        for key, value in (("sourceSha256", "0" * 64), ("authorized", False), ("revoked", True), ("subjectId", "other")):
            with self.assertRaisesRegex(ValueError, "SOURCE_AUTHORIZATION"):
                audit.bind_rows([row], [{**ref, key: value}])
        with self.assertRaisesRegex(ValueError, "DUPLICATE_SOURCE"):
            audit.bind_rows([row, row], [ref])

    def test_source_slice_cannot_reference_another_instance(self):
        row, geo = self.row(), self.geometry()
        self.assertEqual(audit.geometry_binding(row, geo)["sourceSlice"], {"slice1"})
        for value in ("other-slice", None):
            row["images"][0]["sourceSOPInstanceUID"] = value
            with self.assertRaisesRegex(ValueError, "SOURCE_SLICE_IDENTITY"):
                audit.geometry_binding(row, geo)
        row = self.row()
        row["images"].append(dict(row["images"][0]))
        with self.assertRaisesRegex(ValueError, "SOURCE_SLICES"):
            audit.geometry_binding(row, geo)

    def test_different_mapped_subjects_do_not_hide_shared_dicom_subject(self):
        left = audit.geometry_binding(self.row(), self.geometry())
        right = audit.geometry_binding({**self.row(), "subjectId": "different"}, self.geometry())
        query = {k: set() for k in left}
        intersections = audit.intersections({"train": left, "holdout": right, "queries": query})
        self.assertEqual(intersections["train_vs_holdout"]["mappedSubject"], 0)
        self.assertEqual(intersections["train_vs_holdout"]["dicomSubject"], 1)
        self.assertEqual(intersections["train_vs_holdout"]["sourceSlice"], 1)

    def test_fov_ratio_uses_registered_margin_and_rejects_bad_geometry(self):
        self.assertEqual(audit.fov_ratio(self.row(), self.geometry()), .25)
        with self.assertRaisesRegex(ValueError, "PREPROCESSING"):
            audit.fov_ratio({**self.row(), "pipeline": "other"}, self.geometry())
        for box in ([0, 0, 0, 110, 20, 3], [0, 0, 0, float("nan"), 20, 3]):
            with self.assertRaisesRegex(ValueError, "GEOMETRY_INVALID"):
                audit.fov_ratio({**self.row(), "box": box}, self.geometry())

    def test_paths_are_bounded_and_symlinks_not_followed(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "valid").write_text("source")
            self.assertEqual(audit.bounded_file("valid", root), (root / "valid").resolve())
            with self.assertRaisesRegex(ValueError, "OUTSIDE_ROOT"):
                audit.bounded_file("../escape", root)
            try:
                (root / "link").symlink_to(root / "valid")
            except OSError:
                return  # Windows may lack symlink privilege; traversal assertion still ran.
            with self.assertRaisesRegex(ValueError, "SYMLINK"):
                audit.bounded_file(root / "link", root)

    def test_near_flag_is_retained_and_changed_source_blocked(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            a, b = root / "a.png", root / "b.png"
            pixels = np.arange(64 * 64, dtype=np.uint8).reshape(64, 64)
            Image.fromarray(pixels).save(a)
            Image.fromarray(pixels + np.uint8(1)).save(b)
            pair = {"train": {"caseId": "a", "path": str(a), "sha256": ss.file_sha(a)},
                    "holdout": {"caseId": "b", "path": str(b), "sha256": ss.file_sha(b)}}
            geos = {"a": self.geometry(), "b": {**self.geometry(), "patientId": "other"}}
            details = audit.near_detail(pair, root, geos)
            self.assertFalse(details["sameDicomSubject"])
            self.assertEqual(details["status"], "UNRESOLVED_SCREENING_FLAG_NOT_ADJUDICATED")
            self.assertGreater(details["fullPixelRmse"], 0)
            Image.new("L", (64, 64)).save(b)
            with self.assertRaisesRegex(ValueError, "NEAR_PAIR_SOURCE_CHANGED"):
                audit.near_detail(pair, root, geos)

    def test_public_report_keeps_denominator_and_rejects_private_fields_or_promotion(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            report = self.public()
            def save(value):
                ss.write(root / "report.json", value)
                ss.write(root / "checksums.json", {"files": {"report.json": ss.file_sha(root / "report.json")}})
            save(report)
            self.assertEqual(audit.verify_public(root)["status"], "VALID")
            self.assertEqual(report["neighborCoverage"]["holdout"]["denominator"], 1)
            self.assertEqual(report["nearDuplicateStatus"], "UNRESOLVED")
            for key, value in (("clinicalMetrics", {"accuracy": 1}), ("independentValidation", True),
                               ("caseId", "private"), ("newModelCalls", 1)):
                save({**report, key: value})
                with self.assertRaisesRegex(ValueError, "PUBLIC_CONTRACT"):
                    audit.verify_public(root)
            altered = copy.deepcopy(report)
            altered["counts"]["holdout"]["subjectId"] = "private"
            save(altered)
            with self.assertRaisesRegex(ValueError, "PUBLIC_AGGREGATE"):
                audit.verify_public(root)

    def test_public_checksums_and_overlap_status_are_enforced(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            report = self.public()
            report["intersections"]["queries_vs_train"]["file"] = 1
            ss.write(root / "report.json", report)
            ss.write(root / "checksums.json", {"files": {"report.json": ss.file_sha(root / "report.json")}})
            with self.assertRaisesRegex(ValueError, "PUBLIC_STATUS"):
                audit.verify_public(root)
            report["status"] = "OVERLAP_DETECTED"
            ss.write(root / "report.json", report)
            with self.assertRaisesRegex(ValueError, "PUBLIC_CHECKSUM"):
                audit.verify_public(root)


if __name__ == "__main__":
    unittest.main()
