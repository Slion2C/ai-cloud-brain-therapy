import copy
from pathlib import Path
import sys
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import aic_p1_crossfov as cf
import aic_p1_selfsup as ss
import train_ct_crossfov as trainer


class CrossFovTests(unittest.TestCase):
    def frozen_row(self, case, subject, tight="a", context="b"):
        return {"caseId": case, "subjectId": subject, "evidenceId": "ev-" + case, "partition": "gallery",
                "images": [{"slice": 1, "tightPath": tight, "tightSHA256": "a" * 64,
                            "contextPath": context, "contextSHA256": "b" * 64}]}

    def fixture(self, root):
        tight, context = root / "tight.png", root / "context.png"
        pixels = np.zeros((512, 512, 3), dtype=np.uint8)
        pixels[:256, :256] = (40, 80, 120)
        pixels[256:, 256:] = (200, 180, 140)
        Image.fromarray(pixels).save(tight)
        Image.fromarray(np.roll(pixels, 64, axis=0)).save(context)
        row = self.frozen_row("case", "subject", str(tight), str(context))
        row["images"][0].update(tightSHA256=ss.file_sha(tight), contextSHA256=ss.file_sha(context))
        gp = root / "geometry.json"
        ss.write(gp, {"patientId": "source-subject", "studyInstanceUID": "study", "seriesInstanceUID": "series",
                      "sourceInstances": ["slice0", "slice1", "slice2"], "shape": [100, 100, 3], "spacing": [1, 1, 1]})
        raw = {**copy.deepcopy(row), "geometryPath": str(gp), "box": [20, 20, 0, 40, 40, 3], "spacing": [1, 1, 1],
               "pipeline": "ct-nodule-roi-v2-axial3-lung1500-600-margin10mm-w06-fit512"}
        raw["images"][0]["sourceSOPInstanceUID"] = "slice1"
        return row, raw

    def resume_fixture(self, base):
        source = base / "aic-p1-selfsup-20261018-crossfov-execution-v1"
        data = base / "data"
        data.mkdir(parents=True)
        source.mkdir()
        row, raw = self.fixture(data)
        pairs, dependencies = cf.make_pairs([row], {"case": raw}, data)
        ss.write(source / "pairs-private.json", pairs, immutable=True)
        ss.write(source / "dependencies-private.json", dependencies, immutable=True)
        ss.write(source / "split-private.json", {"trainingPatients": ["subject"], "holdoutPatients": ["hold"],
                                                   "queryPatients": ["query"], "quarantinedPatients": []}, immutable=True)
        ss.write(source / "holdout-samples-private.json", {"samples": []}, immutable=True)
        (source / "holdout-manifest.json").write_text("[]\n", encoding="utf-8")
        (source / "holdout-manifest.json").chmod(0o600)
        frozen_names = ("pairs-private.json", "dependencies-private.json", "split-private.json",
                        "holdout-samples-private.json", "holdout-manifest.json")
        frozen_files = {name: ss.file_sha(source / name) for name in frozen_names}
        for tool in cf.tool_files().values():
            archived = source / "tools" / tool.relative_to(cf.ENTRY.parents[1])
            archived.parent.mkdir(parents=True, exist_ok=True)
            archived.write_bytes(tool.read_bytes())
        model = base / "init-model"
        model.mkdir()
        (model / "model.safetensors").write_bytes(b"init")
        candidate = source / "candidate"
        (candidate / "backbone").mkdir(parents=True)
        (candidate / "teacher-backbone").mkdir()
        (candidate / "backbone" / "model.safetensors").write_bytes(b"student")
        (candidate / "teacher-backbone" / "model.safetensors").write_bytes(b"teacher")
        (candidate / "training-state.pt").write_bytes(b"checkpoint-state")
        report = {"schema": "aic-p1-crossfov-training-v1", "bindingSha256": "pending",
                  "pairsSha256": frozen_files["pairs-private.json"], "steps": 3572,
                  "plannedSteps": cf.PROTOCOL["optimizerSteps"], "trainingComplete": False,
                  "trainingStatus": "BUDGET_EXHAUSTED", "initializationSha256": "e" * 64,
                  "studentBackboneSHA256": ss.file_sha(candidate / "backbone" / "model.safetensors"),
                  "trainingElapsedSeconds": 1743.34, "lossFirst": 2.1, "lossLast": 1.4}
        run = {"schema": cf.EXECUTION_SCHEMA, "runId": source.name, "protocol": cf.PROTOCOL,
               "sourceRoot": str(data), "initModelDirectory": str(model), "initWeightSha256": "e" * 64,
               "sourceSnapshots": {}, "frozenFiles": frozen_files,
               "tools": {key: ss.file_sha(path) for key, path in cf.tool_files().items()},
               "priorGpuSeconds": 1188.03, "counts": {"trainingPairs": len(pairs)}}
        run["bindingSha256"] = ss.digest(run)
        report["bindingSha256"] = run["bindingSha256"]
        ss.write(source / "run.json", run, immutable=True)
        ss.write(candidate / "training-report.json", report, immutable=True)
        checkpoint_sha = ss.file_sha(candidate / "training-state.pt")
        ss.write(source / "dispatch.json", {"bindingSha256": run["bindingSha256"], "status": "DISPATCHED",
                                                "trainingWallLimitSeconds": 1800}, immutable=True)
        ss.write(source / "execution.json", {"bindingSha256": run["bindingSha256"], "status": "INCOMPLETE",
                      "trainingStatus": "BUDGET_EXHAUSTED", "steps": 3572, "gpuWallSeconds": 100,
                      "cumulativeGpuSeconds": 1288.03, "checkpointSha256": checkpoint_sha,
                      "trainingReportSha256": ss.file_sha(candidate / "training-report.json"),
                      "clinicalStatus": "UNSCORABLE"}, immutable=True)
        return source, checkpoint_sha

    def test_quarantine_excludes_entire_patient_and_does_not_change_holdout(self):
        train = [self.frozen_row("a", "flagged"), self.frozen_row("b", "flagged"), self.frozen_row("c", "safe")]
        hold = [self.frozen_row("h", "holdout")]
        before = copy.deepcopy(hold)
        near = [{"train": {"caseId": "a", "subjectId": "flagged", "scale": "tight", "sha256": "a" * 64, "path": "a"},
                 "holdout": {"caseId": "h", "subjectId": "holdout", "scale": "tight", "sha256": "a" * 64, "path": "a"}}]
        safe, excluded, patients = cf.quarantine_rows(train, hold, near)
        self.assertEqual([x["caseId"] for x in safe], ["c"])
        self.assertEqual([x["caseId"] for x in excluded], ["a", "b"])
        self.assertEqual(patients, {"flagged"})
        self.assertEqual(hold, before)
        near[0]["train"]["path"] = "other"
        with self.assertRaisesRegex(ValueError, "NEAR_FLAG_NOT_BOUND"):
            cf.quarantine_rows(train, hold, near)

    def test_quarantine_rejects_patient_overlap_and_unbound_flag(self):
        with self.assertRaisesRegex(ValueError, "FROZEN_SPLIT_OVERLAP"):
            cf.quarantine_rows([self.frozen_row("t", "same")], [self.frozen_row("h", "same")], [])
        with self.assertRaisesRegex(ValueError, "QUARANTINE_EVIDENCE"):
            cf.quarantine_rows([self.frozen_row("t", "train")], [self.frozen_row("h", "hold")], [])

    def test_pairing_binds_source_slice_and_files_and_preserves_footprint(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, raw = self.fixture(root)
            pairs, deps = cf.make_pairs([row], {"case": raw}, root)
            self.assertEqual(len(pairs), 1)
            self.assertEqual(len(deps), 3)
            self.assertEqual(pairs[0]["sourceSliceSha256"], ss.digest("slice1"))
            self.assertEqual(pairs[0]["tightFootprintInContext"], [.25, .25, .75, .75])
            self.assertEqual(cf.validate_pairs(pairs, root), pairs)
            raw["images"][0]["sourceSOPInstanceUID"] = "wrong-slice"
            with self.assertRaisesRegex(ValueError, "SOURCE_SLICE_IDENTITY"):
                cf.make_pairs([row], {"case": raw}, root)

    def test_pairing_rejects_cross_patient_changed_hash_and_slice_set(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, raw = self.fixture(root)
            with self.assertRaisesRegex(ValueError, "PAIR_IDENTITY"):
                cf.make_pairs([row], {"case": {**raw, "subjectId": "other"}}, root)
            changed = copy.deepcopy(row)
            changed["images"][0]["slice"] = 0
            with self.assertRaisesRegex(ValueError, "PAIR_SLICE_SET"):
                cf.make_pairs([changed], {"case": raw}, root)
            changed = copy.deepcopy(row)
            changed["images"][0]["tightSHA256"] = "0" * 64
            with self.assertRaisesRegex(ValueError, "PAIR_SOURCE_HASH"):
                cf.make_pairs([changed], {"case": raw}, root)

    def test_pair_contract_rejects_labels_duplicate_and_source_changes(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, raw = self.fixture(root)
            pairs, _ = cf.make_pairs([row], {"case": raw}, root)
            for value in ({**pairs[0], "diagnosis": "forbidden"}, {**pairs[0], "caseId": "other"}):
                with self.assertRaisesRegex(ValueError, "PAIR_CONTRACT"):
                    cf.validate_pairs([value], root)
            with self.assertRaisesRegex(ValueError, "DUPLICATE_PAIR"):
                cf.validate_pairs(pairs + pairs, root)
            Image.new("RGB", (512, 512)).save(root / "tight.png")
            with self.assertRaisesRegex(ValueError, "PAIR_ASSET_CHANGED"):
                cf.validate_pairs(pairs, root)

    def test_transforms_are_reproducible_full_frame_and_shared_flip(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, raw = self.fixture(root)
            pairs, _ = cf.make_pairs([row], {"case": raw}, root)
            for index in range(6):
                views, meta = cf.transformed_pair(pairs[0], 42, 0, index)
                second, other = cf.transformed_pair(pairs[0], 42, 0, index)
                self.assertEqual(meta, other)
                self.assertFalse(meta["spatialCropApplied"])
                self.assertEqual([v.shape for v in views], [(3, 224, 224)] * 2 + [(3, 98, 98)] * 2)
                self.assertTrue(all(np.isfinite(v).all() for v in views))
                self.assertTrue(all(np.array_equal(a, b) for a, b in zip(views, second)))
            pairs[0]["tightFootprintInContext"] = [.1, .2, .4, .8]
            _, meta = cf.transformed_pair(pairs[0], 42, 1, 0)
            self.assertEqual(meta["contextCommonContentBox"], [.6, .2, .9, .8] if meta["sharedFlip"] else [.1, .2, .4, .8])

    def test_common_content_invalid_values_are_blocked(self):
        for box in ([-.1, 0, 1, 1], [0, 0, float("nan"), 1], [0, 0, 0, 1], [0, 0, 1.1, 1]):
            with self.assertRaisesRegex(ValueError, "FOOTPRINT_INVALID"):
                cf.validate_footprint(box)

    def test_region_controls_match_area_and_self_splice_is_exact(self):
        image = Image.new("RGB", (224, 224), (20, 40, 60))
        masks = []
        for region in ("center", "offset"):
            a = np.asarray(cf.matched_region(image, region))
            masks.append(np.all(a == (20, 40, 60), axis=2))
            self.assertEqual(int(masks[-1].sum()), 64 * 64)
            for feather in (False, True):
                self.assertTrue(np.array_equal(np.asarray(cf.matched_region(image, region, image, feather)), np.asarray(image)))
        self.assertEqual(int((masks[0] & masks[1]).sum()), 0)
        with self.assertRaisesRegex(ValueError, "DONOR_SIZE"):
            cf.matched_region(image, "center", Image.new("RGB", (12, 12)))

    def test_frozen_configuration_has_no_holdout_selection_or_budget_reset(self):
        self.assertEqual(cf.PROTOCOL["selection"], "FIXED_FINAL_STEP_NO_HOLDOUT_SELECTION")
        self.assertEqual(cf.PROTOCOL["optimizerSteps"], 5061)
        self.assertLess(cf.PROTOCOL["trainingLoopLimitSeconds"], cf.PROTOCOL["dispatchHardLimitSeconds"])
        self.assertEqual(cf.PROTOCOL["priorBudgetPolicy"], "CUMULATIVE_ORIGINAL_FOUR_HOURS_NO_RESET")
        self.assertEqual(cf.PROTOCOL["evaluation"]["holdoutCases"], 332)

    def test_loader_refuses_changed_tools_or_frozen_files(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            row, raw = self.fixture(root)
            pairs, deps = cf.make_pairs([row], {"case": raw}, root)
            ss.write(root / "pairs-private.json", pairs)
            ss.write(root / "dependencies-private.json", deps)
            ss.write(root / "split-private.json", {"trainingPatients": ["subject"], "holdoutPatients": ["held"],
                                                   "queryPatients": ["query"], "quarantinedPatients": ["excluded"]})
            run = {"schema": cf.SCHEMA, "protocol": cf.PROTOCOL, "tools": {k: ss.file_sha(v) for k, v in cf.tool_files().items()},
                   "sourceSnapshots": {}, "sourceRoot": str(root), "initModelDirectory": "unused",
                   "frozenFiles": {name: ss.file_sha(root / name) for name in ("pairs-private.json", "dependencies-private.json", "split-private.json")}}
            run["bindingSha256"] = ss.digest(run)
            ss.write(root / "run.json", run)
            with patch.object(ss, "_model_check"):
                self.assertEqual(len(cf.load(root)[2]), 1)
                split = ss.read(root / "split-private.json")
                split["holdoutPatients"] = ["subject"]
                ss.write(root / "split-private.json", split)
                with self.assertRaisesRegex(ValueError, "FROZEN_FILE_CHANGED"):
                    cf.load(root)
                run["frozenFiles"]["split-private.json"] = ss.file_sha(root / "split-private.json")
                run["bindingSha256"] = ss.digest({k: v for k, v in run.items() if k != "bindingSha256"})
                ss.write(root / "run.json", run)
                with self.assertRaisesRegex(ValueError, "TRAINING_ISOLATION"):
                    cf.load(root)

    def test_train_without_loader_validation_or_repeat_dispatch_is_blocked(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            run = {"bindingSha256": "a" * 64}
            ss.write(root / "loader-validation.json", {"status": "READY_FOR_TRAINING", "bindingSha256": "b" * 64})
            with patch.object(cf, "load", return_value=(root, run, [])):
                with self.assertRaisesRegex(ValueError, "VALIDATED_PREPARATION"):
                    cf.train(root)
                ss.write(root / "loader-validation.json", {"status": "READY_FOR_TRAINING", **run})
                with self.assertRaisesRegex(ValueError, "BOUND_EVALUATOR_VALIDATION_REQUIRED"):
                    cf.train(root)
                ss.write(root / "dispatch.json", {"status": "DISPATCHED"})
                with self.assertRaisesRegex(ValueError, "DISPATCH_ALREADY"):
                    cf.train(root)

    def test_resume_freeze_binds_checkpoint_and_keeps_parent_immutable(self):
        with tempfile.TemporaryDirectory() as temp:
            base = Path(temp)
            source, checkpoint_sha = self.resume_fixture(base)
            parent_before = ss.digest(cf.rb.snapshot(source))
            with patch.object(ss, "_model_check"):
                result = cf.freeze_resume(source, base / "aic-p1-selfsup-resume-v1",
                                          "aic-p1-selfsup-resume-v1", checkpoint_sha)
                child = base / "aic-p1-selfsup-resume-v1"
                run = ss.read(child / "run.json")
                self.assertEqual(result["resumeStepStart"], 3572)
                self.assertEqual(result["addedSteps"], 5061 - 3572)
                self.assertEqual(run["priorGpuSeconds"], 1288.03)
                self.assertEqual(run["resumption"]["sourceCheckpointSha256"], checkpoint_sha)
                self.assertEqual(run["resumption"]["dataOrderContinuity"],
                                 "NOT_BITWISE_IDENTICAL_DATALOADER_GENERATOR_NOT_SAVED")
                self.assertEqual(cf.load(child)[1]["bindingSha256"], run["bindingSha256"])
            self.assertEqual(ss.digest(cf.rb.snapshot(source)), parent_before)

    def test_resume_freeze_rejects_wrong_checkpoint_hash_and_completed_candidate(self):
        with tempfile.TemporaryDirectory() as temp:
            source, checkpoint_sha = self.resume_fixture(Path(temp))
            with patch.object(ss, "_model_check"):
                with self.assertRaisesRegex(ValueError, "BOUND_INCOMPLETE_CHECKPOINT"):
                    cf.freeze_resume(source, Path(temp) / "wrong", "aic-p1-selfsup-wrong", "f" * 64)
            with tempfile.TemporaryDirectory() as other:
                source, checkpoint_sha = self.resume_fixture(Path(other))
                report = ss.read(source / "candidate" / "training-report.json")
                report["trainingComplete"] = True
                ss.write(source / "candidate" / "training-report.json", report)
                execution = ss.read(source / "execution.json")
                execution["trainingReportSha256"] = ss.file_sha(source / "candidate" / "training-report.json")
                ss.write(source / "execution.json", execution)
                with patch.object(ss, "_model_check"):
                    with self.assertRaisesRegex(ValueError, "BOUND_INCOMPLETE_CHECKPOINT"):
                        cf.freeze_resume(source, Path(other) / "completed", "aic-p1-selfsup-completed", checkpoint_sha)

    def test_resume_state_requires_matching_embedded_state_and_ema_teacher(self):
        with tempfile.TemporaryDirectory() as temp:
            base = Path(temp)
            source, checkpoint_sha = self.resume_fixture(base)
            with patch.object(ss, "_model_check"):
                cf.freeze_resume(source, base / "child", "aic-p1-selfsup-resume-state", checkpoint_sha)
            root = base / "child"
            run = ss.read(root / "run.json")
            previous = ss.read(root / "candidate/training-report.json")
            state = {"report": copy.deepcopy(previous), "head": {}, "teacherHead": {},
                     "optimizer": {}, "center": object(), "rng": {}}
            fake_torch = SimpleNamespace(load=lambda *args, **kwargs: state)
            self.assertEqual(trainer._resume_state(root, run, fake_torch)[0], previous)
            state["report"]["steps"] = 3571
            with self.assertRaisesRegex(ValueError, "STATE_INVALID"):
                trainer._resume_state(root, run, fake_torch)
            state["report"]["steps"] = 3572
            (root / "candidate/teacher-backbone/model.safetensors").unlink()
            with self.assertRaisesRegex(ValueError, "STATE_INVALID"):
                trainer._resume_state(root, run, fake_torch)

    def test_fresh_dispatch_reserves_checkpoint_time_inside_wall_limit(self):
        import aic_p1_crossfov_evaluate as evaluator
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            run = {"schema": cf.EXECUTION_SCHEMA, "bindingSha256": "a" * 64, "priorGpuSeconds": 0}
            ss.write(root / "loader-validation.json", {"status": "READY_FOR_TRAINING", "bindingSha256": run["bindingSha256"]})
            ss.write(root / "evaluator-validation.json", {"status": "ready"})
            with patch.object(cf, "load", return_value=(root, run, [])), \
                    patch.object(evaluator, "readiness", return_value={"status": "ready"}), \
                    patch.object(ss, "_check_gpu", return_value="test"), \
                    patch.object(cf.subprocess, "run", return_value=SimpleNamespace(returncode=0)) as dispatched:
                cf.train(root)
            command = dispatched.call_args.args[0]
            loop_limit = int(command[command.index("--max-training-seconds") + 1])
            self.assertEqual(loop_limit, cf.PROTOCOL["trainingLoopLimitSeconds"])
            self.assertLess(loop_limit, dispatched.call_args.kwargs["timeout"])

    def test_public_package_keeps_pending_work_and_rejects_private_fields(self):
        with tempfile.TemporaryDirectory() as temp:
            root, output = Path(temp) / "private", Path(temp) / "public"
            run = {"runId": "aic-p1-selfsup-crossfov-preparation-test", "bindingSha256": "a" * 64,
                   "sourceBindingSha256": "b" * 64, "sourceAuditBindingSha256": "c" * 64,
                   "sourceSnapshots": {}, "counts": {"trainingPatients": 481, "trainingCases": 1417,
                   "trainingPairs": 3349, "quarantinedPatients": 1, "quarantinedCases": 15,
                   "holdoutCases": 332, "queryCases": 100}, "priorGpuSeconds": 1188.03, "remainingGpuSeconds": 13211.97}
            ss.write(root / "loader-validation.json", {"status": "READY_FOR_TRAINING", "bindingSha256": run["bindingSha256"]})
            ss.write(root / "execution.json", {"status": "PREPARED_NOT_DISPATCHED"})
            with patch.object(cf, "load", return_value=(root, run, [])):
                self.assertEqual(cf.package(root, output)["status"], "VALID")
            report = ss.read(output / "report.json")
            self.assertEqual(report["nearDuplicateStatus"], "UNRESOLVED_TRAIN_PATIENT_QUARANTINED")
            self.assertEqual(report["evaluationImplementation"], "PENDING_NO_NEW_MODEL_METRICS")
            for key, value in (("caseId", "secret"), ("independentValidation", True), ("newModelCalls", 1)):
                ss.write(output / "report.json", {**report, key: value})
                ss.write(output / "checksums.json", {"files": {"report.json": ss.file_sha(output / "report.json")}})
                with self.assertRaisesRegex(ValueError, "PUBLIC_CONTRACT"):
                    cf.verify_public(output)


if __name__ == "__main__":
    unittest.main()
