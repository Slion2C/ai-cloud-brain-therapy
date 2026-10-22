"""Prepare one quarantined cross-FOV candidate without changing sealed v1 runs."""
from __future__ import annotations

import argparse
import datetime as dt
import math
import os
from pathlib import Path
import random
import re
import shutil
import subprocess
import sys

import numpy as np
from PIL import Image, ImageEnhance, ImageFilter

import aic_p1_controls as controls
import aic_p1_robustness as rb
import aic_p1_selfsup as ss
import aic_p1_source_audit as sa

SCHEMA = "aic-p1-crossfov-preparation-v1"
EXECUTION_SCHEMA = "aic-p1-crossfov-execution-v1"
ENTRY = Path(__file__).resolve().parents[3] / "scripts/run_aic_p1_crossfov.py"
TRAINER = Path(__file__).with_name("train_ct_crossfov.py")
PROTOCOL = {
    "seed": 42, "initialization": "PINNED_RAD_DINO_NOT_V1_WEIGHTS",
    "pairing": "SAME_CASE_SAME_SOURCE_SLICE_TIGHT_CONTEXT", "pairUnit": "SOURCE_SLICE",
    "spatialAugmentation": "FULL_FRAME_RESIZE_SHARED_HORIZONTAL_FLIP_NO_SPATIAL_CROP",
    "globalSize": 224, "localSize": 98, "localViews": 2,
    "localPolicy": "FULL_TIGHT_AND_CONTEXT_FRAMES_RESIZED_WITHOUT_CROP",
    "brightnessRange": [0.82, 1.18], "contrastRange": [0.82, 1.18],
    "blurProbability": 0.5, "blurRadiusRange": [0.1, 1.2],
    "batchSize": 4, "workers": 0, "optimizerSteps": 5061, "checkpointEverySteps": 500,
    "learningRate": 1e-5, "weightDecay": 1e-4, "headOutputDimension": 8192,
    "teacherMomentumStart": 0.996, "centerMomentum": 0.9,
    "studentTemperature": 0.1, "teacherTemperature": 0.04, "gradientClip": 3.0,
    "headHiddenDimension": 2048, "headBottleneckDimension": 256, "amp": "bf16",
    "trainingLoopLimitSeconds": 1740, "dispatchHardLimitSeconds": 1800,
    "trainingWallLimitSeconds": 1800, "evaluationReserveSeconds": 900,
    "priorBudgetPolicy": "CUMULATIVE_ORIGINAL_FOUR_HOURS_NO_RESET",
    "quarantine": "ALL_CASES_OF_FLAGGED_TRAIN_PATIENTS", "selection": "FIXED_FINAL_STEP_NO_HOLDOUT_SELECTION",
    "evaluation": {"models": ["initialization", "v1", "crossfov_candidate"],
                   "holdoutCases": 332, "gallery": "UNCHANGED_CONTROLS_HOLDOUT",
                   "tasks": ["same_image", "cross_fov", "cross_slice", "matched_area_regions", "swap_seam_controls"],
                   "bootstrapSeed": 42, "bootstrapIterations": 2000,
                   "missingSlices": "FULL_DENOMINATOR_METRICS_NULL",
                   "contractionRankRatioWarning": 0.6, "contractionNegativeCosineIncreaseWarning": 0.05,
                   "regionSquareSize": 64, "centerSquareOrigin": [80, 80], "offsetSquareOrigin": [8, 8],
                   "swapFeatherPixels": 8},
    "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "independentValidation": False,
}
PAIR_KEYS = {"pairId", "caseId", "subjectId", "evidenceId", "slice", "sourceSliceSha256",
             "tightPath", "tightSHA256", "contextPath", "contextSHA256", "tightFootprintInContext"}


def tool_files():
    return {"entry": ENTRY, "runner": Path(__file__), "trainer": TRAINER,
            "evaluator": Path(__file__).with_name("aic_p1_crossfov_evaluate.py"),
            "dino": Path(__file__).with_name("train_ct_dino.py"),
            "selfsup": Path(ss.__file__), "controls": Path(controls.__file__),
            "robustness": Path(rb.__file__), "sourceAudit": Path(sa.__file__),
            "selfsupEntry": ss.ENTRYPOINT_SCRIPT, "controlsEntry": controls.ENTRY,
            "robustnessEntry": rb.ENTRY, "sourceAuditEntry": sa.ENTRY}


def quarantine_rows(train, holdout, near):
    train_by = {x["caseId"]: x for x in train}
    holdout_by = {x["caseId"]: x for x in holdout}
    if (len(train_by) != len(train) or len(holdout_by) != len(holdout)
            or set(train_by) & set(holdout_by)
            or {x["subjectId"] for x in train} & {x["subjectId"] for x in holdout}):
        raise ValueError("FROZEN_SPLIT_OVERLAP")
    patients = set()
    for pair in near:
        for side, by in (("train", train_by), ("holdout", holdout_by)):
            flag = pair[side]
            row = by.get(flag["caseId"])
            scale = flag.get("scale")
            if (not row or row["subjectId"] != flag["subjectId"] or scale not in {"tight", "context"}
                    or not any(i[scale + "SHA256"] == flag["sha256"]
                               and Path(i[scale + "Path"]) == Path(flag["path"]) for i in row["images"])):
                raise ValueError("NEAR_FLAG_NOT_BOUND_TO_FROZEN_IMAGE")
        patients.add(pair["train"]["subjectId"])
    safe = [x for x in train if x["subjectId"] not in patients]
    excluded = [x for x in train if x["subjectId"] in patients]
    if not safe or not excluded:
        raise ValueError("QUARANTINE_EVIDENCE_REQUIRED")
    return safe, excluded, patients


def footprint(row, geometry):
    sa.fov_ratio(row, geometry)
    box, spacing, shape = row["box"], row["spacing"], geometry["shape"]
    tight = [math.floor(box[0]), math.floor(box[1]), math.ceil(box[3]), math.ceil(box[4])]
    context = [max(0, math.floor(box[0] - 10 / spacing[0])), max(0, math.floor(box[1] - 10 / spacing[1])),
               min(shape[0], math.ceil(box[3] + 10 / spacing[0])), min(shape[1], math.ceil(box[4] + 10 / spacing[1]))]
    width, height = context[2] - context[0], context[3] - context[1]
    ratio = 512 / max(width, height)
    resized_w, resized_h = max(1, round(width * ratio)), max(1, round(height * ratio))
    left, top = (512 - resized_w) // 2, (512 - resized_h) // 2
    result = [(left + (tight[0] - context[0]) * resized_w / width) / 512,
              (top + (tight[1] - context[1]) * resized_h / height) / 512,
              (left + (tight[2] - context[0]) * resized_w / width) / 512,
              (top + (tight[3] - context[1]) * resized_h / height) / 512]
    validate_footprint(result)
    return result


