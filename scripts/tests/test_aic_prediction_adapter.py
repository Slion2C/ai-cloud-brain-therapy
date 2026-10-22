"""Synthetic fixtures only; no source records, model calls or clinical evidence."""

import json
import os
from pathlib import Path
import stat
import subprocess
import sys
import tempfile
import unittest

from scripts.adapt_aic_predictions import adapt_predictions


HASH = "a" * 64
MARKER = "synthetic-private-patient-and-model-text"
SCRIPT = Path(__file__).resolve().parents[1] / "adapt_aic_predictions.py"


def inputs(domain="triage", expected=None, response=None):
    expected = {"expectedEsi": 2} if expected is None else expected
    response = {"actualEsi": 2} if response is None else response
    cohort = {
        "schema": "aic-frozen-cohort-v1", "frozenTestSetSha256": HASH,
        "cases": [{"caseId": MARKER, "subjectId": MARKER, "split": "test", "domain": domain,
                   "expectedFields": expected, "labelStatus": "LABELED"}],
    }
    predictions = {
        "schema": "aic-product-predictions-v1", "frozenTestSetSha256": HASH,
        "modelRevision": MARKER, "predictionMode": "REAL_MODEL",
        "rows": [{"caseId": MARKER, "predictionStatus": "SUCCEEDED", "response": response}],
    }
    return cohort, predictions


