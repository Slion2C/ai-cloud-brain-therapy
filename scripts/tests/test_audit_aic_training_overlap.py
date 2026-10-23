import json
import os
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import audit_aic_training_overlap as au


def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj), encoding="utf-8")


def build_zip(path: Path, members: dict[str, bytes]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(path, "w") as zf:
        for name, data in members.items():
            zf.writestr(name, data)


def evidence(**overrides) -> dict:
    base = {
        "archiveName": "luna-folds.zip",
        "archiveSha256": "a" * 64,
        "seriesFoldMember": au.SERIES_FOLD_MEMBER,
        "seriesFoldSha256": "b" * 64,
        "patientFoldMember": au.PATIENT_FOLD_MEMBER,
        "patientFoldSha256": "c" * 64,
        "catalogSha256": "d" * 64,
        "patientSplitsSha256": "e" * 64,
    }
    base.update(overrides)
    return base


class AuditTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    # ---- audit() data-logic tests ----

    def test_known_overlap_and_test_not_independent(self):
        fold_series = {"training": ["suid-train1", "suid-test1"], "validation": ["suid-test2"]}
        series_to_subject = {
            "suid-train1": "p-train",
            "suid-test1": "p-test",
            "suid-test2": "p-test2",
        }
        splits = {"p-train": "train", "p-test": "test", "p-test2": "test"}
        report = au.audit(fold_series, None, series_to_subject, splits, "m", "rev", "proof",
                          evidence())
        self.assertEqual(report["status"], "KNOWN_OVERLAP")
        self.assertIs(report["testIndependence"], False)
        self.assertIs(report["clinicalScorable"], False)
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        self.assertEqual(report["overlapCounts"]["training"]["train"], 1)
        self.assertEqual(report["overlapCounts"]["validation"]["test"], 1)
        self.assertEqual(report["testOverlapSubjects"], 2)
        self.assertEqual(report["developmentOverlapSubjects"], 0)
        self.assertEqual(report["cohortSubjects"], 3)
        self.assertIn("rawIntersections", report)
        self.assertTrue(any("not evidence" in c for c in report["caveats"]))

    def test_empty_splits_raises(self):
        fold_series = {"training": ["suid-1"], "validation": []}
        series_to_subject = {"suid-1": "p1"}
        with self.assertRaises(ValueError):
            au.audit(fold_series, None, series_to_subject, {}, "m", "rev", "proof", evidence())

    def test_empty_partitions_file_raises(self):
        splits = self.root / "splits.json"
        write_json(splits, {"partitions": {}})
        with self.assertRaises(ValueError):
            au.load_patient_splits(splits)

    def test_missing_split_for_catalog_subject_raises(self):
        fold_series = {"training": ["suid-1", "suid-2"], "validation": []}
        series_to_subject = {"suid-1": "p1", "suid-2": "p2"}
        splits = {"p1": "test"}  # p2 missing
        with self.assertRaises(ValueError) as ctx:
            au.audit(fold_series, None, series_to_subject, splits, "m", "rev", "proof", evidence())
        self.assertIn("missing from patient splits", str(ctx.exception))

    def test_conflicting_series_map_rejected(self):
        catalog = self.root / "catalog.json"
        write_json(catalog, [
            {"subjectId": "p1", "ctSeries": {"seriesInstanceUID": "suid-shared"}},
            {"subjectId": "p2", "ctSeries": {"seriesInstanceUID": "suid-shared"}},
        ])
        with self.assertRaises(ValueError):
            au.load_catalog_series(catalog)

    def test_multiseries_patient_dedup(self):
        fold_series = {"training": ["suid-a", "suid-b"], "validation": []}
        series_to_subject = {"suid-a": "p1", "suid-b": "p1"}
        splits = {"p1": "test"}
        report = au.audit(fold_series, None, series_to_subject, splits, "m", "rev", "proof",
                          evidence())
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        self.assertEqual(report["testOverlapSubjects"], 1)

    def test_dedup_test_patient_across_folds(self):
        fold_series = {"training": ["suid-a"], "validation": ["suid-b"]}
        series_to_subject = {"suid-a": "p1", "suid-b": "p1"}
        splits = {"p1": "test"}
        report = au.audit(fold_series, None, series_to_subject, splits, "m", "rev", "proof",
                          evidence())
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        self.assertEqual(report["overlapCounts"]["validation"]["test"], 1)
        self.assertEqual(report["testOverlapSubjects"], 1)  # deduped across training+validation

    def test_patient_only_overlap(self):
        # Series uid in the fold is absent from the catalog, but the patient is known.
        fold_series = {"training": ["suid-unknown"], "validation": []}
        patient_fold = {"training": ["p1"], "validation": []}
        series_to_subject = {"suid-other": "p1"}
        splits = {"p1": "test"}
        report = au.audit(fold_series, patient_fold, series_to_subject, splits, "m", "rev",
                          "proof", evidence())
        self.assertEqual(report["status"], "KNOWN_OVERLAP")
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        raw_test = report["rawIntersections"]["training"]["test"]
        self.assertEqual(len(raw_test), 1)
        self.assertEqual(raw_test[0]["via"], "patient")
        self.assertEqual(raw_test[0]["patientId"], "p1")

    def test_patient_fold_union_does_not_double_count(self):
        # Same subject caught via both series join and patient join counts once.
        fold_series = {"training": ["suid-a"], "validation": []}
        patient_fold = {"training": ["p1"], "validation": []}
        series_to_subject = {"suid-a": "p1"}
        splits = {"p1": "test"}
        report = au.audit(fold_series, patient_fold, series_to_subject, splits, "m", "rev",
                          "proof", evidence())
        self.assertEqual(report["overlapCounts"]["training"]["test"], 1)
        self.assertEqual(report["testOverlapSubjects"], 1)

    def test_no_match_unknown_independence(self):
        fold_series = {"training": ["suid-x"], "validation": []}
        patient_fold = {"training": ["px"], "validation": []}
        series_to_subject = {"suid-y": "p1"}
        splits = {"p1": "test"}
        report = au.audit(fold_series, patient_fold, series_to_subject, splits, "m", "rev",
                          "proof", evidence())
        self.assertEqual(report["status"], "PUBLISHED_FOLD_NO_MATCH")
        self.assertEqual(report["testIndependence"], "unknown")
        self.assertIs(report["clinicalScorable"], False)
        self.assertEqual(report["testOverlapSubjects"], 0)
        self.assertEqual(report["developmentOverlapSubjects"], 0)
        self.assertTrue(any("no other pretraining" in c for c in report["caveats"]))

    def test_subjects_not_in_catalog_and_not_in_fold_counted(self):
        fold_series = {"training": ["suid-train"], "validation": []}
        series_to_subject = {"suid-train": "p-train"}
        splits = {"p-train": "train", "p-other": "test"}
        report = au.audit(fold_series, None, series_to_subject, splits, "m", "rev", "proof",
                          evidence())
        self.assertEqual(report["subjectsNotInCatalog"], 1)  # p-other has no catalog series
        self.assertEqual(report["subjectsNotInPublishedFold"], 1)
        self.assertEqual(report["cohortSubjects"], 2)

    def test_public_aggregate_has_no_source_ids_and_private_is_0600(self):
        fold_series = {"training": ["suid-test"], "validation": []}
        series_to_subject = {"suid-test": "p-test"}
        splits = {"p-test": "test"}
        report = au.audit(fold_series, None, series_to_subject, splits, "m", "rev", "proof",
                          evidence())
        agg = au.aggregate_report(report)
        self.assertNotIn("rawIntersections", agg)
        self.assertNotIn("p-test", json.dumps(agg))
        self.assertNotIn("suid-test", json.dumps(agg))
        self.assertEqual(agg["evidence"]["seriesFoldMember"], au.SERIES_FOLD_MEMBER)

        private = au.write_private_raw(self.root / "private", report)
        if os.name != "nt":
            self.assertEqual(oct(private.stat().st_mode & 0o777), "0o600")
        raw_payload = json.loads(private.read_text(encoding="utf-8"))
        self.assertIn("p-test", json.dumps(raw_payload))
        self.assertIn("suid-test", json.dumps(raw_payload))

    # ---- proof-binding / archive tests ----

    def test_verify_file_is_member_matches(self):
        data = b'{"training": [], "validation": []}'
        archive = self.root / "archive.zip"
        build_zip(archive, {au.SERIES_FOLD_MEMBER: data})
        fold = self.root / "fold.json"
        fold.write_bytes(data)
        self.assertEqual(au.verify_file_is_member(fold, archive, au.SERIES_FOLD_MEMBER),
                         au.sha256_bytes(data))

    def test_verify_file_is_member_mismatch(self):
        archive = self.root / "archive.zip"
        build_zip(archive, {au.SERIES_FOLD_MEMBER: b"member-bytes"})
        fold = self.root / "fold.json"
        fold.write_bytes(b"other-bytes")
        with self.assertRaises(ValueError):
            au.verify_file_is_member(fold, archive, au.SERIES_FOLD_MEMBER)

    def test_verify_file_is_member_missing_member(self):
        archive = self.root / "archive.zip"
        build_zip(archive, {"other/member.json": b"x"})
        fold = self.root / "fold.json"
        fold.write_bytes(b"x")
        with self.assertRaises(ValueError):
            au.verify_file_is_member(fold, archive, au.SERIES_FOLD_MEMBER)

    def _main_args(self, archive, fold, catalog, splits, patient=None):
        args = [
            "--proof-file", str(archive),
            "--proof-sha", au.sha256_file(archive),
            "--luna-fold0", str(fold),
            "--lidc-catalog", str(catalog),
            "--patient-splits", str(splits),
            "--model", "m", "--revision", "rev",
            "--private-out", str(self.root / "private"),
            "--output", str(self.root / "out.json"),
        ]
        if patient is not None:
            args += ["--patient-fold0", str(patient)]
        return args

    def test_main_rejects_archive_sha_mismatch(self):
        fold_data = {"training": [{"image": "suid-train/1"}], "validation": []}
        member_bytes = json.dumps(fold_data).encode()
        archive = self.root / "archive.zip"
        build_zip(archive, {au.SERIES_FOLD_MEMBER: member_bytes})
        fold = self.root / "fold.json"
        fold.write_bytes(member_bytes)
        catalog = self.root / "catalog.json"
        write_json(catalog, [{"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train"}}])
        splits = self.root / "splits.json"
        write_json(splits, {"partitions": {"p-train": "gallery"}})
        args = self._main_args(archive, fold, catalog, splits)
        # Force a wrong expected sha.
        args[args.index("--proof-sha") + 1] = "0" * 64
        code = au.main(args)
        self.assertEqual(code, 2)

    def test_main_rejects_member_mismatch(self):
        member_bytes = b'{"training": [], "validation": []}'
        archive = self.root / "archive.zip"
        build_zip(archive, {au.SERIES_FOLD_MEMBER: member_bytes})
        fold = self.root / "fold.json"
        fold.write_bytes(b'{"training": [{"image": "x/1"}], "validation": []}')
        catalog = self.root / "catalog.json"
        write_json(catalog, [{"subjectId": "p", "ctSeries": {"seriesInstanceUID": "x"}}])
        splits = self.root / "splits.json"
        write_json(splits, {"partitions": {"p": "gallery"}})
        code = au.main(self._main_args(archive, fold, catalog, splits))
        self.assertEqual(code, 2)

    def test_main_rejects_patient_fold_member_mismatch(self):
        series_member = b'{"training": [], "validation": []}'
        patient_member = b'{"training": [], "validation": []}'
        archive = self.root / "archive.zip"
        build_zip(archive, {
            au.SERIES_FOLD_MEMBER: series_member,
            au.PATIENT_FOLD_MEMBER: patient_member,
        })
        fold = self.root / "fold.json"
        fold.write_bytes(series_member)
        patient = self.root / "patient.json"
        patient.write_bytes(b'{"training": [{"image": "p/1.dcm"}], "validation": []}')
        catalog = self.root / "catalog.json"
        write_json(catalog, [{"subjectId": "p", "ctSeries": {"seriesInstanceUID": "x"}}])
        splits = self.root / "splits.json"
        write_json(splits, {"partitions": {"p": "gallery"}})
        code = au.main(self._main_args(archive, fold, catalog, splits, patient=patient))
        self.assertEqual(code, 2)

    def test_main_success_end_to_end(self):
        fold_data = {
            "training": [{"image": "suid-train/1"}, {"image": "suid-test/2"}],
            "validation": [{"image": "suid-test2/3"}],
        }
        series_member = json.dumps(fold_data).encode()
        patient_data = {"training": [{"image": "p-train/1.dcm"}], "validation": []}
        patient_member = json.dumps(patient_data).encode()
        archive = self.root / "luna-folds.zip"
        build_zip(archive, {
            au.SERIES_FOLD_MEMBER: series_member,
            au.PATIENT_FOLD_MEMBER: patient_member,
        })
        fold = self.root / "dataset_fold0.json"
        fold.write_bytes(series_member)
        patient = self.root / "patient_fold0.json"
        patient.write_bytes(patient_member)
        catalog = self.root / "catalog.json"
        write_json(catalog, [
            {"subjectId": "p-train", "ctSeries": {"seriesInstanceUID": "suid-train"}},
            {"subjectId": "p-test", "ctSeries": {"seriesInstanceUID": "suid-test"}},
            {"subjectId": "p-test2", "ctSeries": {"seriesInstanceUID": "suid-test2"}},
        ])
        splits = self.root / "splits.json"
        write_json(splits, {"partitions": {"p-train": "gallery", "p-test": "test", "p-test2": "test"}})
        out = self.root / "out.json"
        code = au.main(self._main_args(archive, fold, catalog, splits, patient=patient))
        self.assertEqual(code, 0)
        payload = json.loads(out.read_text(encoding="utf-8"))
        self.assertEqual(payload["status"], "KNOWN_OVERLAP")
        self.assertNotIn("rawIntersections", payload)
        self.assertEqual(payload["evidence"]["seriesFoldMember"], au.SERIES_FOLD_MEMBER)
        self.assertEqual(payload["evidence"]["patientFoldMember"], au.PATIENT_FOLD_MEMBER)
        self.assertEqual(payload["evidence"]["archiveSha256"], au.sha256_file(archive))


if __name__ == "__main__":
    unittest.main()