def validate_footprint(box):
    if (not isinstance(box, list) or len(box) != 4
            or not all(type(v) in (int, float) and math.isfinite(v) and 0 <= v <= 1 for v in box)
            or box[0] >= box[2] or box[1] >= box[3]):
        raise ValueError("COMMON_CONTENT_FOOTPRINT_INVALID")


def make_pairs(safe, raw_by_case, source_root):
    pairs, dependencies = [], {}
    for clean in sorted(safe, key=lambda x: x["caseId"]):
        raw = raw_by_case[clean["caseId"]]
        if any(raw.get(k) != clean[k] for k in ("caseId", "subjectId", "evidenceId")):
            raise ValueError("PAIR_IDENTITY_CHANGED")
        gp = sa.bounded_file(raw["geometryPath"], source_root)
        geometry = ss.read(gp)
        sa.geometry_binding(raw, geometry)
        dependencies[str(gp)] = ss.file_sha(gp)
        common = footprint(raw, geometry)
        raw_images = {i["slice"]: i for i in raw["images"]}
        if set(raw_images) != {i["slice"] for i in clean["images"]}:
            raise ValueError("PAIR_SLICE_SET_CHANGED")
        for image in sorted(clean["images"], key=lambda x: x["slice"]):
            original = raw_images[image["slice"]]
            pair = {"caseId": clean["caseId"], "subjectId": clean["subjectId"], "evidenceId": clean["evidenceId"],
                    "slice": image["slice"], "sourceSliceSha256": ss.digest(original["sourceSOPInstanceUID"]),
                    "tightFootprintInContext": common}
            for scale in ("tight", "context"):
                path = sa.bounded_file(image[scale + "Path"], source_root)
                if (original[scale + "SHA256"] != image[scale + "SHA256"]
                        or sa.bounded_file(original[scale + "Path"], source_root) != path
                        or ss.file_sha(path) != image[scale + "SHA256"]):
                    raise ValueError("PAIR_SOURCE_HASH_OR_PATH_CHANGED")
                with Image.open(path) as im:
                    if im.size != (512, 512):
                        raise ValueError("PAIR_IMAGE_SIZE_CHANGED")
                pair[scale + "Path"] = str(path)
                pair[scale + "SHA256"] = image[scale + "SHA256"]
                dependencies[str(path)] = image[scale + "SHA256"]
            pair["pairId"] = ss.digest(pair)
            pairs.append(pair)
    return pairs, dependencies


def validate_pairs(pairs, source_root):
    if not isinstance(pairs, list) or not pairs:
        raise ValueError("PAIR_MANIFEST_EMPTY")
    seen = set()
    for pair in pairs:
        if (set(pair) != PAIR_KEYS or type(pair["slice"]) is not int or pair["slice"] < 0
                or any(not isinstance(pair[k], str) or not pair[k] for k in ("caseId", "subjectId", "evidenceId"))
                or not re.fullmatch(r"[a-f0-9]{64}", pair["sourceSliceSha256"])
                or ss.digest({k: v for k, v in pair.items() if k != "pairId"}) != pair["pairId"]):
            raise ValueError("PAIR_CONTRACT_OR_BINDING_INVALID")
        key = (pair["caseId"], pair["slice"])
        if key in seen:
            raise ValueError("DUPLICATE_PAIR")
        seen.add(key)
        validate_footprint(pair["tightFootprintInContext"])
        for scale in ("tight", "context"):
            path = sa.bounded_file(pair[scale + "Path"], source_root)
            if ss.file_sha(path) != pair[scale + "SHA256"]:
                raise ValueError("PAIR_ASSET_CHANGED")
    return pairs


def transformed_pair(pair, seed, epoch, index):
    """Keep every original pixel's field of view; both globals share the flip."""
    rng = random.Random(ss.digest([seed, epoch, index]))
    flipped = rng.random() < .5
    views = []
    for size, scale in ((224, "tight"), (224, "context"), (98, "tight"), (98, "context")):
        with Image.open(pair[scale + "Path"]) as im:
            image = im.convert("RGB")
        if flipped:
            image = image.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        image = ImageEnhance.Brightness(image).enhance(rng.uniform(.82, 1.18))
        image = ImageEnhance.Contrast(image).enhance(rng.uniform(.82, 1.18))
        if rng.random() < .5:
            image = image.filter(ImageFilter.GaussianBlur(rng.uniform(.1, 1.2)))
        image = image.resize((size, size), Image.Resampling.BICUBIC)
        a = np.asarray(image, dtype=np.float32) / 255
        views.append(np.ascontiguousarray(((a - .5307) / .2583).transpose(2, 0, 1)))
    box = list(pair["tightFootprintInContext"])
    if flipped:
        box = [1 - box[2], box[1], 1 - box[0], box[3]]
    validate_footprint(box)
    return views, {"sharedFlip": flipped, "contextCommonContentBox": box, "spatialCropApplied": False}


class PairedDataset:
    def __init__(self, pairs, seed=42):
        self.pairs, self.seed, self.epoch = pairs, seed, 0

    def __len__(self):
        return len(self.pairs)

    def __getitem__(self, index):
        import torch
        views, _ = transformed_pair(self.pairs[index], self.seed, self.epoch, index)
        return [torch.from_numpy(v) for v in views]


def matched_region(image, region, donor=None, feather=False):
    """Equal 64-square controls; neither region is a lesion/background label."""
    if image.size != (224, 224) or region not in {"center", "offset"}:
        raise ValueError("MATCHED_REGION_INPUT_INVALID")
    x, y = (80, 80) if region == "center" else (8, 8)
    mask = Image.new("L", (224, 224))
    mask.paste(255, (x, y, x + 64, y + 64))
    if feather:
        mask = mask.filter(ImageFilter.GaussianBlur(8))
    other = donor.convert("RGB") if donor is not None else Image.new("RGB", (224, 224), (135,) * 3)
    if other.size != image.size:
        raise ValueError("MATCHED_REGION_DONOR_SIZE_INVALID")
    return Image.composite(image.convert("RGB"), other, mask)


