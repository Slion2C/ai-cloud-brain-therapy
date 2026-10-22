import copy
from pathlib import Path
import sys
import tempfile
import unittest
import subprocess
from unittest.mock import patch

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import aic_p1_crossfov as cf
import aic_p1_crossfov_evaluate as ev
import aic_p1_selfsup as ss


class CrossFovEvaluationTests(unittest.TestCase):
    def fixture(self, root):
        samples, rows = [], []
        for i in range(3):
            paths = []
            for j in range(3):
                path = root / f"{i}-{j}.png"
                pixels = np.random.default_rng(42 + i * 3 + j).integers(0, 255, (256, 256, 3), dtype=np.uint8)
                Image.fromarray(pixels).save(path)
                paths.append(str(path))
            image = {"slice": 1, "tightPath": paths[0], "tightSHA256": ss.file_sha(paths[0]),
                     "contextPath": paths[1], "contextSHA256": ss.file_sha(paths[1])}
            neighbor = {**image, "slice": 2, "tightPath": paths[2], "tightSHA256": ss.file_sha(paths[2])}
            row = {"caseId": f"c{i}", "subjectId": f"p{i}", "evidenceId": f"e{i}", "images": [image, neighbor]}
            rows.append(row)
            samples.append({k: row[k] for k in ("caseId", "subjectId", "evidenceId")})
            samples[-1].update(reference=paths[0], referenceSha256=image["tightSHA256"], context=paths[1],
                               neighbor=paths[2] if i else None)
        split = {"holdoutPatients": ["p0", "p1", "p2"], "trainingPatients": ["train"],
                 "queryPatients": ["query"], "quarantinedPatients": ["excluded"]}
        return {"samples": samples, "donors": [1, 2, 0]}, rows, split

    def vectors(self, samples):
        values = {view: np.eye(3, dtype=np.float32) for view in ev.VIEWS}
        values["neighbor"][0] = np.nan
        return values

    def test_identity_donor_and_source_binding(self):
        with tempfile.TemporaryDirectory() as temp:
            data, rows, split = self.fixture(Path(temp))
            self.assertEqual(len(ev.validate_samples(data, rows, split)[0]), 3)
            for change in ("reference", "patient", "duplicate", "donor", "split"):
                d, r, s = copy.deepcopy(data), copy.deepcopy(rows), copy.deepcopy(split)
                if change == "reference":
                    d["samples"][0]["referenceSha256"] = "0" * 64
                elif change == "patient":
                    d["samples"][0]["subjectId"] = "other"
                elif change == "duplicate":
                    d["samples"][1] = d["samples"][0]
                elif change == "donor":
                    d["donors"] = [0, 1, 2]
                else:
                    s["trainingPatients"].append("p0")
                with self.subTest(change=change), self.assertRaises(ValueError):
                    ev.validate_samples(d, r, s)
            Image.new("RGB", (256, 256)).save(data["samples"][0]["context"])
            with self.assertRaisesRegex(ValueError, "SOURCE_CHANGED"):
                ev.validate_samples(data, rows, split)

    def test_views_deterministic_and_self_swaps_pixel_exact(self):
        with tempfile.TemporaryDirectory() as temp:
            data, _, _ = self.fixture(Path(temp))
            for view in ev.VIEWS:
                a = ev.view_image(data["samples"], data["donors"], 1, view)
                b = ev.view_image(data["samples"], data["donors"], 1, view)
                self.assertTrue(np.array_equal(np.asarray(a), np.asarray(b)))
                self.assertEqual(a.size, (224, 224))
                if view.startswith("self_"):
                    reference = ev.view_image(data["samples"], data["donors"], 1, "reference")
                    self.assertTrue(np.array_equal(np.asarray(a), np.asarray(reference)))
            self.assertIsNone(ev.view_image(data["samples"], data["donors"], 0, "neighbor"))
            for region in ("center", "offset"):
                image = ev.view_image(data["samples"], data["donors"], 1, region)
                support = ~np.all(np.asarray(image) == 135, axis=2)
                self.assertEqual(int(support.sum()), 4096)

    def test_missing_neighbors_keep_full_gallery_and_null_metrics(self):
        samples = [{"subjectId": f"p{i}", "neighbor": None if i == 0 else "present"} for i in range(3)]
        result, ranks = ev.summarize(self.vectors(samples), samples, [1, 2, 0])
        missing = result["tasks"]["cross_slice"]
        self.assertEqual((missing["denominator"], missing["galleryCount"], missing["availablePairs"]), (3, 3, 2))
        self.assertIsNone(missing["metrics"])
        self.assertEqual(missing["availablePairMetrics"]["top1"], 1)
        self.assertEqual(result["tasks"]["same_image"]["metrics"]["top1"], 1)
        results, rankings = {k: result for k in ev.MODELS}, {k: ranks for k in ev.MODELS}
        comparisons = ev.compare(results, rankings, samples)
        self.assertIsNone(comparisons["crossfov_candidate_vs_v1"]["cross_slice"]["top1Comparison"])
        self.assertEqual(comparisons["crossfov_candidate_vs_v1"]["same_image"]["top1Comparison"]["status"], "IMPROVEMENT_NOT_PROVEN")

    def test_zero_nonfinite_or_wrong_dimension_fails_without_dropping_rows(self):
        for values in (np.zeros((2, 768)), np.full((2, 768), np.nan), np.ones((2, 767))):
            with self.assertRaisesRegex(ValueError, "FULL_DENOMINATOR_RETAINED"):
                ev.valid_vectors(values, 2)
        samples = [{"subjectId": f"p{i}", "neighbor": None if i == 0 else "present"} for i in range(3)]
        values = self.vectors(samples)
        values["mild"][1] = 0
        with self.assertRaises(ValueError):
            ev.summarize(values, samples, [1, 2, 0])
        values = self.vectors(samples)
        values["neighbor"][0] = 1
        with self.assertRaisesRegex(ValueError, "MUST_REMAIN_MISSING"):
            ev.summarize(values, samples, [1, 2, 0])

    def test_models_and_denominators_must_match(self):
        with self.assertRaisesRegex(ValueError, "THREE_MATCHED_MODELS"):
            ev.compare({}, {}, [])
        samples = [{"subjectId": f"p{i}", "neighbor": None if i == 0 else "present"} for i in range(3)]
        result, ranks = ev.summarize(self.vectors(samples), samples, [1, 2, 0])
        results = {k: copy.deepcopy(result) for k in ev.MODELS}
        results["v1"]["tasks"]["same_image"]["denominator"] = 2
        with self.assertRaisesRegex(ValueError, "DENOMINATOR_MISMATCH"):
            ev.compare(results, {k: ranks for k in ev.MODELS}, samples)

    def test_contraction_screen_does_not_clear_absolute_collapse(self):
        a = {"effectiveRank": 100, "meanNegativeCosine": .1, "collapsed": False}
        b = {"effectiveRank": 30, "meanNegativeCosine": .4, "collapsed": False}
        self.assertTrue(ev.rb.contraction(a, b)["partialContractionWarning"])
        b.update(effectiveRank=.5, collapsed=True)
        self.assertTrue(ev.rb.contraction(a, b)["collapsed"])

    def test_frozen_evaluator_required_and_training_budget_enforced(self):
        with self.assertRaisesRegex(ValueError, "FROZEN_EVALUATOR_PROTOCOL"):
            ev.readiness(Path("unused"), {})
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            run = {"schema": cf.EXECUTION_SCHEMA, "bindingSha256": "a" * 64, "priorGpuSeconds": 14000}
            ready = {"status": "READY_FOR_TRAINING", "bindingSha256": run["bindingSha256"]}
            ss.write(root / "loader-validation.json", ready)
            ss.write(root / "evaluator-validation.json", {"status": "ready"})
            with patch.object(cf, "load", return_value=(root, run, [])), patch.object(ev, "readiness", return_value={"status": "ready"}):
                with self.assertRaisesRegex(ValueError, "BUDGET_INSUFFICIENT"):
                    cf.train(root)
            self.assertFalse((root / "dispatch.json").exists())

    def test_public_privacy_and_checksum(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            samples = [{"subjectId": f"p{i}", "neighbor": None if i == 0 else "present"} for i in range(3)]
            model_result, model_ranks = ev.summarize(self.vectors(samples), samples, [1, 2, 0])
            compare_result = ev.compare({name: model_result for name in ev.MODELS},
                                        {name: model_ranks for name in ev.MODELS}, samples)
            aggregate = {"bindingSha256": "a" * 64,
                         "results": {name: model_result for name in ev.MODELS},
                         "comparisons": compare_result, "weightsSha256": {name: "b" * 64 for name in ev.MODELS},
                         "sourceUnchanged": True, "candidateStatus": "TECHNICAL_ONLY", "gpuWallSeconds": 10,
                         "newModelImages": 100, "device": "cuda", "executionMode": "REAL_GPU_INFERENCE",
                         "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None}
            report = {"schema": "aic-p1-crossfov-execution-public-v1", "runId": "aic-p1-selfsup-test-execution",
                      "bindingSha256": "a" * 64, "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
                      "independentValidation": False, "modelSelectionAllowed": False, "protocol": cf.PROTOCOL,
                      "evaluationProtocol": ev.PROTOCOL, "evaluation": None}
            ev.validate_public(aggregate)
            def save(value):
                ss.write(root / "report.json", value)
                ss.write(root / "checksums.json", {"files": {"report.json": ss.file_sha(root / "report.json")}})
            save(report)
            self.assertEqual(ev.verify_public(root)["status"], "VALID")
            resume = {"sourceRunId": "aic-p1-selfsup-parent-execution", "sourceBindingSha256": "b" * 64,
                      "sourceExecutionSha256": "c" * 64, "sourceTrainingReportSha256": "d" * 64,
                      "sourceCheckpointSha256": "e" * 64, "sourceStep": 3572, "targetStep": 5061,
                      "addedSteps": 1489, "cumulativeGpuSecondsBeforeResume": 2931.37,
                      "remainingGpuSecondsBeforeResume": 11468.63, "maxTrainingSeconds": 1740,
                      "evaluationReserveSeconds": 900,
                      "trainingStateContinuity": "MODEL_EMA_OPTIMIZER_CENTER_GLOBAL_RNG_RESTORED",
                      "dataOrderContinuity": "NOT_BITWISE_IDENTICAL_DATALOADER_GENERATOR_NOT_SAVED",
                      "budgetPolicy": "CUMULATIVE_ORIGINAL_FOUR_HOURS_NO_RESET"}
            resumed_report = {**report, "resumption": resume,
                              "training": {"resumedFromRunId": resume["sourceRunId"], "resumeStepStart": 3572}}
            save(resumed_report)
            self.assertEqual(ev.verify_public(root)["status"], "VALID")
            save({**resumed_report, "resumption": {**resume, "addedSteps": 1488}})
            with self.assertRaisesRegex(ValueError, "RESUMPTION_BINDING"):
                ev.verify_public(root)
            for key, value in (("caseId", "private"), ("ranks", [1, 2]), ("rawLog", "private"), ("path", "/private"), ("modelSelectionAllowed", True)):
                save({**report, key: value})
                with self.subTest(key=key), self.assertRaises(ValueError):
                    ev.verify_public(root)
            save(report)
            ss.write(root / "checksums.json", {"files": {"report.json": "0" * 64}})
            with self.assertRaisesRegex(ValueError, "CHECKSUM"):
                ev.verify_public(root)

    def test_training_timeout_preserves_unknown_calls_and_prevents_retry(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            run = {"schema": cf.EXECUTION_SCHEMA, "bindingSha256": "a" * 64, "priorGpuSeconds": 0}
            ss.write(root / "loader-validation.json", {"status": "READY_FOR_TRAINING", "bindingSha256": run["bindingSha256"]})
            ss.write(root / "evaluator-validation.json", {"status": "ready"})
            with patch.object(cf, "load", return_value=(root, run, [])), patch.object(ev, "readiness", return_value={"status": "ready"}), \
                    patch.object(ss, "_check_gpu", return_value="test"), \
                    patch.object(cf.subprocess, "run", side_effect=subprocess.TimeoutExpired("trainer", 1800)):
                with self.assertRaises(subprocess.TimeoutExpired):
                    cf.train(root)
                failure = ss.read(root / "dispatch-failure.json")
                self.assertIsNone(failure["actualModelCalls"])
                self.assertEqual(failure["reservedGpuSeconds"], 1800)
                with self.assertRaisesRegex(ValueError, "DISPATCH_ALREADY_RECORDED"):
                    cf.train(root)

    def test_evaluation_dispatch_requires_separate_recovery(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            ss.write(root / "evaluation-dispatch.json", {"status": "DISPATCHED"})
            with patch.object(cf, "load", return_value=(root, {}, [])):
                with self.assertRaisesRegex(ValueError, "NO_SILENT_RETRY"):
                    ev.evaluate(root)

    def test_changed_preparation_seal_is_rejected_before_execution_directory(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            prep, execution = root / "prep", root / "execution"
            ss.write(prep / "run.json", {"bindingSha256": "a" * 64})
            ss.write(prep / "PRIVATE-SHA256.json", {"files": {"run.json": ss.file_sha(prep / "run.json")}})
            ss.write(prep / "run.json", {"bindingSha256": "b" * 64})
            with self.assertRaisesRegex(ValueError, "SOURCE_SEAL_CHANGED"):
                cf.freeze_execution(prep, execution, "aic-p1-selfsup-test-execution")
            self.assertFalse(execution.exists())


if __name__ == "__main__":
    unittest.main()