class PredictionAdapterTests(unittest.TestCase):
    def test_exact_triage_fields_and_existing_department_emergency_aliases(self):
        cohort, predictions = inputs(expected={"expectedEsi": 2, "expectedRedFlag": True}, response={
            "actualEsi": 2, "actualRedFlag": True, "actualTop3": ["synthetic-department"],
            "recommendedDepartment": {"name": "synthetic-department"}, "emergency": False,
            "reason": MARKER, "expectedEsi": 5,
        })
        predictions["rows"][0]["modelCalled"] = True
        private, report = adapt_predictions(cohort, predictions)
        case = private["cases"][0]
        self.assertEqual(case["predictionStatus"], "OK")
        self.assertEqual(case["response"], {"actualEsi": 2, "actualRedFlag": True,
            "actualTop3": ["synthetic-department"], "actualDepartment": "synthetic-department",
            "actualEmergencyDecision": False})
        self.assertTrue(case["modelCalled"])
        self.assertEqual(case["expectedFields"]["expectedEsi"], 2)
        self.assertNotIn("expectedEsi", case["response"])
        self.assertEqual(report["status"], "ADAPTED")
        self.assertFalse(report["clinicalMetricsEligible"])

    def test_lab_and_prescription_exact_fields_are_distinct(self):
        fixtures = [
            ("lab", {"expectedCritical": True}, {"actualAbnormalItems": ["synthetic-test"], "actualCritical": True}),
            ("prescription", {"expectedUnsafe": False}, {"actualCovered": True, "actualUnsafe": False}),
        ]
        for domain, expected, response in fixtures:
            cohort, predictions = inputs(domain, expected, response)
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(private["cases"][0]["response"], response)
            self.assertEqual(report["counts"]["adaptedPredictions"], 1)

    def test_proxy_fields_never_become_clinical_actual_fields(self):
        fixtures = [
            ("triage", {"expectedEsi": 2}, {"acuity": 2, "risk": "high", "reason": MARKER}),
            ("lab", {"expectedCritical": True}, {"abnormal": True, "critical": "yes"}),
            ("prescription", {"expectedUnsafe": True}, {"knowledgeCoverage": True, "unsafe": "yes"}),
        ]
        for domain, expected, response in fixtures:
            cohort, predictions = inputs(domain, expected, response)
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(private["cases"][0]["response"], {})
            self.assertEqual(private["cases"][0]["predictionStatus"], "FAILED")
            self.assertIn("EXPLICIT_OUTPUT_FIELDS_MISSING", report["reasonCodes"])

    def test_abnormal_and_coverage_outputs_do_not_invent_safety_flags(self):
        for domain, expected, response in [
            ("lab", {"expectedCritical": True}, {"actualAbnormalItems": []}),
            ("prescription", {"expectedUnsafe": True}, {"actualCovered": True}),
        ]:
            cohort, predictions = inputs(domain, expected, response)
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(private["cases"][0]["response"], response)
            self.assertNotIn("actualCritical", private["cases"][0]["response"])
            self.assertNotIn("actualUnsafe", private["cases"][0]["response"])
            self.assertFalse(report["clinicalMetricsEligible"])

    def test_empty_absent_outputs_never_imply_negative_results(self):
        for response in [{}, None, {"actualEsi": ""}, {"actualRedFlag": None}, {"actualTop3": []}]:
            cohort, predictions = inputs(response=response if response is not None else {})
            predictions["rows"][0]["response"] = response
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(private["cases"][0]["response"], {})
            self.assertEqual(report["counts"]["invalidPredictions"], 1)

    def test_strict_types_and_field_conflicts_reject_whole_response(self):
        for response in [
            {"actualEsi": True}, {"actualEsi": "2"}, {"actualEsi": 2.0}, {"actualEsi": 0}, {"actualEsi": 6},
            {"actualEsi": 2, "actualRedFlag": 1}, {"actualTop3": ["ok", 1]}, {"actualTop3": ["ok", "ok"]},
            {"actualDepartment": "a", "recommendedDepartment": {"name": "b"}},
            {"actualEmergencyDecision": True, "emergency": False},
        ]:
            cohort, predictions = inputs(response=response)
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(private["cases"][0]["response"], {}, repr(response))
            self.assertEqual(report["counts"]["invalidPredictions"], 1)

    def test_missing_failed_and_invalid_predictions_keep_fixed_test_cohort(self):
        cohort, predictions = inputs()
        cohort["cases"] += [dict(cohort["cases"][0], caseId="synthetic-second", subjectId="synthetic-second"),
                            dict(cohort["cases"][0], caseId="synthetic-third", subjectId="synthetic-third")]
        predictions["rows"][0]["predictionStatus"] = "FAILED"
        predictions["rows"].append({"caseId": "synthetic-second", "predictionStatus": "UNKNOWN", "response": {"actualEsi": 1}})
        private, report = adapt_predictions(cohort, predictions)
        self.assertEqual(len(private["cases"]), 3)
        self.assertEqual(report["counts"]["eligibleTestCases"], 3)
        self.assertEqual(report["counts"]["failedPredictions"], 1)
        self.assertEqual(report["counts"]["invalidPredictions"], 1)
        self.assertEqual(report["counts"]["missingPredictions"], 1)
        self.assertEqual([case["predictionStatus"] for case in private["cases"]], ["FAILED", "FAILED", "NOT_RUN"])
        self.assertTrue(all(case["response"] == {} for case in private["cases"]))

    def test_duplicate_foreign_and_invalid_case_metadata_reject_without_dropping(self):
        for mutation, code in [
            (lambda c, p: p["rows"].append(dict(p["rows"][0])), "DUPLICATE_PREDICTION_CASE_ID"),
            (lambda c, p: p["rows"].append(dict(p["rows"][0], caseId="synthetic-foreign")), "UNKNOWN_PREDICTION_CASE_ID"),
            (lambda c, p: c["cases"].append(dict(c["cases"][0])), "DUPLICATE_COHORT_CASE_ID"),
            (lambda c, p: c["cases"].append(None), "COHORT_CASE_INVALID"),
            (lambda c, p: c["cases"][0].update(subjectId=None), "COHORT_CASE_METADATA_INVALID"),
        ]:
            cohort, predictions = inputs(); mutation(cohort, predictions)
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(len(private["cases"]), len(cohort["cases"]))
            self.assertTrue(all(case["response"] == {} for case in private["cases"]))
            self.assertIn(code, report["reasonCodes"])
            self.assertNotIn(MARKER, json.dumps(report))

    def test_hash_schema_mode_and_revision_require_exact_contract(self):
        for mutation, code in [
            (lambda c, p: p.update(frozenTestSetSha256="b" * 64), "FROZEN_TEST_SET_HASH_MISMATCH"),
            (lambda c, p: p.update(frozenTestSetSha256=HASH + "\n"), "FROZEN_TEST_SET_HASH_INVALID"),
            (lambda c, p: c.update(frozenTestSetSha256="A" * 64), "FROZEN_TEST_SET_HASH_INVALID"),
            (lambda c, p: c.update(schema="unknown"), "COHORT_SCHEMA_INVALID"),
            (lambda c, p: p.update(schema="unknown"), "PREDICTIONS_SCHEMA_INVALID"),
            (lambda c, p: p.update(predictionMode="UNKNOWN"), "PREDICTION_MODE_INVALID"),
            (lambda c, p: p.update(modelRevision=""), "MODEL_REVISION_MISSING"),
        ]:
            cohort, predictions = inputs(); mutation(cohort, predictions)
            private, report = adapt_predictions(cohort, predictions)
            self.assertIn(code, report["reasonCodes"])
            self.assertEqual(private["cases"][0]["response"], {})

    def test_invalid_expected_fields_and_cross_domain_actual_fields_fail_closed(self):
        cohort, predictions = inputs(expected={"acuity": 2})
        private, report = adapt_predictions(cohort, predictions)
        self.assertIn("EXPECTED_FIELDS_INVALID", report["reasonCodes"])
        self.assertEqual(len(private["cases"]), 1)
        self.assertEqual(private["cases"][0]["response"], {})
        cohort, predictions = inputs(response={"actualEsi": 2, "actualUnsafe": False})
        private, report = adapt_predictions(cohort, predictions)
        self.assertIn("UNSUPPORTED_ACTUAL_FIELD", report["reasonCodes"])
        self.assertEqual(private["cases"][0]["response"], {})

    def test_malformed_structured_roots_do_not_echo_or_throw_untrusted_values(self):
        for cohort, predictions in [(None, {}), ([], []), ({"cases": [MARKER]}, {"rows": [MARKER]})]:
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(report["status"], "UNSCORABLE")
            self.assertNotIn(MARKER, json.dumps(report))
            self.assertTrue(all(case["response"] == {} for case in private["cases"]))

    def test_overlap_and_pending_labels_are_never_promoted_to_clinical_eligibility(self):
        for mode in ["REAL_MODEL", "LOCAL_CPU_DEMO", "AI_SIMULATED"]:
            cohort, predictions = inputs()
            predictions["predictionMode"] = mode
            cohort["trainingOverlap"] = {"status": "UNKNOWN"}
            cohort["cases"][0]["labelStatus"] = "PENDING"
            private, report = adapt_predictions(cohort, predictions)
            self.assertEqual(private["predictionMode"], mode)
            self.assertEqual(private["modelRevision"], MARKER)
            self.assertEqual(private["cases"][0]["labelStatus"], "PENDING")
            self.assertEqual(report["trainingOverlapStatus"], "NOT_VERIFIED")
            self.assertFalse(report["clinicalMetricsEligible"])
            self.assertFalse(report["clinicalUse"])

    def test_non_test_and_explicit_exclusions_remain_in_private_cohort(self):
        cohort, predictions = inputs()
        cohort["cases"] += [dict(cohort["cases"][0], caseId="synthetic-excluded", excludeReason=MARKER),
                            dict(cohort["cases"][0], caseId="synthetic-dev", split="development")]
        private, report = adapt_predictions(cohort, predictions)
        self.assertEqual(len(private["cases"]), 3)
        self.assertEqual(report["counts"]["testCases"], 2)
        self.assertEqual(report["counts"]["excludedTestCases"], 1)
        self.assertEqual(report["counts"]["eligibleTestCases"], 1)
        self.assertNotIn(MARKER, json.dumps(report))

    def test_no_private_values_ids_text_or_extra_metadata_enter_aggregate_report(self):
        cohort, predictions = inputs(response={"actualDepartment": MARKER, "reason": MARKER})
        cohort["sourcePath"] = MARKER; predictions["prompt"] = MARKER
        private, report = adapt_predictions(cohort, predictions)
        self.assertIn(MARKER, json.dumps(private))
        self.assertNotIn(MARKER, json.dumps(report))
        self.assertNotIn("sourcePath", json.dumps(private))
        self.assertNotIn("prompt", json.dumps(private))
        self.assertNotIn("reason", private["cases"][0]["response"])

    def test_input_objects_are_not_mutated_or_shared_with_output(self):
        cohort, predictions = inputs(response={"actualTop3": ["synthetic-department"]})
        snapshot = json.dumps([cohort, predictions], sort_keys=True)
        private, _ = adapt_predictions(cohort, predictions)
        private["cases"][0]["response"]["actualTop3"].clear()
        self.assertEqual(json.dumps([cohort, predictions], sort_keys=True), snapshot)

    def test_cli_writes_private_outputs_with_generic_failure_diagnostics(self):
        with tempfile.TemporaryDirectory(prefix="synthetic-adapter-") as temporary:
            directory = Path(temporary)
            cohort_path = directory / "cohort.json"; prediction_path = directory / "predictions.json"
            private_path = directory / "private.json"; report_path = directory / "report.json"
            cohort, predictions = inputs()
            cohort_path.write_text(json.dumps(cohort), encoding="utf-8")
            prediction_path.write_text(json.dumps(predictions), encoding="utf-8")
            command = [sys.executable, str(SCRIPT), "--cohort", str(cohort_path), "--predictions", str(prediction_path),
                       "--private-output", str(private_path), "--report", str(report_path)]
            success = subprocess.run(command, capture_output=True, text=True, check=False)
            self.assertEqual(success.returncode, 0, success.stderr)
            self.assertNotIn(MARKER, success.stdout + success.stderr + report_path.read_text())
            self.assertEqual(json.loads(private_path.read_text())["cases"][0]["caseId"], MARKER)
            if os.name != "nt":
                self.assertEqual(stat.S_IMODE(private_path.stat().st_mode), 0o600)
                self.assertEqual(stat.S_IMODE(report_path.stat().st_mode), 0o600)
            predictions["rows"].append(dict(predictions["rows"][0]))
            prediction_path.write_text(json.dumps(predictions), encoding="utf-8")
            invalid = subprocess.run(command, capture_output=True, text=True, check=False)
            self.assertEqual(invalid.returncode, 2)
            self.assertNotIn(MARKER, invalid.stdout + invalid.stderr)
            self.assertTrue(all(case["response"] == {} for case in json.loads(private_path.read_text())["cases"]))
            prediction_path.write_text('{"patient":"' + MARKER + '",broken}', encoding="utf-8")
            malformed = subprocess.run(command, capture_output=True, text=True, check=False)
            self.assertEqual(malformed.returncode, 2)
            self.assertEqual(malformed.stderr.strip(), "AIC prediction adaptation failed")
            self.assertNotIn(MARKER, malformed.stdout + malformed.stderr)


if __name__ == "__main__":
    unittest.main()