def load(root):
    root = Path(root).resolve(strict=True)
    run = ss.read(root / "run.json")
    if (run.get("schema") not in {SCHEMA, EXECUTION_SCHEMA} or run.get("protocol") != PROTOCOL
            or run.get("tools") != {k: ss.file_sha(v) for k, v in tool_files().items()}
            or ss.digest({k: v for k, v in run.items() if k != "bindingSha256"}) != run.get("bindingSha256")):
        raise ValueError("CROSSFOV_RUN_OR_TOOLS_CHANGED")
    for name, expected in run["frozenFiles"].items():
        path = sa.bounded_file(name, root)
        if ss.file_sha(path) != expected:
            raise ValueError("CROSSFOV_FROZEN_FILE_CHANGED")
    for source, expected in run["sourceSnapshots"].items():
        if ss.digest(rb.snapshot(Path(source))) != expected:
            raise ValueError("SEALED_SOURCE_CHANGED")
    for path, expected in ss.read(root / "dependencies-private.json").items():
        if ss.file_sha(path) != expected:
            raise ValueError("CROSSFOV_DEPENDENCY_CHANGED")
    ss._model_check(run["initModelDirectory"])
    pairs = validate_pairs(ss.read(root / "pairs-private.json"), run["sourceRoot"])
    split = ss.read(root / "split-private.json")
    actual = {p["subjectId"] for p in pairs}
    if (actual != set(split["trainingPatients"])
            or actual & (set(split["holdoutPatients"]) | set(split["queryPatients"]) | set(split["quarantinedPatients"]))):
        raise ValueError("CROSSFOV_TRAINING_ISOLATION_FAILED")
    return root, run, pairs


def freeze_execution(preparation_run, root, run_id):
    """Bind current tested tools to a sealed preparation without rewriting it."""
    import aic_p1_crossfov_evaluate as evaluator
    source = Path(preparation_run).resolve(strict=True)
    before = rb.snapshot(source)
    rb.check_seal(before, ss.read(source / "PRIVATE-SHA256.json"), source)
    old = ss.read(source / "run.json")
    if (old.get("schema") != SCHEMA or old.get("protocol") != PROTOCOL
            or ss.digest({k: v for k, v in old.items() if k != "bindingSha256"}) != old.get("bindingSha256")
            or ss.read(source / "execution.json").get("status") != "PREPARED_NOT_DISPATCHED"
            or (source / "dispatch.json").exists()):
        raise ValueError("SEALED_UNDISPATCHED_PREPARATION_REQUIRED")
    for key, expected in old["tools"].items():
        original = tool_files()[key]
        copied = source / "tools" / original.relative_to(ENTRY.parents[1])
        if ss.file_sha(copied) != expected:
            raise ValueError("SEALED_PREPARATION_TOOL_CHANGED")
    for name, expected in old["frozenFiles"].items():
        if ss.file_sha(sa.bounded_file(name, source)) != expected:
            raise ValueError("SEALED_PREPARATION_DATA_CHANGED")
    root = Path(root).resolve()
    if (root.exists() or root.is_relative_to(source) or source.is_relative_to(root)
            or not re.fullmatch(r"aic-p1-selfsup-[a-z0-9-]{1,100}", run_id)):
        raise ValueError("NEW_SEPARATE_EXECUTION_RUN_REQUIRED")
    for registered in root.parent.glob("*/run.json"):
        other = ss.read(registered)
        if (other.get("schema") in {SCHEMA, EXECUTION_SCHEMA}
                and other.get("sourceBindingSha256") == old["sourceBindingSha256"]
                and (registered.parent / "dispatch.json").exists()):
            raise ValueError("SINGLE_ADDITIONAL_CANDIDATE_ALREADY_REGISTERED")
    for name in old["frozenFiles"]:
        target = root / name
        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        target.write_bytes((source / name).read_bytes())
        target.chmod(0o600)
    for path in tool_files().values():
        target = root / "tools" / path.relative_to(ENTRY.parents[1])
        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        target.write_bytes(path.read_bytes())
        target.chmod(0o600)
    run = {**old, "schema": EXECUTION_SCHEMA, "runId": run_id,
           "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
           "preparationBindingSha256": old["bindingSha256"], "preparationSnapshotSha256": ss.digest(before),
           "sourceSnapshots": {**old["sourceSnapshots"], str(source): ss.digest(before)},
           "tools": {k: ss.file_sha(v) for k, v in tool_files().items()}, "evaluationProtocol": evaluator.PROTOCOL}
    run.pop("bindingSha256")
    run["bindingSha256"] = ss.digest(run)
    ss.write(root / "run.json", run, immutable=True)
    load(root)
    ss.write(root / "execution.json", {"status": "FROZEN_NOT_DISPATCHED", "bindingSha256": run["bindingSha256"],
             "newModelCalls": 0, "gpuWallSeconds": 0, "trainingStatus": "NOT_STARTED"}, immutable=True)
    if rb.snapshot(source) != before:
        raise ValueError("PREPARATION_CHANGED_DURING_FREEZE")
    return {"status": "FROZEN_NOT_DISPATCHED", "bindingSha256": run["bindingSha256"], "counts": run["counts"]}


