"""Frozen three-model, label-free evaluation of the quarantined cross-FOV candidate."""
from __future__ import annotations

import datetime as dt
import math
import os
from pathlib import Path
import re
import time

import numpy as np
from PIL import Image, ImageEnhance

import aic_p1_controls as controls
import aic_p1_robustness as rb
import aic_p1_selfsup as ss

MODELS = ("initialization", "v1", "crossfov_candidate")
VIEWS = ("reference", "mild", "context", "neighbor", "center", "center_mild", "offset", "offset_mild",
         "center_hard", "center_feather", "offset_hard", "offset_feather",
         "self_center_hard", "self_center_feather", "self_offset_hard", "self_offset_feather")
TASKS = {"same_image": ("reference", "mild"), "cross_fov": ("reference", "context"),
         "cross_slice": ("reference", "neighbor"), "center_to_full": ("reference", "center"),
         "offset_to_full": ("reference", "offset"), "center_stability": ("center", "center_mild"),
         "offset_stability": ("offset", "offset_mild")}
for _view in VIEWS[8:]:
    TASKS[_view] = ("reference", _view)
PROTOCOL = {
    "schema": "aic-p1-crossfov-evaluator-v1", "models": list(MODELS), "views": list(VIEWS),
    "tasks": {k: list(v) for k, v in TASKS.items()}, "galleryCount": 332, "embeddingDimension": 768,
    "resizeShortEdge": 256, "centerCrop": 224, "batchSize": 16,
    "normalizationMean": .5307, "normalizationStd": .2583,
    "mild": "EXISTING_ORIGINAL_MILD_FLIP_BRIGHTNESS_1.08_CONTRAST_0.94_BEFORE_RESIZE",
    "regionMild": "MASK_FIRST_THEN_BRIGHTNESS_1.08_CONTRAST_0.94_NO_FLIP",
    "mask": "EQUAL_64_SQUARE_CENTER_80_80_OFFSET_8_8_FILL_135",
    "swaps": "SOURCE_SQUARE_ON_FROZEN_DIFFERENT_PATIENT_DONOR_HARD_OR_GAUSSIAN_8",
    "selfSwap": "PIXEL_EXACT_SOURCE_AS_OWN_DONOR_ALL_FOUR_CONDITIONS",
    "primaryDirection": "QUERY_TO_GALLERY_ONLY", "quality": "PAIRED_VIEWS_NORMALIZED_VECTOR_STATISTICS",
    "missingNeighbor": "FULL_METRICS_NULL_DESCRIPTIVE_AVAILABLE_SUBSET_WITH_FULL_GALLERY",
    "invalidVectors": "FAIL_KEEP_FULL_DENOMINATOR", "bootstrapSeed": 42, "bootstrapIterations": 2000,
    "multiplicityAdjusted": False, "maxWallSeconds": 900, "selectionAllowed": False,
    "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "independentValidation": False,
}
QUALITY_KEYS = ("meanPositiveCosine", "positiveCosineQuantiles", "negativeCosineQuantiles", "meanNegativeCosine",
                "meanVectorNorm", "stdVectorNorm", "meanDimensionVariance", "minDimensionVariance",
                "maxDimensionVariance", "effectiveRank", "finiteEmbeddingRows", "embeddingDimension", "collapsed")


