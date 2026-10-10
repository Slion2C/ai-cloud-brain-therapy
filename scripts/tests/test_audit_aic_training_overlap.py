import hashlib
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import audit_aic_training_overlap as au


def write_json(path: Path, obj) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj), encoding="utf-8")
    return path


def make_zip(path: Path, series: dict, patient: dict | None = None) -> Path:
    with zipfile.ZipFile(path, "w") as zf:
        zf.writestr(au.SERIES_FOLD_MEMBER, json.dumps(series))
        if patient is not None:
            zf.writestr(au.PATIENT_FOLD_MEMBER, json.dumps(patient))
    return path


def proof_sha(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


class AuditTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def _files(self, series, catalog, splits, patient=None):
        series_path = write_json(self.root / "dataset_fold0.json", series)
        catalog_path = write_json(self.root / "catalog.json", catalog)
        splits_path = write_json(self.root / "patient-splits.json", splits)
        proof_path = make_zip(self.root / "proof.zip", series, patient)
        patient_path = None
        if patient is not None:
            patient_path = write_json(self.root / "patient_fold0.json", patient)
        return series_path, catalog_path, splits_path, proof_path, patient_path

    def _audit(self, series_path, catalog_path, splits_path, proof_path,
               patient_path=None, model="m"):
        return au.audit(series_path, catalog_path, splits_path, proof_path,
                        proof_sha(proof_path), model, "rev", patient_fold=patient_path)

    def test_series_join_known_overlap(self):
        series = {
            "training": [{"image": "suid-train1/1.mhd"}, {"image": "suid-test1/2.mhd"}],
            "validation": [{"image": "suid-test2/3.mhd"}],
        }
        catalog = [
            {"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}},
            {"subjectId": "p-test", "ctSeries": {"seriesInstanceUID": "suid-test1"}},
            {"subjectId": "p-test2", "ctSeries": {"seriesInstanceUID": "suid-test2"}},
        ]
        splits = {"partitions": {"p-train": "gallery", "p-test": "test", "p-test2": "test"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        self.assertEqual(report["status"], "KNOWN_OVERLAP")
        self.assertFalse(report["testIndependence"])
        self.assertFalse(report["clinicalScorable"])
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        self.assertEqual(report["overlapCounts"]["validation"]["test"], 1)
        self.assertEqual(report["testOverlapSubjects"], 2)
        self.assertIn("rawIntersections", report)

    def test_proof_sha_mismatch_rejected(self):
        series = {"training": [{"image": "suid-train1/1.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {"p-train": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        with self.assertRaises(ValueError):
            au.audit(series_path, catalog_path, splits_path, proof_path, "0" * 64, "m", "rev")

    def test_series_fold_mismatch_zip_member_rejected(self):
        series = {"training": [{"image": "suid-train1/1.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {"p-train": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        write_json(series_path, {"training": [], "validation": []})  # tamper byte content
        with self.assertRaises(ValueError):
            self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)

    def test_patient_fold_mismatch_zip_member_rejected(self):
        series = {"training": [{"image": "suid-train1/1.mhd"}], "validation": []}
        patient = {"training": [{"image": "p-test/0"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {"p-train": "gallery", "p-test": "test"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits, patient)
        write_json(patient_path, {"training": [], "validation": []})
        with self.assertRaises(ValueError):
            self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)

    def test_empty_splits_rejected(self):
        series = {"training": [{"image": "suid-train1/1.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        with self.assertRaises(ValueError):
            self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)

    def test_catalog_subject_lacking_split_rejected(self):
        series = {"training": [{"image": "suid-ghost/1.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-ghost", "ctSeries": {"seriesInstanceUID": "suid-ghost"}}]
        splits = {"partitions": {"p-other": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        with self.assertRaises(ValueError):
            self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)

    def test_conflicting_series_mapping_rejected(self):
        series = {"training": [{"image": "suid-x/1.mhd"}], "validation": []}
        catalog = [
            {"subjectId": "p-a", "ctSeries": {"seriesInstanceUID": "suid-x"}},
            {"subjectId": "p-b", "ctSeries": {"seriesInstanceUID": "suid-x"}},
        ]
        splits = {"partitions": {"p-a": "gallery", "p-b": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        with self.assertRaises(ValueError):
            self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)

    def test_patient_only_overlap(self):
        series = {"training": [{"image": "suid-train1/1.mhd"}], "validation": []}
        patient = {"training": [{"image": "p-test/0"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {"p-train": "gallery", "p-test": "test"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits, patient)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        self.assertEqual(report["status"], "KNOWN_OVERLAP")
        self.assertEqual(report["overlapCounts"]["training"]["train"], 1)
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        self.assertEqual(report["testOverlapSubjects"], 1)

    def test_multiseries_dedup(self):
        series = {
            "training": [{"image": "suid-1/1.mhd"}, {"image": "suid-2/2.mhd"}],
            "validation": [{"image": "suid-3/3.mhd"}],
        }
        catalog = [
            {"subjectId": "p-test", "ctSeries": {"seriesInstanceUID": "suid-1"}},
            {"subjectId": "p-test", "ctSeries": {"seriesInstanceUID": "suid-2"}},
            {"subjectId": "p-test", "ctSeries": {"seriesInstanceUID": "suid-3"}},
        ]
        splits = {"partitions": {"p-test": "test"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        self.assertEqual(report["overlapCounts"]["validation"]["test"], 1)
        self.assertEqual(report["testOverlapSubjects"], 1)

    def test_no_match(self):
        series = {"training": [{"image": "suid-unknown/1.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {"p-train": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        self.assertEqual(report["status"], "PUBLISHED_FOLD_NO_MATCH")
        self.assertEqual(report["testIndependence"], "UNKNOWN")
        self.assertFalse(report["clinicalScorable"])
        self.assertEqual(report["testOverlapSubjects"], 0)
        self.assertEqual(report["developmentOverlapSubjects"], 0)
        self.assertEqual(report["unmatchedPublishedSeriesCount"], 1)

    def test_unmatched_published_reference_counts(self):
        series = {
            "training": [{"image": "suid-train1/1.mhd"}, {"image": "suid-unknown/1.mhd"}],
            "validation": [],
        }
        patient = {"training": [{"image": "p-ghost/0"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {"p-train": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits, patient)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        self.assertEqual(report["missingCatalogSubjects"], 0)
        self.assertEqual(report["unmatchedPublishedSeriesCount"], 1)
        self.assertEqual(report["unmatchedPublishedPatientCount"], 1)
        self.assertIn("NOT selected patients", report["caveats"][-1])

    def test_missing_catalog_subjects_counts_patients_once(self):
        series = {"training": [{"image": "suid-1/1.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-in", "ctSeries": {"seriesInstanceUID": "suid-1"}}]
        splits = {"partitions": {
            "p-in": "gallery", "p-missing-1": "test", "p-missing-2": "development"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        self.assertEqual(report["missingCatalogSubjects"], 2)

    def test_empty_catalog_rejected(self):
        series = {"training": [{"image": "suid-1/1.mhd"}], "validation": []}
        catalog = []
        splits = {"partitions": {"p-train": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        with self.assertRaises(ValueError):
            self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)

    def test_unmatched_catalog_subject_not_in_splits_rejected(self):
        series = {"training": [{"image": "suid-1/1.mhd"}], "validation": []}
        catalog = [
            {"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-1"}},
            {"subjectId": "p-ghost", "ctSeries": {"seriesInstanceUID": "suid-ghost"}},
        ]
        splits = {"partitions": {"p-train": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        with self.assertRaises(ValueError):
            self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)

    def test_train_only_overlap(self):
        series = {"training": [{"image": "suid-train1/1.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train1"}}]
        splits = {"partitions": {"p-train": "gallery"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        self.assertEqual(report["status"], "KNOWN_OVERLAP")
        self.assertEqual(report["testIndependence"], "UNKNOWN")
        self.assertEqual(report["testOverlapSubjects"], 0)
        self.assertEqual(report["developmentOverlapSubjects"], 0)

    def test_aggregate_report_has_no_raw_ids(self):
        series = {"training": [{"image": "suid-test1/2.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-test", "ctSeries": {"seriesInstanceUID": "suid-test1"}}]
        splits = {"partitions": {"p-test": "test"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        agg = au.aggregate_report(report)
        blob = json.dumps(agg)
        self.assertNotIn("rawIntersections", agg)
        self.assertNotIn("suid-test1", blob)
        self.assertNotIn("p-test", blob)
        self.assertIn("foldFile", agg)
        self.assertIn("proofFile", agg)

    def test_private_raw_contains_ids(self):
        series = {"training": [{"image": "suid-test1/2.mhd"}], "validation": []}
        catalog = [{"subjectId": "p-test", "ctSeries": {"seriesInstanceUID": "suid-test1"}}]
        splits = {"partitions": {"p-test": "test"}}
        series_path, catalog_path, splits_path, proof_path, patient_path = self._files(series, catalog, splits)
        report = self._audit(series_path, catalog_path, splits_path, proof_path, patient_path)
        private = au.write_private_raw(self.root / "private", report)
        content = json.loads(private.read_text(encoding="utf-8"))
        blob = json.dumps(content)
        self.assertIn("suid-test1", blob)
        self.assertIn("p-test", blob)


if __name__ == "__main__":
    unittest.main()