def _resume_source(source, expected_checkpoint_sha256):
    source = Path(source).resolve(strict=True)
    old = ss.read(source / "run.json")
    if (old.get("schema") != EXECUTION_SCHEMA or old.get("protocol") != PROTOCOL
            or old.get("runId") != "aic-p1-selfsup-20261018-crossfov-execution-v1"
            or ss.digest({k: v for k, v in old.items() if k != "bindingSha256"}) != old.get("bindingSha256")):
        raise ValueError("BOUND_INCOMPLETE_SOURCE_RUN_REQUIRED")
    if not re.fullmatch(r"[a-f0-9]{64}", expected_checkpoint_sha256 or ""):
        raise ValueError("EXPECTED_CHECKPOINT_SHA256_REQUIRED")
    execution = ss.read(source / "execution.json")
    dispatch = ss.read(source / "dispatch.json")
    if (execution.get("bindingSha256") != old["bindingSha256"]
            or dispatch.get("bindingSha256") != old["bindingSha256"]
            or dispatch.get("status") != "DISPATCHED"
            or execution.get("status") != "INCOMPLETE"
            or execution.get("trainingStatus") != "BUDGET_EXHAUSTED"
            or execution.get("clinicalStatus") != "UNSCORABLE"
            or any((source / name).exists() for name in ("evaluation-dispatch.json", "evaluation.json"))):
        raise ValueError("INCOMPLETE_UNEVALUATED_SOURCE_REQUIRED")
    for name, expected in old["tools"].items():
        archived = source / "tools" / tool_files()[name].relative_to(ENTRY.parents[1])
        if not archived.is_file() or ss.file_sha(archived) != expected:
            raise ValueError("SOURCE_ARCHIVED_TOOL_CHANGED")
    for name, expected in old["frozenFiles"].items():
        if ss.file_sha(sa.bounded_file(name, source)) != expected:
            raise ValueError("SOURCE_FROZEN_FILE_CHANGED")
    for path, expected in old["sourceSnapshots"].items():
        if ss.digest(rb.snapshot(Path(path))) != expected:
            raise ValueError("SOURCE_LINEAGE_CHANGED")
    for path, expected in ss.read(source / "dependencies-private.json").items():
        if ss.file_sha(path) != expected:
            raise ValueError("SOURCE_DEPENDENCY_CHANGED")
    pairs = validate_pairs(ss.read(source / "pairs-private.json"), old["sourceRoot"])
    split = ss.read(source / "split-private.json")
    train_subjects = {pair["subjectId"] for pair in pairs}
    if (train_subjects != set(split.get("trainingPatients", []))
            or train_subjects & (set(split.get("holdoutPatients", []))
                                 | set(split.get("queryPatients", []))
                                 | set(split.get("quarantinedPatients", [])))
            or old.get("counts", {}).get("trainingPairs") != len(pairs)):
        raise ValueError("SOURCE_TRAINING_PARTITION_INVALID")
    checkpoint = source / "candidate" / "training-state.pt"
    training_report_path = source / "candidate" / "training-report.json"
    checkpoint_sha = ss.file_sha(checkpoint)
    report_sha = ss.file_sha(training_report_path)
    report = ss.read(training_report_path)
    if (checkpoint_sha != expected_checkpoint_sha256
            or checkpoint_sha != execution.get("checkpointSha256")
            or report_sha != execution.get("trainingReportSha256")
            or report.get("bindingSha256") != old["bindingSha256"]
            or report.get("pairsSha256") != old["frozenFiles"]["pairs-private.json"]
            or report.get("steps") != execution.get("steps")
            or report.get("plannedSteps") != PROTOCOL["optimizerSteps"]
            or report.get("trainingComplete") is not False
            or report.get("trainingStatus") != "BUDGET_EXHAUSTED"
            or report.get("initializationSha256") != old["initWeightSha256"]
            or not 0 < report.get("steps", 0) < PROTOCOL["optimizerSteps"]):
        raise ValueError("BOUND_INCOMPLETE_CHECKPOINT_REQUIRED")
    if ss.file_sha(source / "candidate" / "backbone" / "model.safetensors") != report.get("studentBackboneSHA256"):
        raise ValueError("SOURCE_STUDENT_BACKBONE_CHANGED")
    ss._model_check(old["initModelDirectory"])
    cumulative = execution.get("cumulativeGpuSeconds")
    expected_cumulative = old["priorGpuSeconds"] + execution.get("gpuWallSeconds", -1)
    if (type(cumulative) not in (int, float) or not math.isfinite(cumulative)
            or abs(cumulative - expected_cumulative) > .02 or cumulative > ss.TOTAL_GPU_SECONDS):
        raise ValueError("CUMULATIVE_GPU_LEDGER_INVALID")
    import aic_p1_crossfov_evaluate as evaluator
    remaining = ss.TOTAL_GPU_SECONDS - cumulative
    training_limit = min(PROTOCOL["trainingLoopLimitSeconds"],
                         remaining - evaluator.PROTOCOL["maxWallSeconds"])
    if training_limit < 1:
        raise ValueError("CUMULATIVE_GPU_BUDGET_INSUFFICIENT")
    return source, old, execution, report, pairs, cumulative, training_limit