def validate_samples(data, manifest, split):
    samples, donors = data["samples"], data["donors"]
    by_case = {x["caseId"]: x for x in manifest}
    n = len(samples)
    if (n != len(manifest) or len(by_case) != n or len({x["caseId"] for x in samples}) != n
            or set(x["caseId"] for x in samples) != set(by_case)
            or len(donors) != n or set(donors) != set(range(n))):
        raise ValueError("EVALUATION_IDENTITY_OR_GALLERY_MISMATCH")
    held = set(split["holdoutPatients"])
    forbidden = set(split["trainingPatients"]) | set(split["queryPatients"]) | set(split["quarantinedPatients"])
    if held & forbidden or {x["subjectId"] for x in samples} != held:
        raise ValueError("EVALUATION_PATIENT_ISOLATION_FAILED")
    for index, item in enumerate(samples):
        row = by_case[item["caseId"]]
        images = row["images"]
        if (item["subjectId"] != row["subjectId"] or item["evidenceId"] != row["evidenceId"]
                or samples[donors[index]]["subjectId"] == item["subjectId"]):
            raise ValueError("EVALUATION_PATIENT_OR_DONOR_MISMATCH")
        matches = [x for x in images if x["tightPath"] == item["reference"]
                   and x["tightSHA256"] == item["referenceSha256"] and x["contextPath"] == item["context"]]
        if len(matches) != 1:
            raise ValueError("EVALUATION_REFERENCE_NOT_BOUND")
        reference = matches[0]
        for key, sha_key in (("tightPath", "tightSHA256"), ("contextPath", "contextSHA256")):
            if ss.file_sha(reference[key]) != reference[sha_key]:
                raise ValueError("EVALUATION_SOURCE_CHANGED")
        if item["neighbor"] is not None:
            neighbor = [x for x in images if x["tightPath"] == item["neighbor"] and x["slice"] != reference["slice"]]
            if len(neighbor) != 1 or ss.file_sha(neighbor[0]["tightPath"]) != neighbor[0]["tightSHA256"]:
                raise ValueError("EVALUATION_NEIGHBOR_NOT_BOUND")
    return samples, donors


def resized(path):
    with Image.open(path) as source:
        image = source.convert("RGB")
    return resize_image(image)


def resize_image(image):
    w, h = image.size
    size = (256, int(256 * h / w)) if w <= h else (int(256 * w / h), 256)
    image = image.resize(size, Image.Resampling.BILINEAR)
    left, top = round((image.width - 224) / 2), round((image.height - 224) / 2)
    return image.crop((left, top, left + 224, top + 224))


def view_image(samples, donors, index, view):
    import aic_p1_crossfov as cf
    item = samples[index]
    if view not in VIEWS:
        raise ValueError("UNKNOWN_EVALUATION_VIEW")
    if view == "neighbor" and item["neighbor"] is None:
        return None
    if view in {"context", "neighbor"}:
        return resized(item[view])
    if view == "mild":
        with Image.open(item["reference"]) as source:
            return resize_image(rb.augmented(source.convert("RGB"), "original_mild", item["referenceSha256"]))
    image = resized(item["reference"])
    if view == "reference":
        return image
    parts = view.split("_")
    region = parts[1] if parts[0] == "self" else parts[0]
    if len(parts) == 1 or parts[-1] == "mild":
        result = cf.matched_region(image, region)
        if parts[-1] == "mild":
            result = ImageEnhance.Contrast(ImageEnhance.Brightness(result).enhance(1.08)).enhance(.94)
        return result
    donor = image if parts[0] == "self" else resized(samples[donors[index]]["reference"])
    result = cf.matched_region(image, region, donor, parts[-1] == "feather")
    if parts[0] == "self" and not np.array_equal(np.asarray(result), np.asarray(image)):
        raise ValueError("SELF_SWAP_NOT_PIXEL_EXACT")
    return result


def valid_vectors(array, rows, dimension=768):
    if (array.shape != (rows, dimension) or not np.isfinite(array).all()
            or (np.linalg.norm(array, axis=1) <= 1e-12).any()):
        raise ValueError("INVALID_CUDA_OUTPUT_FULL_DENOMINATOR_RETAINED")


