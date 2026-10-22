import copy
import datetime as dt
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from aic_p0 import workflow, review, imaging
from aic_p0 import compatibility
from aic_p0 import replay
import aic_p0_imaging_prepare
from verify_aic_p0_public import private_fields
from aic_p0.core import digest, file_sha, read, write, load_run, now


class P0Test(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name)
        self.root = self.base / "run"
        write(self.base / "authorization.json", {"status": "VERIFIED", "scope": "offline evaluation"})
        write(self.base / "isolation.json", {k: True for k in ("cloneDatabase", "migrationsDisabled", "schedulingDisabled", "noHttpListener", "accessRestricted", "backupVerified")})
        domains = {}
        for d in workflow.DOMAINS:
            items = [{"caseId": f"{d}-{i}", "subjectId": f"subject-{i}", "sourceFileSha256": "a" * 64,
                      "locator": f"row:{i}", "context": {"chiefComplaint": "symptom", "itemName": "test", "value": "4", "medications": [],
                      "teacherAnswer": "DO_NOT_SEND", "dischargeOutcome": "DO_NOT_SEND"}} for i in range(3)]
            write(self.base / f"{d}.json", {"split": "test", "items": items})
            domains[d] = {"path": f"{d}.json", "sha256": file_sha(self.base / f"{d}.json"), "authorizationStatus": "VERIFIED",
                          "authorizationEvidence": "authorization.json", "authorizationEvidenceSha256": file_sha(self.base / "authorization.json")}
        self.config = {"seed": 42, "versions": {k: "v1" for k in ("code", "model", "rules", "knowledge", "tool")},
                       "isolationReceipt": "isolation.json", "isolationReceiptSha256": file_sha(self.base / "isolation.json"), "domains": domains}
        write(self.base / "input.json", self.config)
        workflow.freeze(self.base / "input.json", self.root, "test-run")

    def export(self):
        review.export(self.root)
        return next(p for p in (self.root / "reviews" / "packs").glob("*.json") if read(p)["domain"] == "lab" and read(p)["role"] == "A")

    def submission(self):
        path = self.export()
        data = read(path)
        data["reviewerId"] = "rater-1"
        for t in data["tasks"]:
            t.update(answer={"interpretation": "reference", "abnormalItems": [], "criticalValue": None, "requiresReview": True},
                     reason="reviewed observed evidence", annotatedAt=now(), confirmed=True)
        write(self.base / "credential.json", {"verified": True})
        write(self.base / "registry.json", {"reviewers": [{"id": "rater-1", "status": "VERIFIED", "human": True,
              "role": "laboratory_physician", "domains": ["lab"], "verifiedAt": "2020-01-01T00:00:00+00:00",
              "credentialEvidence": "credential.json", "credentialEvidenceSha256": file_sha(self.base / "credential.json")} ]})
        write(self.base / "return.json", data)
        return data

    def test_freeze_is_idempotent_and_strips_references(self):
        before = read(self.root / "run.json")
        workflow.freeze(self.base / "input.json", self.root, "test-run")
        self.assertEqual(before, read(self.root / "run.json"))
        _, cohort = load_run(self.root)
        self.assertNotIn("DO_NOT_SEND", json.dumps(cohort))
        self.assertEqual(before["counts"]["triage"]["shortfall"], 17)

    def test_source_tamper_rejected(self):
        write(self.base / "lab.json", {"split": "test", "items": []})
        with self.assertRaisesRegex(ValueError, "HASH_MISMATCH"):
            workflow.freeze(self.base / "input.json", self.base / "other", "other")

    def test_public_privacy_scan_rejects_nested_rows_credentials_and_private_paths(self):
        for value in ({"nested": [{"patientRef": "p"}]}, {"prompt": "private"},
                      {"notes": "sk-" + "a" * 30}, {"file": "/data/aic-p0/private.json"}):
            self.assertTrue(private_fields(value))
        self.assertFalse(private_fields({"candidateSetSha256": "a" * 64, "containsModelResponses": False}))

    def test_no_human_review_keeps_all_denominators(self):
        report = workflow.evaluate(self.root, self.base / "report.json")
        self.assertEqual(report["frozenCases"], 9)
        self.assertEqual(sum(report["missing"].values()), 9)
        self.assertIsNone(report["clinicalMetrics"])
        self.assertFalse(report["clinicalMetricsEligible"])

    def test_review_export_is_blind_and_idempotent(self):
        self.export()
        receipt = review.export(self.root)
        self.assertEqual(len(receipt["packs"]), 6)
        text = json.dumps([read(p) for p in (self.root / "reviews" / "packs").glob("*.json")])
        for forbidden in ("teacherAnswer", "modelUsed", "riskLevelPrediction", "claim_level"):
            self.assertNotIn(forbidden, text)

    def test_import_is_idempotent_and_conflicts_are_versions(self):
        data = self.submission()
        review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")
        receipt = review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")
        self.assertEqual(receipt["status"], "ALREADY_IMPORTED")
        data["tasks"][0]["reason"] = "changed rationale"
        write(self.base / "return.json", data)
        review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")
        self.assertEqual(len(list((self.root / "reviews" / "imports").glob("*.json"))), 2)
        self.assertEqual(review.status(self.root)["status"], "PENDING")

    def test_tampered_context_cross_package_and_future_time_rejected(self):
        original = self.submission()
        for change in (lambda d: d["tasks"][0]["context"].update(value="forged"),
                       lambda d: d["tasks"][0].update(taskId="other-package"),
                       lambda d: d["tasks"][0].update(annotatedAt="2099-01-01T00:00:00Z")):
            data = copy.deepcopy(original)
            change(data)
            write(self.base / "return.json", data)
            with self.assertRaises(ValueError):
                review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")

    def test_invalid_reviewer_rejected(self):
        self.submission()
        registry = read(self.base / "registry.json")
        registry["reviewers"][0]["human"] = False
        write(self.base / "registry.json", registry)
        with self.assertRaisesRegex(ValueError, "INVALID_REVIEWER"):
            review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")

    def test_repeat_waits_seven_days(self):
        self.submission()
        review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")
        self.assertEqual(review.export_repeats(self.root, "A")["status"], "WAIT_FOR_SEVEN_DAY_INTERVAL")

    def test_cache_tamper_and_rule_change_rejected(self):
        run, cohort = load_run(self.root)
        case = cohort["cases"][0]
        write(self.root / "candidates" / f'{case["caseId"]}.json', {"cacheKey": "old", "binding": {}})
        with self.assertRaisesRegex(ValueError, "CACHE_BINDING_MISMATCH"):
            workflow.evaluate(self.root, self.base / "report.json")

    def test_budget_timeout_resume_retains_failure_cases(self):
        runner = self.base / "runner.json"
        write(runner, ["runner", "{input}", "{output}", "{telemetry}"])
        with patch("aic_p0.workflow._invoke", side_effect=__import__("subprocess").TimeoutExpired("runner", 1)):
            first = workflow.generate(self.root, runner, max_calls=2, timeout=1, execute=True)
            second = workflow.generate(self.root, runner, max_calls=2, timeout=1, execute=True)
        self.assertEqual(first["reservedCalls"], 2)
        self.assertEqual(second["reservedCalls"], 2)
        report = workflow.evaluate(self.root, self.base / "report.json")
        self.assertEqual(report["unknownTransportAttempts"], 2)
        self.assertEqual(report["frozenCases"], 9)

    def test_imaging_unknown_overlap_history_and_duplicates_block(self):
        patients = [{"patientId": "p", "seriesId": "s", "roiId": "r", "fileSha256": "a", "authorization": "VERIFIED",
                     "identityComplete": True, "annotationStatus": "HUMAN_VERIFIED", "modelHistory": {"detector": {
                         "trainingMembership": "UNKNOWN", "historicalTestUse": True}}}] * 2
        write(self.base / "imaging.json", {"schema": "aic-p0-imaging-inventory-v1", "patients": patients,
              "models": [{"id": "detector", "stage": "detector"}]})
        result = imaging.inventory(self.base / "imaging.json", self.base / "audit.json")
        model = result["models"][0]
        self.assertEqual(model["eligible"], 0)
        for reason in ("TRAINING_MEMBERSHIP_UNKNOWN", "HISTORICAL_TEST_USE_OR_UNKNOWN", "DUPLICATE_IDENTITY_OR_FILE"):
            self.assertIn(reason, model["blockingCounts"])

    def test_real_runner_contract_pairing_and_cache_do_not_recount_calls(self):
        runner = self.base / "runner.json"
        write(runner, ["runner", "{input}", "{output}", "{telemetry}"])

        def invoke(command, timeout):
            request = read(command[1])
            gates = {m: {"gate": "READY_FOR_REVIEW", "reasonCodes": [], "durationMillis": .1} for m in workflow.METHODS}
            write(command[2], {"binding": request["binding"], "cacheKey": request["cacheKey"], "modelUsed": True,
                  "actualModelCalls": 1, "generationMillis": 10, "gates": gates,
                  "candidate": {"privateText": "MODEL_RESPONSE_SENTINEL"},
                  "productionEvidenceSummary": {"gate": "READY_FOR_REVIEW", "reasonCodes": []}})
            write(command[3], {"modelCallCount": 1})
            return 0

        with patch("aic_p0.workflow._invoke", side_effect=invoke) as mock:
            workflow.generate(self.root, runner, max_calls=9, execute=True)
            workflow.generate(self.root, runner, max_calls=9, execute=True)
            self.assertEqual(mock.call_count, 9)
        result = workflow.evaluate(self.root, self.base / "report.json")
        self.assertEqual(result["actualModelCalls"], 9)
        self.assertEqual(result["missing"], {})
        self.assertEqual(len({digest(v) for v in result["pairedInputs"].values()}), 1)
        self.assertEqual(result["candidateGenerationMillis"]["count"], 9)
        self.assertNotIn("MODEL_RESPONSE_SENTINEL", json.dumps(result))
        self.assertNotIn("subject-", json.dumps(result))

    def test_partial_import_does_not_promote_unknown_labels(self):
        data = self.submission()
        data["tasks"][0]["confirmed"] = False
        write(self.base / "return.json", data)
        review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")
        receipt = next((self.root / "reviews" / "imports").glob("*.json"))
        self.assertEqual(len(read(receipt)["caseAnswers"]), 2)
        self.assertEqual(review.status(self.root)["status"], "PENDING")

    def test_repeat_import_enforces_interval_even_for_valid_pack(self):
        data = self.submission()
        review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")
        run, cohort = load_run(self.root)
        cases = [c for c in cohort["cases"] if c["domain"] == "lab"]
        parent = {c["caseId"]: {"reviewerId": "rater-1", "annotatedAt": now()} for c in cases}
        receipt = review._create(self.root, run, "lab", "A", cases, repeat_of=parent)
        repeat = read(self.root / "reviews" / "packs" / f'{receipt["packId"]}.json')
        repeat["reviewerId"] = "rater-1"
        for task in repeat["tasks"]:
            task.update(answer=data["tasks"][0]["answer"], reason="repeat", annotatedAt=now(), confirmed=True)
        write(self.base / "repeat.json", repeat)
        with self.assertRaisesRegex(ValueError, "REPEAT_INTERVAL_UNDER_SEVEN_DAYS"):
            review.import_submission(self.root, self.base / "repeat.json", self.base / "registry.json")

    def test_disagreement_needs_third_person_and_conversion_needs_independence(self):
        data = self.submission()
        for task in data["tasks"]:
            task["answer"]["criticalValue"] = False
        write(self.base / "return.json", data)
        review.import_submission(self.root, self.base / "return.json", self.base / "registry.json")
        registry = read(self.base / "registry.json")
        registry["reviewers"].append({**registry["reviewers"][0], "id": "rater-2"})
        write(self.base / "registry.json", registry)
        b_path = next(p for p in (self.root / "reviews" / "packs").glob("*.json") if read(p)["domain"] == "lab" and read(p)["role"] == "B")
        b = read(b_path)
        b["reviewerId"] = "rater-2"
        for task in b["tasks"]:
            task.update(answer={"interpretation": "reference", "abnormalItems": [], "criticalValue": True, "requiresReview": True},
                        reason="different reference", annotatedAt=now(), confirmed=True)
        write(self.base / "b.json", b)
        review.import_submission(self.root, self.base / "b.json", self.base / "registry.json")
        self.assertEqual(review.status(self.root)["disputed"], 3)
        self.assertEqual(len(list((self.root / "reviews" / "adjudications").glob("*.json"))), 1)
        write(self.base / "audit.json", {"binding": workflow.binding(load_run(self.root)[0]), "trainingOverlap": {"status": "UNKNOWN"}})
        with self.assertRaisesRegex(ValueError, "INDEPENDENCE_AUDIT_INCOMPLETE"):
            review.convert(self.root, "lab", self.base / "audit.json", self.base / "labels.json")

    def test_existing_adapter_keeps_pending_denominators_and_missing_fields(self):
        result = compatibility.export(self.root)
        self.assertEqual(result["adapterStatus"], "UNSCORABLE")
        self.assertEqual(result["sourcePredictionRows"], 9)
        statistical = read(self.root / "compatibility" / "statistics-input.json")
        self.assertEqual(sum(len(statistical[d]) for d in workflow.DOMAINS), 9)
        self.assertNotIn("actualCritical", json.dumps(statistical))
        self.assertNotIn("actualUnsafe", json.dumps(statistical))
        self.assertEqual(result["adapterCounts"]["cohortCases"], 9)

    def test_imaging_review_uses_historical_partition_not_pending_review_status(self):
        manifest = []
        for i in range(25):
            preview = self.base / f"preview-{i}.png"
            preview.write_bytes(b"test preview " + str(i).encode())
            geometry = self.base / f"geometry-{i}.json"
            write(geometry, {"patientId": f"p-{i}", "seriesInstanceUID": f"series-{i}"})
            manifest.append({"caseId": f"roi-{i}", "subjectId": f"p-{i}", "evidenceId": f"evidence-{i}",
                "split": "pending_review", "partition": "test", "sourceDOI": "10.7937/test-fixture", "license": "CC BY 3.0",
                "geometryPath": str(geometry), "previewPath": str(preview), "association": "source-linked", "spacing": [1, 1, 1], "box": [1, 1, 1, 2, 2, 2]})
        write(self.base / "manifest.json", manifest)
        write(self.base / "history.json", {"models": [], "cohorts": [], "reports": []})
        with patch("aic_p0_imaging_prepare.subprocess.check_output", return_value=json.dumps([{"State": {"Status": "restarting"}, "RestartCount": 2}]).encode()):
            result = aic_p0_imaging_prepare.prepare(self.base / "manifest.json", self.base / "history.json", self.root, self.base / "imaging")
        self.assertEqual(result["reviewPairs"], 300)
        self.assertEqual(result["repeatPairsPlanned"], 30)
        self.assertFalse(result["independentTest"])
        pairs = read(self.base / "imaging" / "review-tasks.json")
        self.assertEqual(len({t["caseId"] for t in pairs["tasks"]}), 300)

    def test_replay_reuses_candidates_without_calls_and_rejects_changed_timing_binding(self):
        runner = self.base / "runner.json"
        write(runner, ["runner", "{input}", "{output}", "{telemetry}"])

        def generate(command, timeout):
            request = read(command[1])
            gates = {m: {"gate": "READY_FOR_REVIEW", "reasonCodes": [], "durationMillis": .1} for m in workflow.METHODS}
            write(command[2], {"binding": request["binding"], "cacheKey": request["cacheKey"], "modelUsed": True,
                  "actualModelCalls": 1, "generationMillis": 10, "gates": gates, "candidate": {},
                  "productionEvidenceSummary": {"gate": "READY_FOR_REVIEW", "reasonCodes": []}})
            write(command[3], {"modelCallCount": 1})
            return 0

        with patch("aic_p0.workflow._invoke", side_effect=generate):
            workflow.generate(self.root, runner, max_calls=9, execute=True)
        jar = self.base / "replay.jar"
        jar.write_bytes(b"fixture")
        write(self.base / "runtime.json", {"image": "sha256:test"})

        def replay_process(command, **kwargs):
            self.assertIn("--network=none", command)
            self.assertNotIn("AIC_RUNNER_CONFIG", str(command))
            request = read(command[-2])
            write(command[-1], {"binding": request["binding"], "actualModelCalls": 0,
                  "rows": [{"caseId": r["caseId"], "candidateSha256": r["candidateSha256"],
                            "gates": {m: {**g, "durationMillis": .2} for m, g in r["expected"].items()}}
                           for r in request["rows"]]})

        with patch("aic_p0.replay.subprocess.run", side_effect=replay_process) as process, \
                patch("aic_p0.replay.os.getuid", return_value=1000, create=True), \
                patch("aic_p0.replay.os.getgid", return_value=1000, create=True):
            receipt = replay.replay(self.root, jar, self.base / "runtime.json")
            self.assertEqual(replay.replay(self.root, jar, self.base / "runtime.json"), receipt)
            self.assertEqual(process.call_count, 1)
        report = workflow.evaluate(self.root, self.base / "report.json")
        self.assertEqual(report["actualModelCalls"], 9)
        self.assertEqual(report["gateMillis"]["claim_level"]["p50"], .2)
        self.assertEqual(receipt["actualModelCalls"], 0)
        receipt["candidateSetSha256"] = "tampered"
        write(self.root / "gate-replay" / "aggregate.json", receipt)
        with self.assertRaisesRegex(ValueError, "REPLAY_AGGREGATE_BINDING_MISMATCH"):
            workflow.evaluate(self.root, self.base / "report.json")


if __name__ == "__main__":
    unittest.main()