def freeze_resume(source_run, root, run_id, checkpoint_sha256):
    """Create a new execution bound to one incomplete checkpoint; retain its parent unchanged."""
    source, old, execution, report, pairs, cumulative, training_limit = _resume_source(
        source_run, checkpoint_sha256)
    root = Path(root).resolve()
    if (root.exists() or root.parent != source.parent or root == source
            or not re.fullmatch(r"aic-p1-selfsup-[a-z0-9-]{1,100}", run_id)
            or run_id == old["runId"]):
        raise ValueError("NEW_SIBLING_RESUME_RUN_REQUIRED")
    for registered in root.parent.glob("*/run.json"):
        other = ss.read(registered)
        lineage = other.get("resumption") or {}
        if (lineage.get("sourceRunId") == old["runId"]
                and lineage.get("sourceCheckpointSha256") == checkpoint_sha256):
            raise ValueError("CHECKPOINT_ALREADY_HAS_RESUME_RUN")

    source_snapshot = ss.digest(rb.snapshot(source))
    for name in old["frozenFiles"]:
        target = root / name
        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        shutil.copyfile(source / name, target)
        target.chmod(0o600)
    shutil.copytree(source / "candidate", root / "candidate")
    for folder, dirs, files in os.walk(root / "candidate"):
        Path(folder).chmod(0o700)
        for filename in files:
            (Path(folder) / filename).chmod(0o600)
    for path in tool_files().values():
        target = root / "tools" / path.relative_to(ENTRY.parents[1])
        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        shutil.copyfile(path, target)
        target.chmod(0o600)

    import aic_p1_crossfov_evaluate as evaluator
    resume = {"sourceRunId": old["runId"], "sourceBindingSha256": old["bindingSha256"],
              "sourceExecutionSha256": ss.file_sha(source / "execution.json"),
              "sourceTrainingReportSha256": ss.file_sha(source / "candidate" / "training-report.json"),
              "sourceCheckpointSha256": checkpoint_sha256, "sourceStep": report["steps"],
              "targetStep": PROTOCOL["optimizerSteps"], "addedSteps": PROTOCOL["optimizerSteps"] - report["steps"],
              "cumulativeGpuSecondsBeforeResume": round(cumulative, 2),
              "remainingGpuSecondsBeforeResume": round(ss.TOTAL_GPU_SECONDS - cumulative, 2),
              "maxTrainingSeconds": int(training_limit),
              "evaluationReserveSeconds": evaluator.PROTOCOL["maxWallSeconds"],
              "trainingStateContinuity": "MODEL_EMA_OPTIMIZER_CENTER_GLOBAL_RNG_RESTORED",
              "dataOrderContinuity": "NOT_BITWISE_IDENTICAL_DATALOADER_GENERATOR_NOT_SAVED",
              "budgetPolicy": "CUMULATIVE_ORIGINAL_FOUR_HOURS_NO_RESET"}
    resume_parent = {"schema": "aic-p1-crossfov-resume-parent-v1", "runId": old["runId"],
                     "bindingSha256": old["bindingSha256"], "executionSha256": resume["sourceExecutionSha256"],
                     "checkpointSha256": checkpoint_sha256, "trainingReportSha256": resume["sourceTrainingReportSha256"],
                     "step": report["steps"], "parentTreeSha256": source_snapshot,
                     "technicalOnly": True, "clinicalStatus": "UNSCORABLE"}
    ss.write(root / "resume-parent.json", resume_parent, immutable=True)
    run = {**old, "schema": EXECUTION_SCHEMA, "runId": run_id,
           "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
           "sourceSnapshots": {**old["sourceSnapshots"], str(source): source_snapshot},
           "frozenFiles": {**old["frozenFiles"], "resume-parent.json": ss.file_sha(root / "resume-parent.json")},
           "tools": {k: ss.file_sha(v) for k, v in tool_files().items()},
           "priorGpuSeconds": round(cumulative, 2),
           "remainingGpuSeconds": round(ss.TOTAL_GPU_SECONDS - cumulative, 2),
           "resumption": resume}
    run.pop("bindingSha256")
    run["bindingSha256"] = ss.digest(run)
    ss.write(root / "run.json", run, immutable=True)
    load(root)
    ss.write(root / "execution.json", {"status": "RESUME_FROZEN_NOT_DISPATCHED",
             "trainingStatus": "NOT_STARTED", "bindingSha256": run["bindingSha256"],
             "resumedFromRunId": old["runId"], "resumeStepStart": report["steps"],
             "steps": report["steps"], "newModelCalls": 0, "gpuWallSeconds": 0,
             "cumulativeGpuSeconds": round(cumulative, 2), "checkpointSha256": checkpoint_sha256,
             "clinicalStatus": "UNSCORABLE"}, immutable=True)
    if ss.digest(rb.snapshot(source)) != source_snapshot:
        raise ValueError("SOURCE_RUN_CHANGED_DURING_RESUME_FREEZE")
    return {"status": "RESUME_FROZEN_NOT_DISPATCHED", "runId": run_id,
            "bindingSha256": run["bindingSha256"], "resumeStepStart": report["steps"],
            "targetStep": PROTOCOL["optimizerSteps"], "addedSteps": resume["addedSteps"],
            "maxTrainingSeconds": training_limit, "remainingGpuSeconds": run["remainingGpuSeconds"],
            "clinicalStatus": "UNSCORABLE"}


def _validate_resume_candidate(root, run):
    resume = run.get("resumption")
    if not isinstance(resume, dict):
        return None
    parent = ss.read(root / "resume-parent.json")
    checkpoint = root / "candidate" / "training-state.pt"
    report_path = root / "candidate" / "training-report.json"
    report = ss.read(report_path)
    if (parent.get("runId") != resume["sourceRunId"]
            or parent.get("bindingSha256") != resume["sourceBindingSha256"]
            or parent.get("checkpointSha256") != resume["sourceCheckpointSha256"]
            or ss.file_sha(checkpoint) != resume["sourceCheckpointSha256"]
            or ss.file_sha(report_path) != resume["sourceTrainingReportSha256"]
            or report.get("bindingSha256") != resume["sourceBindingSha256"]
            or report.get("steps") != resume["sourceStep"]
            or report.get("trainingComplete") is not False
            or report.get("trainingStatus") != "BUDGET_EXHAUSTED"):
        raise ValueError("RESUME_CHECKPOINT_BINDING_INVALID")
    if ss.file_sha(root / "candidate" / "backbone" / "model.safetensors") != report.get("studentBackboneSHA256"):
        raise ValueError("RESUME_BACKBONE_BINDING_INVALID")
    return report