def summarize(vectors, samples, donors):
    n, targets = len(samples), np.arange(len(samples))
    if set(vectors) != set(VIEWS):
        raise ValueError("EVALUATION_VIEW_SET_MISMATCH")
    missing = np.array([x["neighbor"] is None for x in samples])
    for view, array in vectors.items():
        if view == "neighbor":
            if array.shape != vectors["reference"].shape or not np.isnan(array[missing]).all():
                raise ValueError("MISSING_NEIGHBOR_MUST_REMAIN_MISSING")
            valid_vectors(array[~missing], (~missing).sum(), vectors["reference"].shape[1])
        else:
            valid_vectors(array, n, vectors["reference"].shape[1])
    tasks, ranks = {}, {}
    for name, (g, q) in TASKS.items():
        result, valid, ranking = controls.task_result(vectors[g], vectors[q], targets, n)
        result["direction"] = "QUERY_TO_GALLERY_ONLY"
        if valid.sum() >= 2:
            quality = ss._technical_metrics(vectors[g][valid], vectors[q][valid])
            result["representationQuality"] = {k: quality[k] for k in QUALITY_KEYS}
            result["qualityPairCount"] = int(valid.sum())
        else:
            result["representationQuality"], result["qualityPairCount"] = None, int(valid.sum())
        if name in {"center_hard", "center_feather", "offset_hard", "offset_feather"}:
            other = controls.ranks_for(vectors["reference"], vectors[q], donors)
            result["differentPatientDonorTop1"] = float(np.mean(other <= 1))
            result["sourceSquareTop1"] = result["metrics"]["top1"]
        tasks[name], ranks[name] = result, ranking
    return {"caseCount": n, "patientCount": len({x["subjectId"] for x in samples}),
            "neighborAvailable": int((~missing).sum()), "tasks": tasks}, ranks


def compare(results, ranks, samples):
    if set(results) != set(MODELS) or set(ranks) != set(MODELS):
        raise ValueError("THREE_MATCHED_MODELS_REQUIRED")
    subjects = [x["subjectId"] for x in samples]
    out = {}
    for first, second in (("initialization", "v1"), ("initialization", "crossfov_candidate"), ("v1", "crossfov_candidate")):
        tasks = {}
        for task in TASKS:
            a, b = results[first]["tasks"][task], results[second]["tasks"][task]
            if a["denominator"] != len(subjects) or b["denominator"] != len(subjects) or a["galleryCount"] != b["galleryCount"]:
                raise ValueError("PAIRED_EVALUATION_DENOMINATOR_MISMATCH")
            quality = rb.contraction(a["representationQuality"], b["representationQuality"]) if a["representationQuality"] and b["representationQuality"] else None
            delta = rb.paired_bootstrap(ranks[first][task][:, None], ranks[second][task][:, None], subjects) if a["metrics"] is not None and b["metrics"] is not None else None
            tasks[task] = {"top1Comparison": delta, "contraction": quality,
                           "qualityScope": "AVAILABLE_PAIRS_ONLY" if a["metrics"] is None else "FULL_DENOMINATOR"}
        out[second + "_vs_" + first] = tasks
    return out


def original_source(run):
    roots = [Path(p) for p in run["sourceSnapshots"] if ss.read(Path(p) / "run.json").get("bindingSha256") == run["sourceBindingSha256"]]
    if len(roots) != 1:
        raise ValueError("ORIGINAL_TRAINING_SOURCE_NOT_UNIQUE")
    return rb._source(roots[0])


def readiness(root, run):
    if run.get("evaluationProtocol") != PROTOCOL:
        raise ValueError("FROZEN_EVALUATOR_PROTOCOL_REQUIRED")
    data = ss.read(root / "holdout-samples-private.json")
    samples, donors = validate_samples(data, ss.read(root / "holdout-manifest.json"), ss.read(root / "split-private.json"))
    if len(samples) != PROTOCOL["galleryCount"]:
        raise ValueError("FULL_332_GALLERY_REQUIRED")
    for view in VIEWS:
        image = view_image(samples, donors, 0, view)
        if image is not None and image.size != (224, 224):
            raise ValueError("EVALUATOR_VIEW_INVALID")
    original_source(run)
    return {"status": "READY_FOR_MATCHED_EVALUATION", "bindingSha256": run["bindingSha256"],
            "evaluatorSha256": ss.file_sha(__file__), "evaluationProtocolSha256": ss.digest(PROTOCOL),
            "modelCount": 3, "galleryCount": len(samples), "newModelCalls": 0}


