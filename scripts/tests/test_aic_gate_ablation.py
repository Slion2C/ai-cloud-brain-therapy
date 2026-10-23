import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import run_gate_ablation as gates


class GateAblationTest(unittest.TestCase):
    def test_four_methods_are_paired_and_clinical_metrics_unscorable(self):
        cases = gates.load_cases(None)
        runs = gates.run_methods(cases)
        self.assertEqual(tuple(runs), gates.METHODS)
        pairs = {(row["subjectId"], row["caseId"]) for row in runs["none"]}
        for method in gates.METHODS:
            self.assertEqual({(row["subjectId"], row["caseId"]) for row in runs[method]}, pairs)
            self.assertTrue(all(row["split"] == "test" and row["technicalOnly"] for row in runs[method]))
        report, payload = gates.build_report(cases, runs, 42)
        self.assertTrue(report["execution"]["paired"])
        self.assertEqual(payload["gateAblations"]["claim_level"][0]["gateStatus"], "READY_FOR_REVIEW")
        self.assertTrue(all(metric["status"] == "UNSCORABLE" for metric in report["clinicalMetrics"].values()))

    def test_forbidden_patient_fields_are_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "input.json"
            path.write_text(json.dumps([{"subjectId": "s", "caseId": "c", "phone": "x",
                                         "sourceValid": True, "sourceVersionValid": True,
                                         "claimSupported": True}]), encoding="utf-8")
            with self.assertRaises(ValueError):
                gates.load_cases(path)

    def test_non_test_split_and_unknown_fields_are_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "input.json"
            row = {"subjectId": "s", "caseId": "c", "split": "train",
                   "sourceValid": True, "sourceVersionValid": True, "claimSupported": True}
            path.write_text(json.dumps({"cases": [row]}), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "split"):
                gates.load_cases(path)
            row["split"] = "test"
            row["sourceText"] = "not permitted"
            path.write_text(json.dumps({"cases": [row]}), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "unsupported"):
                gates.load_cases(path)


if __name__ == "__main__":
    unittest.main()