def prepare(source_run, robustness_run, controls_run, source_audit_run, manifest, root, run_id):
    if not re.fullmatch(r"aic-p1-selfsup-[a-z0-9-]{1,100}", run_id):
        raise ValueError("RUN_ID_INVALID")
    source, original, _ = rb._source(source_run)
    control_root, control_run, control_source, _ = controls._binding(controls_run)
    prior = Path(robustness_run).resolve(strict=True)
    audited = Path(source_audit_run).resolve(strict=True)
    if control_source != source or Path(control_run["robustnessRun"]).resolve() != prior:
        raise ValueError("SOURCE_RUN_MISMATCH")
    sa.verify_public(audited / "public")
    ar = ss.read(audited / "run.json")
    if (ar.get("sourceBindingSha256") != original["bindingSha256"]
            or ar.get("controlsBindingSha256") != control_run["bindingSha256"]
            or ss.digest({k: v for k, v in ar.items() if k != "bindingSha256"}) != ar.get("bindingSha256")):
        raise ValueError("SOURCE_AUDIT_BINDING_INVALID")
    for p in (source, prior, control_root, audited):
        snap = rb.snapshot(p)
        seal = ss.read(p / "PRIVATE-SHA256.json")
        rb.check_seal(snap, seal, p)
    report = ss.read(audited / "public/report.json")
    if report["status"] != "NO_CHECKED_EXACT_OVERLAP_NEAR_FLAGS_RETAINED":
        raise ValueError("SOURCE_AUDIT_NOT_READY")
    root = Path(root).resolve()
    sources = [source, prior, control_root, audited]
    if root.exists() or any(root.is_relative_to(p) or p.is_relative_to(root) for p in sources):
        raise ValueError("NEW_SEPARATE_PREPARATION_RUN_REQUIRED")
    for registered in root.parent.glob("*/run.json"):
        other = ss.read(registered)
        if (other.get("schema") == SCHEMA and other.get("sourceBindingSha256") == original["bindingSha256"]
                and (registered.parent / "dispatch.json").exists()):
            raise ValueError("SINGLE_ADDITIONAL_CANDIDATE_ALREADY_REGISTERED")
    snapshots = {str(p): ss.digest(rb.snapshot(p)) for p in sources}
    source_root = Path(original["sourceRoot"]).resolve(strict=True)
    manifest = sa.bounded_file(manifest, source_root)
    if ss.file_sha(manifest) != ar["sourceManifestSha256"]:
        raise ValueError("AUDITED_MANIFEST_CHANGED")
    for path, expected in ss.read(audited / "dependencies-private.json").items():
        if ss.file_sha(path) != expected:
            raise ValueError("AUDITED_SOURCE_DEPENDENCY_CHANGED")
    cohort = ss.read(Path(original["parentRoot"]) / "cohort.json")
    raw = ss.read(manifest)
    gallery, queries = sa.bind_rows(raw, cohort["gallery"]), sa.bind_rows(raw, cohort["queries"])
    train = ss.read(source / "train-manifest.json")
    holdout = ss.read(source / "holdout-manifest.json")
    near = ss.read(prior / "near-duplicates-private.json")
    safe, excluded, patients = quarantine_rows(train, holdout, near)
    pairs, dependencies = make_pairs(safe, {x["caseId"]: x for x in gallery}, source_root)
    validate_pairs(pairs, source_root)
    evaluation = ss.read(control_root / "evaluation.json")
    prior_seconds = evaluation["priorGpuSeconds"] + evaluation["gpuWallSeconds"]
    if not math.isfinite(prior_seconds) or prior_seconds < 0 or prior_seconds + 2700 > ss.TOTAL_GPU_SECONDS:
        raise ValueError("CUMULATIVE_GPU_BUDGET_INSUFFICIENT")
    model_dir, _ = ss._model_check(original["initModelDirectory"])
    # No source edits: the old split and full holdout samples are copied byte-for-byte.
    frozen = {"pairs-private.json": pairs,
              "quarantine-private.json": {"subjects": sorted(patients), "cases": sorted(x["caseId"] for x in excluded),
                                           "reason": "UNRESOLVED_CROSS_SPLIT_NEAR_DUPLICATE_CONSERVATIVE_QUARANTINE",
                                           "oldMetricsRecomputed": False, "flagAdjudicated": False},
              "split-private.json": {"trainingPatients": sorted({x["subjectId"] for x in safe}),
                                     "holdoutPatients": sorted({x["subjectId"] for x in holdout}),
                                     "queryPatients": sorted({x["subjectId"] for x in queries}),
                                     "quarantinedPatients": sorted(patients)},
              "dependencies-private.json": dependencies}
    tools = {k: ss.file_sha(v) for k, v in tool_files().items()}
    for name, value in frozen.items():
        ss.write(root / name, value, immutable=True)
    samples = ss.read(control_root / "samples-private.json")["holdout"]
    ss.write(root / "holdout-samples-private.json", samples, immutable=True)
    (root / "holdout-manifest.json").write_bytes((source / "holdout-manifest.json").read_bytes())
    (root / "holdout-manifest.json").chmod(0o600)
    for path in tool_files().values():
        target = root / "tools" / str(path.relative_to(ENTRY.parents[1]))
        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        target.write_bytes(path.read_bytes())
        target.chmod(0o600)
    frozen_files = {name: ss.file_sha(root / name) for name in [*frozen, "holdout-samples-private.json", "holdout-manifest.json"]}
    binding = {"schema": SCHEMA, "runId": run_id, "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
               "protocol": PROTOCOL, "sourceBindingSha256": original["bindingSha256"],
               "sourceAuditBindingSha256": ar["bindingSha256"], "controlsBindingSha256": control_run["bindingSha256"],
               "sourceRoot": str(source_root), "initModelDirectory": str(model_dir),
               "initWeightSha256": ss.file_sha(model_dir / "model.safetensors"),
               "sourceSnapshots": snapshots, "frozenFiles": frozen_files, "tools": tools,
               "priorGpuSeconds": prior_seconds, "remainingGpuSeconds": round(ss.TOTAL_GPU_SECONDS - prior_seconds, 2),
               "counts": {"trainingPatients": len({p["subjectId"] for p in pairs}), "trainingCases": len(safe),
                          "trainingPairs": len(pairs), "quarantinedPatients": len(patients), "quarantinedCases": len(excluded),
                          "holdoutCases": len(holdout), "queryCases": len(queries)},
               "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None}
    binding["bindingSha256"] = ss.digest(binding)
    ss.write(root / "run.json", binding, immutable=True)
    ss.write(root / "execution.json", {"status": "PREPARED_NOT_DISPATCHED", "bindingSha256": binding["bindingSha256"],
                                       "newModelCalls": 0, "gpuWallSeconds": 0, "trainingStatus": "NOT_STARTED"}, immutable=True)
    if any(ss.digest(rb.snapshot(Path(p))) != sha for p, sha in snapshots.items()):
        raise ValueError("SEALED_SOURCE_CHANGED_DURING_PREPARATION")
    return {"status": "PREPARED_NOT_DISPATCHED", "bindingSha256": binding["bindingSha256"],
            "counts": binding["counts"], "remainingGpuSeconds": binding["remainingGpuSeconds"], "newModelCalls": 0}


def validate(root):
    root, run, pairs = load(root)
    gpu_name = ss._check_gpu()
    views_checked = 0
    for index in (0, len(pairs) - 1):
        views, metadata = transformed_pair(pairs[index], 42, 0, index)
        if ([v.shape for v in views] != [(3, 224, 224)] * 2 + [(3, 98, 98)] * 2
                or not all(np.isfinite(v).all() for v in views) or metadata["spatialCropApplied"]):
            raise ValueError("PAIR_LOADER_VALIDATION_FAILED")
        views_checked += len(views)
    for region in ("center", "offset"):
        image = Image.new("RGB", (224, 224), (20, 40, 60))
        if not np.array_equal(np.asarray(matched_region(image, region, image)), np.asarray(image)):
            raise ValueError("SELF_SWAP_CONTROL_FAILED")
    import train_ct_dino
    dataset = PairedDataset(pairs)
    batch = train_ct_dino.collate_views([dataset[0], dataset[len(pairs) - 1]])
    if [tuple(v.shape) for v in batch] != [(2, 3, 224, 224)] * 2 + [(2, 3, 98, 98)] * 2:
        raise ValueError("PAIR_COLLATE_VALIDATION_FAILED")
    result = {"status": "READY_FOR_TRAINING", "bindingSha256": run["bindingSha256"],
              "counts": run["counts"], "validatedViewTensors": views_checked,
              "gpuAvailability": "CUDA_AVAILABLE", "gpuName": gpu_name,
              "cpuBatchCollate": "VALID", "gpuWallSeconds": 0, "newModelCalls": 0, "clinicalStatus": "UNSCORABLE"}
    ss.write(root / "loader-validation.json", result, immutable=True)
    if run["schema"] == EXECUTION_SCHEMA:
        import aic_p1_crossfov_evaluate as evaluator
        ss.write(root / "evaluator-validation.json", evaluator.readiness(root, run), immutable=True)
    return result


def package(root, output):
    root, run, _ = load(root)
    if run.get("schema") == EXECUTION_SCHEMA:
        import aic_p1_crossfov_evaluate as evaluator
        return evaluator.package(root, output)
    ready = ss.read(root / "loader-validation.json")
    state = ss.read(root / "execution.json")
    if (ready.get("status") != "READY_FOR_TRAINING" or ready.get("bindingSha256") != run["bindingSha256"]
            or state.get("status") != "PREPARED_NOT_DISPATCHED" or (root / "dispatch.json").exists()):
        raise ValueError("UNDISPATCHED_VALIDATED_PREPARATION_REQUIRED")
    output = Path(output).resolve()
    if output.exists() or output.is_relative_to(root) or any(output.is_relative_to(Path(p)) for p in run["sourceSnapshots"]):
        raise ValueError("NEW_SEPARATE_PUBLIC_OUTPUT_REQUIRED")
    report = {"schema": SCHEMA + "-public", "runId": run["runId"], "bindingSha256": run["bindingSha256"],
              "sourceBindingSha256": run["sourceBindingSha256"], "sourceAuditBindingSha256": run["sourceAuditBindingSha256"],
              "status": "PREPARED_NOT_DISPATCHED", "loaderStatus": "READY_FOR_TRAINING", "counts": run["counts"],
              "protocol": PROTOCOL, "priorGpuSeconds": run["priorGpuSeconds"], "remainingGpuSeconds": run["remainingGpuSeconds"],
              "newModelCalls": 0, "gpuWallSeconds": 0, "technicalOnly": True,
              "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None, "independentValidation": False,
              "nearDuplicateStatus": "UNRESOLVED_TRAIN_PATIENT_QUARANTINED",
              "evaluationImplementation": "PENDING_NO_NEW_MODEL_METRICS",
              "blockers": ["NO_RAW_SOURCE_ADJUDICATION", "CROSS_SLICE_42_HOLDOUT_PAIRS_MISSING",
                           "NEW_CANDIDATE_NOT_TRAINED", "POST_TRAINING_MATCHED_EVALUATION_NOT_IMPLEMENTED",
                           "NO_UNEXPOSED_INDEPENDENT_COHORT", "PRETRAINING_MEMBERSHIP_UNKNOWN",
                           "NO_HUMAN_CLINICAL_RELEVANCE_REFERENCE"]}
    ss.write(output / "report.json", report, immutable=True)
    ss.write(output / "checksums.json", {"files": {"report.json": ss.file_sha(output / "report.json")}}, immutable=True)
    return verify_public(output)


def verify_public(root):
    root = Path(root)
    if ss.read(root / "report.json").get("schema") == "aic-p1-crossfov-execution-public-v1":
        import aic_p1_crossfov_evaluate as evaluator
        return evaluator.verify_public(root)
    if {p.name for p in root.iterdir()} != {"report.json", "checksums.json"}:
        raise ValueError("PUBLIC_FILE_SET_INVALID")
    report = ss.read(root / "report.json")
    keys = {"schema", "runId", "bindingSha256", "sourceBindingSha256", "sourceAuditBindingSha256", "status",
            "loaderStatus", "counts", "protocol", "priorGpuSeconds", "remainingGpuSeconds", "newModelCalls",
            "gpuWallSeconds", "technicalOnly", "clinicalStatus", "clinicalMetrics", "independentValidation",
            "nearDuplicateStatus", "evaluationImplementation", "blockers"}
    if (set(report) != keys or report["schema"] != SCHEMA + "-public" or report["protocol"] != PROTOCOL
            or report["status"] != "PREPARED_NOT_DISPATCHED" or report["loaderStatus"] != "READY_FOR_TRAINING"
            or report["technicalOnly"] is not True or report["clinicalStatus"] != "UNSCORABLE"
            or report["clinicalMetrics"] is not None or report["independentValidation"] is not False
            or report["nearDuplicateStatus"] != "UNRESOLVED_TRAIN_PATIENT_QUARANTINED"
            or report["evaluationImplementation"] != "PENDING_NO_NEW_MODEL_METRICS"
            or report["newModelCalls"] != 0 or report["gpuWallSeconds"] != 0
            or not re.fullmatch(r"aic-p1-selfsup-[a-z0-9-]{1,100}", report["runId"])):
        raise ValueError("PUBLIC_CONTRACT_INVALID")
    for k in ("bindingSha256", "sourceBindingSha256", "sourceAuditBindingSha256"):
        if not isinstance(report[k], str) or not re.fullmatch("[a-f0-9]{64}", report[k]):
            raise ValueError("PUBLIC_HASH_INVALID")
    if (set(report["counts"]) != {"trainingPatients", "trainingCases", "trainingPairs", "quarantinedPatients", "quarantinedCases", "holdoutCases", "queryCases"}
            or any(type(v) is not int or v < 1 for v in report["counts"].values())
            or report["counts"]["holdoutCases"] != PROTOCOL["evaluation"]["holdoutCases"]
            or report["counts"]["queryCases"] != 100):
        raise ValueError("PUBLIC_COUNTS_INVALID")
    if (any(type(report[k]) not in (float, int) or not math.isfinite(report[k]) or report[k] < 0
            for k in ("priorGpuSeconds", "remainingGpuSeconds"))
            or abs(report["priorGpuSeconds"] + report["remainingGpuSeconds"] - ss.TOTAL_GPU_SECONDS) > .01):
        raise ValueError("PUBLIC_BUDGET_INVALID")
    expected_blockers = {"NO_RAW_SOURCE_ADJUDICATION", "CROSS_SLICE_42_HOLDOUT_PAIRS_MISSING", "NEW_CANDIDATE_NOT_TRAINED",
                         "POST_TRAINING_MATCHED_EVALUATION_NOT_IMPLEMENTED", "NO_UNEXPOSED_INDEPENDENT_COHORT",
                         "PRETRAINING_MEMBERSHIP_UNKNOWN", "NO_HUMAN_CLINICAL_RELEVANCE_REFERENCE"}
    if not isinstance(report["blockers"], list) or set(report["blockers"]) != expected_blockers:
        raise ValueError("PUBLIC_BLOCKERS_INVALID")
    if ss.read(root / "checksums.json") != {"files": {"report.json": ss.file_sha(root / "report.json")}}:
        raise ValueError("PUBLIC_CHECKSUM_INVALID")
    return {"status": "VALID", "clinicalStatus": "UNSCORABLE"}


def train(root):
    root, run, _ = load(root)
    ready = ss.read(root / "loader-validation.json")
    if ready.get("status") != "READY_FOR_TRAINING" or ready.get("bindingSha256") != run["bindingSha256"]:
        raise ValueError("VALIDATED_PREPARATION_REQUIRED")
    if (root / "dispatch.json").exists():
        raise ValueError("DISPATCH_ALREADY_RECORDED_NO_SILENT_RETRY")
    import aic_p1_crossfov_evaluate as evaluator
    if (run.get("schema") != EXECUTION_SCHEMA or not (root / "evaluator-validation.json").is_file()):
        raise ValueError("BOUND_EVALUATOR_VALIDATION_REQUIRED")
    expected = evaluator.readiness(root, run)
    if ss.read(root / "evaluator-validation.json") != expected:
        raise ValueError("BOUND_EVALUATOR_VALIDATION_REQUIRED")
    resume = run.get("resumption")
    if resume:
        _validate_resume_candidate(root, run)
    if resume:
        if ss.read(root / "execution.json").get("status") != "RESUME_FROZEN_NOT_DISPATCHED":
            raise ValueError("FRESH_RESUME_RUN_REQUIRED")
        if (run["priorGpuSeconds"] + resume["maxTrainingSeconds"] + resume["evaluationReserveSeconds"]
                > ss.TOTAL_GPU_SECONDS):
            raise ValueError("CUMULATIVE_GPU_BUDGET_INSUFFICIENT")
        training_limit = resume["maxTrainingSeconds"]
    else:
        if run["priorGpuSeconds"] + PROTOCOL["trainingWallLimitSeconds"] + evaluator.PROTOCOL["maxWallSeconds"] > ss.TOTAL_GPU_SECONDS:
            raise ValueError("CUMULATIVE_GPU_BUDGET_INSUFFICIENT")
        training_limit = PROTOCOL["trainingWallLimitSeconds"]
    gpu = ss._check_gpu()
    dispatch = {"bindingSha256": run["bindingSha256"], "status": "DISPATCHED",
                "startedAt": dt.datetime.now(dt.timezone.utc).isoformat(), "gpu": gpu,
                "trainingWallLimitSeconds": training_limit, "actualModelCalls": None}
    if resume:
        dispatch.update(resumedFromRunId=resume["sourceRunId"],
                        sourceCheckpointSha256=resume["sourceCheckpointSha256"],
                        resumeStepStart=resume["sourceStep"])
    ss.write(root / "dispatch.json", dispatch, immutable=True)
    log = root / "training.log"
    try:
        with log.open("xb") as stream:
            os.chmod(log, 0o600)
            command = [sys.executable, str(TRAINER), "--root", str(root),
                       "--max-training-seconds", str(min(training_limit, PROTOCOL["trainingLoopLimitSeconds"]))]
            if resume:
                command.append("--resume")
            completed = subprocess.run(command, stdout=stream, stderr=subprocess.STDOUT,
                                       timeout=PROTOCOL["dispatchHardLimitSeconds"], check=False)
    except BaseException as error:
        ss.write(root / "dispatch-failure.json", {"status": "INTERRUPTED_UNKNOWN_STATE", "errorClass": type(error).__name__,
                 "actualModelCalls": None, "reservedGpuSeconds": training_limit, "clinicalStatus": "UNSCORABLE"}, immutable=True)
        raise
    return {"status": "SEE_TRAINING_REPORT" if completed.returncode == 0 else "FAILED",
            "exitCode": completed.returncode, "resumeStepStart": resume["sourceStep"] if resume else None,
            "clinicalStatus": "UNSCORABLE"}


def evaluate(root):
    import aic_p1_crossfov_evaluate as evaluator
    return evaluator.evaluate(root)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    command = sub.add_parser("prepare")
    for name in ("source-run", "robustness-run", "controls-run", "source-audit-run", "manifest", "root", "run-id"):
        command.add_argument("--" + name, required=True)
    command = sub.add_parser("freeze-execution")
    for name in ("preparation-run", "root", "run-id"):
        command.add_argument("--" + name, required=True)
    command = sub.add_parser("freeze-resume")
    for name in ("source-run", "root", "run-id", "checkpoint-sha256"):
        command.add_argument("--" + name, required=True)
    command = sub.add_parser("package")
    command.add_argument("--root", required=True)
    command.add_argument("--output", required=True)
    for name in ("validate", "train", "evaluate", "verify-public"):
        sub.add_parser(name).add_argument("--root", required=True)
    args = vars(parser.parse_args())
    name = args.pop("command")
    import json
    print(json.dumps(globals()[name.replace("-", "_")](**args), ensure_ascii=True))


if __name__ == "__main__":
    main()