def check_checkpoint(path, expected_state_sha, binding, is_candidate=False):
    import torch
    if ss.file_sha(path) != expected_state_sha:
        raise ValueError("CHECKPOINT_CHANGED")
    state = torch.load(path, map_location="cpu", weights_only=False)
    report = state["report"]
    if report.get("trainingComplete") is not True:
        raise ValueError("CHECKPOINT_TRAINING_INCOMPLETE")
    if is_candidate:
        if (report.get("bindingSha256") != binding["bindingSha256"] or report.get("pairsSha256") != binding["frozenFiles"]["pairs-private.json"]
                or report.get("steps") != binding["protocol"]["optimizerSteps"] or report.get("initializationSha256") != binding["initWeightSha256"]):
            raise ValueError("CANDIDATE_CHECKPOINT_BINDING_INVALID")
    elif (report.get("runBindingSha256") != binding["bindingSha256"] or report.get("manifestSHA256") != binding["trainManifestSha256"]
          or report.get("sourceSplitSha256") != binding["splitSha256"]):
        raise ValueError("V1_CHECKPOINT_BINDING_INVALID")
    del state


def evaluate(root):
    import aic_p1_crossfov as cf
    root, run, _ = cf.load(root)
    if (root / "evaluation.json").exists():
        return ss.read(root / "evaluation.json")
    if (root / "evaluation-dispatch.json").exists():
        raise ValueError("EVALUATION_DISPATCH_EXISTS_NO_SILENT_RETRY")
    ready = readiness(root, run)
    training = ss.read(root / "execution.json")
    report = ss.read(root / "candidate/training-report.json")
    if (training.get("status") != "TRAINED_PENDING_EVALUATION" or training.get("bindingSha256") != run["bindingSha256"]
            or training.get("trainingReportSha256") != ss.file_sha(root / "candidate/training-report.json")
            or report.get("studentBackboneSHA256") != ss.file_sha(root / "candidate/backbone/model.safetensors")):
        raise ValueError("COMPLETE_BOUND_CANDIDATE_REQUIRED")
    source, original, old_state = original_source(run)
    check_checkpoint(source / "candidate/training-state.pt", old_state["checkpointSha256"], original)
    check_checkpoint(root / "candidate/training-state.pt", training["checkpointSha256"], run, True)
    import torch
    from transformers import AutoModel
    ss._check_gpu()
    torch.set_num_threads(2)
    budget = min(PROTOCOL["maxWallSeconds"], ss.TOTAL_GPU_SECONDS - training["cumulativeGpuSeconds"])
    if budget <= 0:
        raise ValueError("CUMULATIVE_GPU_BUDGET_EXHAUSTED")
    ss.write(root / "evaluation-dispatch.json", {**ready, "status": "DISPATCHED", "startedAt": dt.datetime.now(dt.timezone.utc).isoformat(),
             "maxWallSeconds": budget, "newModelImages": None}, immutable=True)
    start, images_done, batches_done = time.monotonic(), 0, 0
    frozen = ss.read(root / "holdout-samples-private.json")
    samples, donors = frozen["samples"], frozen["donors"]
    results, ranks, weights = {}, {}, {}
    try:
        for name, folder in (("initialization", Path(run["initModelDirectory"])), ("v1", source / "candidate/backbone"), ("crossfov_candidate", root / "candidate/backbone")):
            weights[name] = ss.file_sha(folder / "model.safetensors")
            torch.manual_seed(42)
            model = AutoModel.from_pretrained(folder, local_files_only=True).cuda().eval()
            vectors = {}
            for view in VIEWS:
                array = np.full((len(samples), 768), np.nan, np.float32)
                for offset in range(0, len(samples), 16):
                    if time.monotonic() - start >= budget:
                        raise TimeoutError("CUMULATIVE_GPU_EVALUATION_BUDGET_EXHAUSTED")
                    inputs = [(i, view_image(samples, donors, i, view)) for i in range(offset, min(offset + 16, len(samples)))]
                    inputs = [(i, image) for i, image in inputs if image is not None]
                    if not inputs:
                        continue
                    pixels = np.stack([(np.asarray(image, dtype=np.float32).transpose(2, 0, 1) / 255 - .5307) / .2583 for _, image in inputs])
                    with torch.inference_mode(), torch.autocast("cuda", dtype=torch.bfloat16):
                        values = model(pixel_values=torch.from_numpy(pixels).cuda()).last_hidden_state[:, 0].float().cpu().numpy()
                    images_done += len(inputs)
                    batches_done += 1
                    valid_vectors(values, len(inputs))
                    array[[i for i, _ in inputs]] = values
                vectors[view] = array
                print(f"CROSSFOV_EVAL_PROGRESS {name} {view} {time.monotonic() - start:.2f}", flush=True)
            saved = root / "private-embeddings" / (name + ".npz")
            saved.parent.mkdir(mode=0o700, exist_ok=True)
            np.savez_compressed(saved, **vectors)
            saved.chmod(0o600)
            results[name], ranks[name] = summarize(vectors, samples, donors)
            del model, vectors
            torch.cuda.empty_cache()
        comparisons = compare(results, ranks, samples)
        ss.write(root / "ranks-private.json", {name: {task: ranking.tolist() for task, ranking in rows.items()} for name, rows in ranks.items()}, immutable=True)
        cf.load(root)
        elapsed = round(time.monotonic() - start, 2)
        if elapsed > budget:
            raise TimeoutError("EVALUATION_TOTAL_WALL_BUDGET_EXHAUSTED")
        collapsed = any(t["representationQuality"] and t["representationQuality"]["collapsed"] for t in results["crossfov_candidate"]["tasks"].values())
        warning = any(t["contraction"] and t["contraction"]["partialContractionWarning"] for c in comparisons.values() for t in c.values())
        result = {"status": "COMPLETE_WITH_COVERAGE_LIMITATIONS", "bindingSha256": run["bindingSha256"], "results": results,
                  "comparisons": comparisons, "weightsSha256": weights, "sourceUnchanged": True,
                  "candidateStatus": "REJECTED_COLLAPSED" if collapsed else "TECHNICAL_ONLY_CONTRACTION_WARNING" if warning else "TECHNICAL_ONLY",
                  "gpuWallSeconds": elapsed, "trainingGpuSeconds": training["gpuWallSeconds"], "priorGpuSeconds": run["priorGpuSeconds"],
                  "cumulativeGpuSeconds": round(training["cumulativeGpuSeconds"] + elapsed, 2), "newModelImages": images_done,
                  "modelForwardBatches": batches_done, "device": "cuda", "executionMode": "REAL_GPU_INFERENCE",
                  "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None}
        ss.write(root / "evaluation.json", result, immutable=True)
        return {k: result[k] for k in ("status", "candidateStatus", "gpuWallSeconds", "cumulativeGpuSeconds", "newModelImages")}
    except BaseException as error:
        ss.write(root / "evaluation-failure.json", {"status": "FAILED", "errorClass": type(error).__name__, "newModelImages": None,
                 "completedModelImages": images_done, "completedForwardBatches": batches_done, "denominator": len(samples),
                 "gpuWallSeconds": round(time.monotonic() - start, 2), "metrics": None, "clinicalStatus": "UNSCORABLE"}, immutable=True)
        raise


def package(root, output):
    import aic_p1_crossfov as cf
    root, run, _ = cf.load(root)
    output = Path(output).resolve()
    if output.exists() or output.is_relative_to(root) or any(output.is_relative_to(Path(p)) for p in run["sourceSnapshots"]):
        raise ValueError("NEW_SEPARATE_PUBLIC_OUTPUT_REQUIRED")
    state = ss.read(root / "execution.json")
    evaluation = ss.read(root / "evaluation.json") if (root / "evaluation.json").exists() else None
    failure = ss.read(root / "evaluation-failure.json") if (root / "evaluation-failure.json").exists() else None
    resume = run.get("resumption")
    public_resume = ({k: resume[k] for k in ("sourceRunId", "sourceBindingSha256", "sourceExecutionSha256",
                     "sourceTrainingReportSha256", "sourceCheckpointSha256", "sourceStep", "targetStep",
                     "addedSteps", "cumulativeGpuSecondsBeforeResume", "remainingGpuSecondsBeforeResume",
                     "maxTrainingSeconds", "evaluationReserveSeconds", "trainingStateContinuity",
                     "dataOrderContinuity", "budgetPolicy")} if resume else None)
    report = {"schema": "aic-p1-crossfov-execution-public-v1", "runId": run["runId"], "bindingSha256": run["bindingSha256"],
              "preparationBindingSha256": run["preparationBindingSha256"], "sourceBindingSha256": run["sourceBindingSha256"],
              "resumption": public_resume,
              "protocol": run["protocol"], "evaluationProtocol": PROTOCOL, "counts": run["counts"],
              "training": {k: state.get(k) for k in ("status", "trainingStatus", "steps", "gpuWallSeconds", "newModelCalls", "modelCallUnit", "checkpointSha256", "resumedFromRunId", "resumeStepStart")},
              "evaluation": evaluation, "failure": failure, "priorGpuSeconds": run["priorGpuSeconds"],
              "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None, "independentValidation": False,
              "modelSelectionAllowed": False, "containsRawPatientData": False, "containsRawMedia": False, "containsVectors": False,
              "limitations": ["EXPOSED_HOLDOUT_EXPLORATORY_ONLY", "UNRESOLVED_NEAR_PAIR_TRAIN_PATIENT_QUARANTINED_NEW_CANDIDATE_ONLY",
                              "DATA_OBJECTIVE_AND_AUGMENTATION_CHANGED_NO_SINGLE_FACTOR_CAUSAL_CLAIM", "PRETRAINING_MEMBERSHIP_UNKNOWN",
                              "42_MISSING_CROSS_SLICE_INPUTS_FULL_METRICS_NULL", "REGION_SQUARES_NOT_LESION_ANNOTATIONS",
                              "ARTIFICIAL_SWAPS_MAY_INTRODUCE_DISTRIBUTION_SHIFT", "NO_MULTIPLICITY_CORRECTION", "NO_HUMAN_CLINICAL_RELEVANCE_REFERENCE"]}
    validate_public(report)
    ss.write(output / "report.json", report, immutable=True)
    ss.write(output / "checksums.json", {"files": {"report.json": ss.file_sha(output / "report.json")}}, immutable=True)
    return verify_public(output)


def validate_public(value):
    rb.validate_public(value)
    if isinstance(value, dict):
        forbidden = {"samples", "donors", "ranks", "vectors", "reference", "neighbor", "sourceRoot", "patientMapping", "rawLog"}
        if set(value) & forbidden:
            raise ValueError("PRIVATE_EVALUATION_FIELD_IN_PUBLIC")
        for child in value.values():
            validate_public(child)
    elif isinstance(value, list):
        for child in value:
            validate_public(child)


def verify_public(root):
    root = Path(root)
    if {x.name for x in root.iterdir()} != {"report.json", "checksums.json"}:
        raise ValueError("UNEXPECTED_PUBLIC_FILES")
    report = ss.read(root / "report.json")
    validate_public(report)
    if (report.get("schema") != "aic-p1-crossfov-execution-public-v1" or report.get("technicalOnly") is not True
            or report.get("clinicalStatus") != "UNSCORABLE" or report.get("clinicalMetrics") is not None
            or report.get("independentValidation") is not False or report.get("modelSelectionAllowed") is not False
            or report.get("evaluationProtocol") != PROTOCOL or report.get("protocol") is None
            or not re.fullmatch(r"aic-p1-selfsup-[a-z0-9-]{1,100}", report.get("runId", ""))):
        raise ValueError("PUBLIC_CONTRACT_INVALID")
    resume = report.get("resumption")
    if resume is not None:
        expected_resume_keys = {"sourceRunId", "sourceBindingSha256", "sourceExecutionSha256", "sourceTrainingReportSha256",
                                "sourceCheckpointSha256", "sourceStep", "targetStep", "addedSteps",
                                "cumulativeGpuSecondsBeforeResume", "remainingGpuSecondsBeforeResume", "maxTrainingSeconds",
                                "evaluationReserveSeconds", "trainingStateContinuity", "dataOrderContinuity", "budgetPolicy"}
        if (not isinstance(resume, dict) or set(resume) != expected_resume_keys
                or not re.fullmatch(r"aic-p1-selfsup-[a-z0-9-]{1,100}", resume["sourceRunId"])
                or any(not re.fullmatch(r"[a-f0-9]{64}", resume[k]) for k in
                       ("sourceBindingSha256", "sourceExecutionSha256", "sourceTrainingReportSha256", "sourceCheckpointSha256"))
                or any(type(resume[k]) is not int or resume[k] < 0 for k in
                       ("sourceStep", "targetStep", "addedSteps", "maxTrainingSeconds", "evaluationReserveSeconds"))
                or any(type(resume[k]) not in (int, float) or not math.isfinite(resume[k]) or resume[k] < 0 for k in
                       ("cumulativeGpuSecondsBeforeResume", "remainingGpuSecondsBeforeResume"))
                or resume["sourceStep"] + resume["addedSteps"] != resume["targetStep"]
                or resume["trainingStateContinuity"] != "MODEL_EMA_OPTIMIZER_CENTER_GLOBAL_RNG_RESTORED"
                or resume["dataOrderContinuity"] != "NOT_BITWISE_IDENTICAL_DATALOADER_GENERATOR_NOT_SAVED"
                or resume["budgetPolicy"] != "CUMULATIVE_ORIGINAL_FOUR_HOURS_NO_RESET"
                or not isinstance(report.get("training"), dict)
                or report["training"].get("resumedFromRunId") != resume["sourceRunId"]
                or report["training"].get("resumeStepStart") != resume["sourceStep"]):
            raise ValueError("PUBLIC_RESUMPTION_BINDING_INVALID")
    evaluation = report.get("evaluation")
    if evaluation is not None:
        if set(evaluation["results"]) != set(MODELS) or evaluation["bindingSha256"] != report["bindingSha256"]:
            raise ValueError("PUBLIC_MODEL_BINDING_INVALID")
        for model in evaluation["results"].values():
            if model["caseCount"] != 332 or set(model["tasks"]) != set(TASKS):
                raise ValueError("PUBLIC_DENOMINATOR_INVALID")
            for name, task in model["tasks"].items():
                if (task["denominator"] != 332 or task["galleryCount"] != 332
                        or task["availablePairs"] + task["missingPairs"] != 332
                        or task["missingPairs"] and task["metrics"] is not None
                        or name != "cross_slice" and task["missingPairs"]):
                    raise ValueError("PUBLIC_DENOMINATOR_INVALID")
    if ss.read(root / "checksums.json") != {"files": {"report.json": ss.file_sha(root / "report.json")}}:
        raise ValueError("PUBLIC_CHECKSUM_INVALID")
    return {"status": "VALID", "clinicalStatus": "UNSCORABLE"}
