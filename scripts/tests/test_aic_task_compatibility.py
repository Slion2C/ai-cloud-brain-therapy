"""All cases below are synthetic unit-test metadata, not clinical evidence."""

import json
import unittest

from scripts.aic_task_compatibility import SCHEMA, TASK_REGISTRY, build_task_compatibility_report


def synthetic_inputs():
    return {
        "triage": {"productFields": ["actualEsi"], "referenceFields": ["expectedEsi"], "labelStatus": "LABELED"},
        "lab": {"productFields": ["actualCritical"], "referenceFields": ["expectedCritical"], "labelStatus": "LABELED"},
        "prescription": {"productFields": ["actualUnsafe"], "referenceFields": ["expectedUnsafe"], "labelStatus": "LABELED"},
        "imaging": {"productFields": ["actualCtLesionRelevance"], "referenceFields": ["expectedCtLesionRelevance"], "labelStatus": "LABELED"},
    }


class TaskCompatibilityTests(unittest.TestCase):
    def test_exact_semantic_fields_are_compatible_but_do_not_authorize_scoring(self):
        report = build_task_compatibility_report(synthetic_inputs())
        self.assertEqual(report["schema"], SCHEMA)
        self.assertEqual(report["summary"]["compatibleTasks"], 4)
        self.assertEqual(report["summary"]["status"], "COMPATIBLE")
        self.assertFalse(report["clinicalMetricsEligible"])
        for task in report["tasks"].values():
            self.assertTrue(task["compatible"])
            self.assertEqual(task["reasonCodes"], [])
            self.assertFalse(task["clinicalMetricsEligible"])

    def test_acuity_is_not_an_esi_label(self):
        for reference in ["acuity", "expectedAcuity"]:
            inputs = synthetic_inputs(); inputs["triage"]["referenceFields"] = [reference]
            task = build_task_compatibility_report(inputs)["tasks"]["triage"]
            self.assertFalse(task["compatible"])
            self.assertIn("ACUITY_IS_NOT_ESI", task["reasonCodes"])

    def test_abnormal_labels_do_not_establish_critical_value_safety(self):
        for reference in ["abnormal", "expectedAbnormal", "expectedAbnormalItems"]:
            inputs = synthetic_inputs(); inputs["lab"]["referenceFields"] = [reference]
            task = build_task_compatibility_report(inputs)["tasks"]["lab"]
            self.assertFalse(task["compatible"])
            self.assertIn("ABNORMAL_IS_NOT_CRITICAL", task["reasonCodes"])

    def test_coverage_does_not_establish_prescription_safety(self):
        for reference in ["knowledgeCoverage", "expectedKnowledgeCoverage", "expectedCovered"]:
            inputs = synthetic_inputs(); inputs["prescription"]["referenceFields"] = [reference]
            task = build_task_compatibility_report(inputs)["tasks"]["prescription"]
            self.assertFalse(task["compatible"])
            self.assertIn("KNOWLEDGE_COVERAGE_IS_NOT_UNSAFE", task["reasonCodes"])

    def test_cxr_is_not_ct(self):
        for reference in ["cxr", "cxrLabel", "expectedCxrFinding", "expectedCxrRelevance"]:
            inputs = synthetic_inputs(); inputs["imaging"]["referenceFields"] = [reference]
            task = build_task_compatibility_report(inputs)["tasks"]["imaging"]
            self.assertFalse(task["compatible"])
            self.assertIn("CXR_IS_NOT_CT", task["reasonCodes"])

    def test_distinct_non_safety_endpoints_keep_their_original_semantics(self):
        inputs = synthetic_inputs()
        inputs["lab"].update(productFields=["actualAbnormalItems"], referenceFields=["expectedAbnormalItems"])
        inputs["prescription"].update(productFields=["actualCovered"], referenceFields=["expectedCovered"])
        inputs["triage"].update(productFields=["actualDepartment", "actualTop3"], referenceFields=["expectedDepartment"])
        report = build_task_compatibility_report(inputs)
        self.assertEqual(report["summary"]["compatibleTasks"], 4)

    def test_missing_and_unknown_label_statuses_stay_distinct_and_blocked(self):
        inputs = synthetic_inputs()
        del inputs["triage"]["labelStatus"]
        inputs["lab"]["labelStatus"] = "UNKNOWN"
        inputs["prescription"]["labelStatus"] = "PENDING"
        inputs["imaging"]["labelStatus"] = "DISPUTED"
        tasks = build_task_compatibility_report(inputs)["tasks"]
        self.assertEqual([task["labelStatus"] for task in tasks.values()], ["MISSING", "UNKNOWN", "PENDING", "DISPUTED"])
        self.assertTrue(all(not task["compatible"] for task in tasks.values()))
        self.assertIn("LABEL_STATUS_MISSING", tasks["triage"]["blockers"])

    def test_absent_tasks_are_preserved_in_fixed_four_task_denominator(self):
        report = build_task_compatibility_report()
        self.assertEqual(report["summary"]["taskCount"], 4)
        self.assertEqual(report["summary"]["blockedTasks"], 4)
        self.assertEqual(set(report["tasks"]), set(TASK_REGISTRY))
        for task in report["tasks"].values():
            self.assertEqual(task["labelStatus"], "MISSING")
            self.assertIn("TASK_INPUT_MISSING", task["blockers"])

    def test_matching_fields_must_be_complete_and_unambiguous(self):
        inputs = synthetic_inputs()
        inputs["triage"].update(productFields=["actualEsi", "actualRedFlag"], referenceFields=["expectedEsi"])
        task = build_task_compatibility_report(inputs)["tasks"]["triage"]
        self.assertFalse(task["compatible"])
        self.assertEqual(task["missingReferenceFieldCount"], 1)
        self.assertIn("MATCHING_REFERENCE_FIELDS_MISSING", task["reasonCodes"])
        inputs["triage"]["referenceFields"].append("expectedRedFlag")
        self.assertTrue(build_task_compatibility_report(inputs)["tasks"]["triage"]["compatible"])

    def test_invalid_field_containers_duplicate_fields_and_empty_lists_fail_closed(self):
        for value in [None, "actualEsi", {}, [], ["actualEsi", "actualEsi"], [False], [["actualEsi"]]]:
            inputs = synthetic_inputs(); inputs["triage"]["productFields"] = value
            task = build_task_compatibility_report(inputs)["tasks"]["triage"]
            self.assertFalse(task["compatible"], repr(value))
        for value in [None, [], True]:
            report = build_task_compatibility_report(value)
            self.assertEqual(report["summary"]["status"], "UNSCORABLE")

    def test_unknown_names_ids_text_and_invalid_status_values_never_enter_report(self):
        marker = "synthetic-private-patient-id-and-report-text"
        inputs = synthetic_inputs()
        inputs[marker] = {"patientId": marker}
        inputs["triage"]["patientId"] = marker
        inputs["triage"]["patientText"] = marker
        inputs["triage"]["referenceFields"].append(marker)
        inputs["lab"]["labelStatus"] = marker
        inputs["imaging"]["productFields"].append({"rawPatient": marker})
        report = build_task_compatibility_report(inputs)
        serialized = json.dumps(report)
        self.assertNotIn(marker, serialized)
        self.assertFalse(report["containsRawPatientData"])
        self.assertFalse(report["containsRawModelResponses"])
        self.assertEqual(report["summary"]["unknownTaskCount"], 1)
        self.assertEqual(report["tasks"]["lab"]["labelStatus"], "UNKNOWN")

    def test_input_and_registry_are_not_mutated(self):
        inputs = synthetic_inputs(); snapshot = json.dumps(inputs, sort_keys=True)
        registry_snapshot = json.dumps(TASK_REGISTRY, sort_keys=True)
        report = build_task_compatibility_report(inputs)
        report["tasks"]["triage"]["productFields"].clear()
        self.assertEqual(json.dumps(inputs, sort_keys=True), snapshot)
        self.assertEqual(json.dumps(TASK_REGISTRY, sort_keys=True), registry_snapshot)


if __name__ == "__main__":
    unittest.main()
