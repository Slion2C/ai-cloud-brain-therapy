"""All patient IDs, labels, access attestations and clinical text are synthetic."""
import contextlib
import csv
import gzip
import hashlib
import io
import json
import os
import stat
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import prepare_aic_sources as prep


def write_table(path, rows, *, compressed=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    text = io.StringIO(newline="")
    writer = csv.DictWriter(text, fieldnames=list(rows[0]))
    writer.writeheader()
    writer.writerows(rows)
    data = text.getvalue().encode("utf-8")
    path.write_bytes(gzip.compress(data, mtime=0) if compressed else data)


def registry(root, source_id="mimic-iv-ed", version="2.2", files=("ed/triage.csv",), *, pending=False):
    return {"schema": "aic-source-access-v1", "sources": [{
        "sourceId": source_id, "version": version, "accessStatus": "PENDING" if pending else "VERIFIED",
        "credentialingVerified": not pending, "trainingVerified": not pending, "duaVerified": not pending,
        "verifiedAt": None if pending else "2026-10-12T08:00:00Z", "attestationSha256": None if pending else "a" * 64,
        "officialChecksum": {"status": "PENDING" if pending else "VERIFIED", "manifestSha256": None if pending else "b" * 64,
                             "files": [] if pending else [{"relativePath": name, "sha256": hashlib.sha256((root / name).read_bytes()).hexdigest()} for name in files]},
    }]}


class NoSourceAccess:
    def __fspath__(self):
        raise AssertionError("source conversion before authorization")


class AuthorizedFreezeTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="aic-freeze-synthetic-unit-")
        self.base = Path(self.tmp.name)
        self.root = self.base / "sources"
        self.root.mkdir()
        self.output = self.base / "private-out"

    def tearDown(self):
        self.tmp.cleanup()

    def prepare(self, payload, *, source="mimic-iv-ed@2.2", freeze="synthetic-freeze", **kwargs):
        return prep.prepare_sources(payload, source=source, source_root=self.root,
                                    out_root=self.output, freeze_name=freeze, **kwargs)

    def labels(self, freeze="synthetic-freeze"):
        return json.loads((self.output / freeze / "source-labels" / "triage.json").read_text(encoding="utf-8"))["labels"]

    def blind(self, freeze="synthetic-freeze"):
        return json.loads((self.output / freeze / "blind-workpackages" / "triage.json").read_text(encoding="utf-8"))["items"]

    def write_mimic(self, *, compressed=False):
        name = "ed/triage.csv.gz" if compressed else "ed/triage.csv"
        write_table(self.root / name, [
            {"subject_id": "synthetic-shared-patient", "stay_id": "synthetic-encounter-a", "acuity": "2", "chiefcomplaint": "synthetic-cough"},
            {"subject_id": "synthetic-missing-label", "stay_id": "synthetic-encounter-b", "acuity": "", "chiefcomplaint": "synthetic-pain"},
            {"subject_id": "", "stay_id": "synthetic-encounter-c", "acuity": "3", "chiefcomplaint": "synthetic-headache"},
        ], compressed=compressed)
        return registry(self.root, files=(name,))

    def write_mietic(self, count=50):
        rows = [{"\ufeffsubject_id": "synthetic-shared-patient" if index == 0 else f"synthetic-mietic-{index}",
                 "acuity": "" if index == 1 else str(index % 5 + 1),
                 "Expert 1 Opinion": "AGREE", "Expert 2 Opinion": "DISAGREE", "Expert 3 Opinion": "UNCERTAIN",
                 "Final Decision": "RETAIN" if index < 36 else "REMOVE"} for index in range(count)]
        write_table(self.root / "MIETIC-validate-samples.csv", rows)
        return registry(self.root, "mietic", "1.0.0", files=("MIETIC-validate-samples.csv",))

    def test_no_source_stat_open_or_enumeration_before_authorization(self):
        payload = registry(self.root, pending=True)
        with patch.object(Path, "lstat", side_effect=AssertionError("premature source stat")), \
             patch.object(Path, "open", side_effect=AssertionError("premature source open")), \
             patch.object(os, "open", side_effect=AssertionError("premature descriptor open")), \
             patch.object(os, "walk", side_effect=AssertionError("premature enumeration")):
            result = prep.prepare_sources(payload, source="mimic-iv-ed@2.2", source_root=NoSourceAccess(),
                                          out_root=NoSourceAccess(), freeze_name="synthetic-freeze")
        self.assertEqual(result["status"], "PREPARATION_BLOCKED")
        self.assertIn("SOURCE_ACCESS_PENDING", result["reasonCodes"])
        self.assertFalse(self.output.exists())

    def test_declared_checksum_mismatch_blocks_without_csv_parsing(self):
        payload = self.write_mimic()
        payload["sources"][0]["officialChecksum"]["files"][0]["sha256"] = "0" * 64
        with patch.object(prep, "_read_table", side_effect=AssertionError("unverified source parsed")):
            result = self.prepare(payload)
        self.assertIn("FILE_SHA256_MISMATCH", result["reasonCodes"])
        self.assertFalse(self.output.exists())

    def test_pending_official_checksums_block_all_source_io_even_with_access_verified(self):
        payload = registry(self.root, pending=True)
        payload["sources"][0].update({"accessStatus": "VERIFIED", "credentialingVerified": True,
                                       "trainingVerified": True, "duaVerified": True,
                                       "verifiedAt": "2026-10-12T08:00:00Z", "attestationSha256": "a" * 64})
        with patch.object(Path, "lstat", side_effect=AssertionError("pending checksum source stat")), \
             patch.object(os, "open", side_effect=AssertionError("pending checksum source read")):
            report = prep.prepare_sources(payload, source="mimic-iv-ed@2.2", source_root=NoSourceAccess(),
                                          out_root=NoSourceAccess(), freeze_name="synthetic-pending")
        self.assertIn("OFFICIAL_CHECKSUM_PENDING", report["reasonCodes"])

    def test_mimic_missing_subjects_and_acuity_remain_in_private_denominator(self):
        for compressed in (False, True):
            payload = self.write_mimic(compressed=compressed)
            freeze = f"synthetic-freeze-{compressed}"
            result = self.prepare(payload, freeze=freeze)
            self.assertEqual(result["status"], "FROZEN_FOR_LABEL_REVIEW")
            self.assertEqual(result["sourceRowDenominator"], 3)
            self.assertEqual(result["rowsWithoutPatientIdentity"], 1)
            labels = self.labels(freeze)
            self.assertEqual(len(labels), 3)
            missing_subject = next(label for label in labels if label["subjectId"] is None)
            self.assertIsNone(missing_subject["split"])
            self.assertIn("MISSING_SUBJECT_ID", missing_subject["exclusionReasons"])
            missing_acuity = next(label for label in labels if label["publisherReference"]["acuity"] is None)
            self.assertIn("PUBLISHER_ACUITY_MISSING_OR_INVALID", missing_acuity["exclusionReasons"])
            self.assertTrue(all(label["sourceLabelStatus"] == "PUBLISHER_LABEL" for label in labels))
            self.assertFalse(result["clinicalMetricsEligible"])
            self.assertEqual(result["trainingOverlap"], "UNKNOWN")

    def test_mietic_retains_all_50_and_remove_decisions_without_instruction_mapping(self):
        payload = self.write_mietic()
        # This undeclared instruction table must never be read or joined.
        (self.root / "MIETIC.csv").write_text("synthetic-instruction-unrelated-patient", encoding="utf-8")
        result = self.prepare(payload, source="mietic@1.0.0")
        self.assertEqual(result["status"], "FROZEN_FOR_LABEL_REVIEW")
        self.assertEqual(result["sourceRowDenominator"], 50)
        self.assertEqual(result["publisherDecisionCounts"], {"RETAIN": 36, "REMOVE": 14})
        labels = self.labels()
        self.assertEqual(len(labels), 50)
        self.assertEqual(sum("PUBLISHER_REMOVE" in label["exclusionReasons"] for label in labels), 14)
        self.assertEqual(sum(label["publisherReference"]["acuity"] is None for label in labels), 1)
        self.assertTrue(all(label["fields"] == {} for label in labels))
        self.assertIn("MIETIC_INSTRUCTIONS_PATIENT_MAPPING_NOT_INFERRED", result["knownUnmetConditions"])

    def test_same_raw_patient_has_same_split_and_pseudonym_across_sources_and_cohort_sizes(self):
        mimic = self.write_mimic()
        mietic = self.write_mietic()
        self.prepare(mimic, freeze="synthetic-mimic")
        self.prepare(mietic, source="mietic@1.0.0", freeze="synthetic-mietic")
        first = next(row for row in self.labels("synthetic-mimic") if row["subjectId"] == "mimic:synthetic-shared-patient")
        second = next(row for row in self.labels("synthetic-mietic") if row["subjectId"] == "mimic:synthetic-shared-patient")
        self.assertEqual(first["split"], second["split"])
        maps = [json.loads((self.output / freeze / "private" / "patient-map.json").read_text()) for freeze in ("synthetic-mimic", "synthetic-mietic")]
        self.assertEqual(maps[0][first["subjectId"]], maps[1][second["subjectId"]])
        self.assertEqual(first["split"], prep.evidence.deterministic_partition(first["subjectId"], 42, (60, 20, 20)))

    def test_publisher_reference_and_outcomes_are_absent_from_blind_model_and_reviewer_context(self):
        # Ensure a deterministic test patient exists without adjusting splitting.
        patient = next(f"synthetic-patient-{index}" for index in range(1000)
                       if prep.evidence.deterministic_partition(f"mimic:synthetic-patient-{index}", 42) == "test")
        write_table(self.root / "ed/triage.csv", [{
            "subject_id": patient, "stay_id": "synthetic-stay", "acuity": "2", "chiefcomplaint": "synthetic-blind-complaint",
            "expectedEsi": "synthetic-private-gold", "diagnosis": "synthetic-private-diagnosis", "output": "synthetic-private-response",
        }])
        write_table(self.root / "ed/edstays.csv", [{
            "subject_id": patient, "stay_id": "synthetic-stay", "gender": "F", "arrival_transport": "WALK IN",
            "disposition": "synthetic-private-outcome", "outtime": "synthetic-private-time",
        }])
        result = self.prepare(registry(self.root, files=("ed/triage.csv", "ed/edstays.csv")))
        self.assertEqual(result["status"], "FROZEN_FOR_LABEL_REVIEW")
        source_label = self.labels()[0]
        self.assertEqual(source_label["publisherReference"]["acuity"], "2")
        items = self.blind()
        self.assertEqual(len(items), 1)
        self.assertEqual(items[0]["caseId"], source_label["caseId"])
        self.assertEqual(items[0]["context"], {"chiefcomplaint": "synthetic-blind-complaint", "gender": "F", "arrival_transport": "WALK IN"})
        serialized = json.dumps(items)
        for forbidden in ("acuity", "expectedEsi", "publisherReference", "diagnosis", "disposition", "synthetic-private", patient):
            self.assertNotIn(forbidden, serialized)
        self.assertIsNone(items[0]["clinicalLabel"])

    def test_idempotence_and_source_seed_workpackage_and_manifest_changes_are_rejected(self):
        payload = self.write_mimic()
        first = self.prepare(payload)
        manifest_path = self.output / "synthetic-freeze" / "manifest.json"
        before = manifest_path.stat().st_mtime_ns
        self.assertEqual(first, self.prepare(payload))
        self.assertEqual(before, manifest_path.stat().st_mtime_ns)
        self.assertIn("FREEZE_CONTENT_CHANGED", self.prepare(payload, seed=43)["reasonCodes"])
        # Changed bytes plus an updated valid checksum still cannot overwrite a freeze.
        path = self.root / "ed/triage.csv"
        path.write_text(path.read_text().replace("synthetic-cough", "synthetic-new-context"), encoding="utf-8")
        changed = registry(self.root)
        self.assertIn("FREEZE_CONTENT_CHANGED", self.prepare(changed)["reasonCodes"])
        # Separate freezes test content and manifest tampering independently.
        self.prepare(changed, freeze="synthetic-tamper")
        workpackage = self.output / "synthetic-tamper" / "blind-workpackages" / "triage.json"
        workpackage.write_text("synthetic-tamper", encoding="utf-8")
        self.assertIn("FREEZE_CONTENT_CHANGED", self.prepare(changed, freeze="synthetic-tamper")["reasonCodes"])
        self.prepare(changed, freeze="synthetic-manifest")
        manifest = self.output / "synthetic-manifest" / "manifest.json"
        data = json.loads(manifest.read_text())
        data["seed"] = 999
        manifest.write_text(json.dumps(data), encoding="utf-8")
        self.assertIn("FREEZE_CONTENT_CHANGED", self.prepare(changed, freeze="synthetic-manifest")["reasonCodes"])

    def test_freeze_names_and_unsupported_imaging_never_access_sources(self):
        payload = registry(self.root, pending=True)
        for freeze in ("../outside", "/absolute", "nested/name", "C:\\outside", ".", "..", "NUL", "trailing."):
            report = prep.prepare_sources(payload, source="mimic-iv-ed@2.2", source_root=NoSourceAccess(),
                                          out_root=NoSourceAccess(), freeze_name=freeze)
            self.assertIn("FREEZE_NAME_INVALID", report["reasonCodes"])
        payload["sources"][0].update({"sourceId": "vindr-cxr", "version": "1.0.0", "accessStatus": "VERIFIED",
                                       "credentialingVerified": True, "trainingVerified": True, "duaVerified": True,
                                       "verifiedAt": "2026-10-12T08:00:00Z", "attestationSha256": "a" * 64})
        report = prep.prepare_sources(payload, source="vindr-cxr@1.0.0", source_root=NoSourceAccess(),
                                      out_root=NoSourceAccess(), freeze_name="synthetic-imaging")
        self.assertIn("IMAGING_PATIENT_IDENTITY_REQUIRES_REVIEW", report["reasonCodes"])

    def test_aggregate_report_and_cli_errors_never_echo_raw_values_or_paths(self):
        payload = self.write_mimic()
        report = self.prepare(payload)
        serialized = json.dumps(report)
        for private in (str(self.root), str(self.output), "synthetic-shared-patient", "synthetic-cough", "ed/triage.csv"):
            self.assertNotIn(private, serialized)
        stream = io.StringIO()
        with contextlib.redirect_stdout(stream), contextlib.redirect_stderr(io.StringIO()):
            status = prep.main(["--synthetic-unknown-private-argument"])
        self.assertEqual(status, 2)
        self.assertNotIn("synthetic-unknown-private-argument", stream.getvalue())
        self.assertEqual(json.loads(stream.getvalue())["reasonCodes"], ["ARGUMENTS_INVALID"])

    def test_cli_creates_private_bundle_and_aggregate_report(self):
        payload = self.write_mimic()
        declaration = self.base / "access.json"
        declaration.write_text(json.dumps(payload), encoding="utf-8")
        report = self.base / "reports" / "aggregate.json"
        task = self.base / "task.json"
        task.write_text(json.dumps({"triage": {"productFields": ["actualEsi"], "referenceFields": ["acuity"], "labelStatus": "PENDING"}}), encoding="utf-8")
        arguments = ["--source-access-registry", str(declaration), "--source", "mimic-iv-ed@2.2",
                     "--source-root", str(self.root), "--out-root", str(self.output), "--freeze-name", "synthetic-cli",
                     "--seed", "42", "--task-inputs", str(task), "--report", str(report)]
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(prep.main(arguments), 0)
            self.assertEqual(prep.main(arguments), 0)
        result = json.loads(report.read_text())
        self.assertFalse(result["clinicalMetricsEligible"])
        self.assertIn("ACUITY_IS_NOT_ESI", result["taskCompatibility"]["tasks"]["triage"]["reasonCodes"])
        if os.name != "nt":
            for directory, directories, files in os.walk(self.output):
                self.assertEqual(stat.S_IMODE(Path(directory).stat().st_mode), 0o700)
                for name in files:
                    self.assertEqual(stat.S_IMODE((Path(directory) / name).stat().st_mode), 0o600)
            self.assertEqual(stat.S_IMODE(report.stat().st_mode), 0o600)

    def test_output_symlink_and_extra_frozen_files_are_rejected(self):
        payload = self.write_mimic()
        self.prepare(payload)
        (self.output / "synthetic-freeze" / "unexpected.json").write_text("synthetic-extra", encoding="utf-8")
        self.assertIn("FREEZE_CONTENT_CHANGED", self.prepare(payload)["reasonCodes"])
        linked = self.base / "linked-out"
        try:
            linked.symlink_to(self.output, target_is_directory=True)
        except (OSError, NotImplementedError):
            self.skipTest("synthetic output symlink unavailable")
        result = prep.prepare_sources(payload, source="mimic-iv-ed@2.2", source_root=self.root,
                                      out_root=linked, freeze_name="synthetic-other")
        self.assertIn("OUTPUT_SYMLINK_REJECTED", result["reasonCodes"])

    def test_freeze_target_inside_source_and_blank_or_duplicate_rows_fail_closed(self):
        payload = self.write_mimic()
        result = prep.prepare_sources(payload, source="mimic-iv-ed@2.2", source_root=self.root,
                                      out_root=self.root.parent, freeze_name=self.root.name)
        self.assertIn("OUTPUT_INSIDE_SOURCE_REJECTED", result["reasonCodes"])
        path = self.root / "ed/triage.csv"
        text = path.read_text()
        path.write_text(text + text.splitlines()[1] + "\n\n", encoding="utf-8")
        result = self.prepare(registry(self.root))
        self.assertEqual(result["sourceRowDenominator"], 5)
        labels = self.labels()
        self.assertEqual(len({label["caseId"] for label in labels}), 5)
        self.assertEqual(sum("DUPLICATE_SOURCE_RECORD" in label["exclusionReasons"] for label in labels), 1)
        self.assertEqual(result["rowsWithoutPatientIdentity"], 2)


if __name__ == "__main__":
    unittest.main()
