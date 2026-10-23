import gzip
import sys
import tempfile
import unittest
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prepare_aic_evidence as pe


def write_gzip_csv(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if not rows:
        return
    fields = list(rows[0])
    with gzip.open(path, "wt", encoding="utf-8", newline="") as f:
        f.write(",".join(fields) + "\n")
        for row in rows:
            f.write(",".join(str(row.get(k, "")) for k in fields) + "\n")


class QuotaSplitTest(unittest.TestCase):
    def test_seed_changes_order_and_quotas(self):
        subjects = [f"subj-{i:03d}" for i in range(60)]
        a, _ = pe.quota_split(subjects, seed=1)
        b, _ = pe.quota_split(subjects, seed=2)
        self.assertEqual(Counter(a.values()), Counter(b.values()))
        self.assertGreaterEqual(sum(1 for v in a.values() if v == "test"), 20)
        self.assertGreaterEqual(sum(1 for v in a.values() if v == "development"), 10)
        self.assertNotEqual(a, b)  # seed is effective

    def test_shortfall_when_too_few_subjects(self):
        split, shortfall = pe.quota_split([f"subj-{i}" for i in range(15)], seed=1)
        self.assertGreater(shortfall["triageTest"], 0)
        self.assertEqual(set(split.values()), {"test"})


class TrainingOverlapTest(unittest.TestCase):
    def test_fail_closed_without_model_inventory(self):
        audit = pe.training_overlap_audit(None, {"a": "train"}, {"a", "b"})
        self.assertEqual(audit["status"], "UNKNOWN")
        self.assertFalse(audit["clinicalScorable"])

    def test_proof_must_bind_to_cohort_sha(self):
        audit = pe.training_overlap_audit(
            [{"modelId": "m", "trainingDisclosed": True, "proofSha": "x"}],
            {"a": "train"}, {"b"}, cohort_binding_sha="y")
        self.assertEqual(audit["status"], "UNKNOWN")
        self.assertFalse(audit["clinicalScorable"])

    def test_invalid_model_entry_fails_closed(self):
        audit = pe.training_overlap_audit(
            ["not-a-dict"], {"a": "train"}, {"b"}, cohort_binding_sha="p")
        self.assertEqual(audit["status"], "UNKNOWN")
        self.assertFalse(audit["clinicalScorable"])

    def test_local_cohort_no_match_is_not_scorable(self):
        audit = pe.training_overlap_audit(
            [{"modelId": "m", "trainingDisclosed": True, "proofSha": "p"}],
            {"a": "train"}, {"b", "c"}, cohort_binding_sha="p")
        self.assertEqual(audit["status"], "LOCAL_COHORT_NO_MATCH")
        self.assertEqual(audit["localOverlapCount"], 0)
        self.assertFalse(audit["clinicalScorable"])


class CrossPartitionTest(unittest.TestCase):
    def test_missing_subject_is_conflict(self):
        conflicts, _ = pe.detect_cross_partition([{"subjectId": "x"}], {}, ("roiUid",))
        self.assertTrue(conflicts)

    def test_lidc_deep_identifiers(self):
        rec = {"selectedAnnotation": {"segSHA256": "abc", "sourceInstances": ["u1"]}}
        ids = pe.lidc_identity_values(rec)
        self.assertIn("segSHA256", ids)
        self.assertIn("sourceSOPInstanceUID", ids)


class SourceLabelTest(unittest.TestCase):
    def test_mimic_keeps_missing_acuity_and_context(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            triage = root / "physionet" / "mimic-iv-ed-demo" / "2.2" / "ed" / "triage.csv.gz"
            write_gzip_csv(triage, [
                {"subject_id": "10001", "acuity": "3", "chiefcomplaint": "cough"},
                {"subject_id": "10002", "acuity": "", "chiefcomplaint": "pain"},
            ])
            sha = pe.sha256_file(triage)
            (root / "physionet" / "mimic-iv-ed-demo" / "2.2" / "SHA256SUMS.txt").write_text(
                f"{sha}  ed/triage.csv.gz\n", encoding="utf-8")
            result = pe.extract_mimic_labels(root)
            by_subject = {l["subjectId"]: l for l in result["labels"]}
            self.assertEqual(by_subject["10001"]["sourceLabelStatus"], "SOURCE_RAW")
            self.assertEqual(by_subject["10002"]["sourceLabelStatus"], "SOURCE_LABEL_MISSING")
            for label in result["labels"]:
                self.assertNotEqual(label["sourceLabelStatus"], "ADJUDICATED")
            triage_labels = [l for l in result["labels"] if l["domain"] == "triage"]
            self.assertTrue(any("chiefComplaint" in l["fields"] for l in triage_labels))


class MimicShaTest(unittest.TestCase):
    def _write_sums(self, root: Path, entries: dict[str, str]) -> None:
        root.mkdir(parents=True, exist_ok=True)
        (root / "SHA256SUMS.txt").write_text(
            "\n".join(f"{sha}  {rel}" for rel, sha in entries.items()) + "\n", encoding="utf-8")

    def test_sha_mismatch_raises(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp) / "mimic-iv-demo" / "2.2"
            f = root / "hosp" / "labevents.csv.gz"
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_bytes(b"data")
            self._write_sums(root, {"hosp/labevents.csv.gz": "0" * 64})
            with self.assertRaises(ValueError):
                pe._verify_mimic_sha256sums([f])

    def test_relative_path_not_basename_across_datasets(self):
        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            f1 = base / "mimic-iv-demo" / "2.2" / "hosp" / "x.csv.gz"
            f2 = base / "mimic-iv-ed-demo" / "2.2" / "ed" / "x.csv.gz"
            f1.parent.mkdir(parents=True, exist_ok=True)
            f2.parent.mkdir(parents=True, exist_ok=True)
            f1.write_bytes(b"a")
            f2.write_bytes(b"b")
            self._write_sums(base / "mimic-iv-demo" / "2.2", {"hosp/x.csv.gz": pe.sha256_bytes(b"a")})
            self._write_sums(base / "mimic-iv-ed-demo" / "2.2", {"ed/x.csv.gz": pe.sha256_bytes(b"b")})
            pe._verify_mimic_sha256sums([f1, f2])  # no raise: same basename disambiguated by relative path


class FreezeOutputsTest(unittest.TestCase):
    def _mk(self):
        manifest = pe.build_manifest(
            freeze_name="f1", seed=1, subject_split={"s1": "test", "s2": "train"},
            source_files=[], derived_relations=[],
            cross_partition={"pass": True}, training_overlap={"status": "UNKNOWN"})
        labels = {"triage": [{
            "subjectId": "s1", "domain": "triage", "sourceFileSha256": "x",
            "locator": "triage.csv.gz#0", "fields": {"chiefComplaint": "cough", "acuity": "3"}}]}
        return manifest, labels, {"s1": "test", "s2": "train"}

    def test_idempotent(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "out"
            manifest, labels, split = self._mk()
            d1 = pe.write_private_bundle(out, "f1", manifest, labels, split)
            d2 = pe.write_private_bundle(out, "f1", manifest, labels, split)
            self.assertEqual(d1, d2)
            self.assertTrue((d2 / "manifest.json").is_file())

    def test_source_change_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "out"
            manifest, labels, split = self._mk()
            pe.write_private_bundle(out, "f1", manifest, labels, split)
            changed = dict(manifest)
            changed["seed"] = 99
            with self.assertRaises(FileExistsError):
                pe.write_private_bundle(out, "f1", changed, labels, split)

    def test_workpackage_tamper_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "out"
            manifest, labels, split = self._mk()
            d = pe.write_private_bundle(out, "f1", manifest, labels, split)
            (d / "blind-workpackages" / "triage.json").write_text("tampered", encoding="utf-8")
            with self.assertRaises(FileExistsError):
                pe.write_private_bundle(out, "f1", manifest, labels, split)

    def test_missing_frozen_file_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / "out"
            manifest, labels, split = self._mk()
            d = pe.write_private_bundle(out, "f1", manifest, labels, split)
            (d / "source-labels" / "triage.json").unlink()
            with self.assertRaises(FileExistsError):
                pe.write_private_bundle(out, "f1", manifest, labels, split)


if __name__ == "__main__":
    unittest.main()
