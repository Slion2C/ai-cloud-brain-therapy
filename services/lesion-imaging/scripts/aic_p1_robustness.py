"""Bound, exploratory robustness checks for the existing CT self-supervised run."""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import math
import os
from pathlib import Path
import time

import numpy as np

import aic_p1_selfsup as ss

SCHEMA = "aic-p1-selfsup-robustness-v1"
VIEWS = ("reference", "original_mild", "crop85", "brightness_contrast", "noise8", "blur1_2", "combined")
PROTOCOL = {
    "seed": 42, "views": list(VIEWS), "resizeShortEdge": 256, "centerCrop": 224,
    "cropFraction": 0.85, "brightness": 0.80, "contrast": 1.20,
    "noiseSigmaPixels": 8.0, "blurRadius": 1.2,
    "combined": {"cropFraction": 0.90, "brightness": 0.90, "noiseSigmaPixels": 6.0},
    "nearDuplicate": {"dhashBits": 64, "maxHamming": 2, "thumbnailSize": 32, "maxPixelRmse": 0.04},
    "maxGpuSeconds": 900, "bootstrapIterations": 2000,
    "contractionRankRatioWarning": 0.60, "contractionNegativeCosineIncreaseWarning": 0.05,
    "interpretation": "POST_HOC_EXPLORATORY_TECHNICAL_ONLY",
}
ENTRY = Path(__file__).resolve().parents[3] / "scripts/run_aic_p1_robustness.py"


def tool_hashes():
    return {"entrypoint": ss.file_sha(ENTRY), "runner": ss.file_sha(__file__),
            "metrics": ss.file_sha(ss.__file__)}


def _source(source):
    source = Path(source).resolve(strict=True)
    run = ss.read(source / "run.json")
    if (run.get("schema") != ss.SCHEMA
            or ss.digest({k: v for k, v in run.items() if k != "bindingSha256"}) != run.get("bindingSha256")):
        raise ValueError("SOURCE_BINDING_INVALID")
    for name, key in (("train-manifest.json", "trainManifestSha256"),
                      ("holdout-manifest.json", "holdoutManifestSha256"), ("split-private.json", "splitSha256")):
        if ss.file_sha(source / name) != run.get(key):
            raise ValueError("SOURCE_MANIFEST_OR_SPLIT_CHANGED")
    state = ss.read(source / "execution.json")
    report = ss.read(source / "candidate/training-report.json")
    if (state.get("trainingStatus") != "SUCCEEDED" or state.get("evaluationStatus") != "COMPLETE"
            or report.get("runBindingSha256") != run["bindingSha256"]
            or report.get("sourceSplitSha256") != run["splitSha256"]
            or report.get("trainingComplete") is not True
            or report.get("studentBackboneSHA256") != ss.file_sha(source / "candidate/backbone/model.safetensors")
            or ss.file_sha(Path(run["initModelDirectory"]) / "model.safetensors") != run["initModelSha256"]
            or ss.file_sha(Path(run["initModelDirectory"]) / "config.json") != run["modelConfigSha256"]):
        raise ValueError("SOURCE_COMPLETION_OR_MODEL_CHANGED")
    ss._parent(run["parentRoot"])
    parent = ss.read(Path(run["parentRoot"]) / "run.json")
    if parent["bindingSha256"] != run["parentBindingSha256"]:
        raise ValueError("PARENT_BINDING_CHANGED")
    return source, run, state


def snapshot(source):
    return {str(p.relative_to(source)): ss.file_sha(p) for p in sorted(source.rglob("*")) if p.is_file()}


def check_seal(before, seal, source):
    for name, entry in seal["files"].items():
        expected = entry.get("sha256") if isinstance(entry, dict) else entry
        path = source / name
        if (not path.resolve().is_relative_to(source.resolve()) or before.get(name) != expected
                or isinstance(entry, dict) and entry.get("bytes") != path.stat().st_size):
            raise ValueError("SOURCE_SEAL_CHANGED")


def freeze(source_run, root, run_id):
    source, run, state = _source(source_run)
    root = Path(root).resolve()
    if root.exists() or root.is_relative_to(source) or source.is_relative_to(root):
        raise ValueError("NEW_SEPARATE_PRIVATE_RUN_REQUIRED")
    before = snapshot(source)
    seal = ss.read(source / "PRIVATE-SHA256.json")
    if seal.get("bindingSha256") != run["bindingSha256"] or not seal.get("files"):
        raise ValueError("SOURCE_SEAL_INVALID")
    check_seal(before, seal, source)
    budget_used = state.get("gpuWallSeconds")
    if not isinstance(budget_used, (int, float)) or not math.isfinite(budget_used) or budget_used < 0:
        raise ValueError("SOURCE_GPU_BUDGET_UNKNOWN")
    binding = {"schema": SCHEMA, "runId": run_id, "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
               "sourceRun": str(source), "sourceRunId": run["runId"], "sourceBindingSha256": run["bindingSha256"],
               "parentBindingSha256": run["parentBindingSha256"], "cohortSha256": run["cohortSha256"],
               "gallerySha256": run["gallerySha256"], "candidatePoolSha256": run["candidatePoolSha256"],
               "sourceSnapshotSha256": ss.digest(before), "sourceGpuSeconds": budget_used,
               "candidateModelSha256": ss.file_sha(source / "candidate/backbone/model.safetensors"),
               "initializationSha256": run["initModelSha256"], "sourceSplitSha256": run["splitSha256"],
               "protocol": PROTOCOL, "tools": tool_hashes(), "technicalOnly": True,
               "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
               "independentValidation": False, "modelSelectionAllowed": False}
    binding["bindingSha256"] = ss.digest(binding)
    ss.write(root / "source-before-private.json", before, immutable=True)
    ss.write(root / "run.json", binding, immutable=True)
    return {"status": "FROZEN", "bindingSha256": binding["bindingSha256"]}


def load(root):
    root = Path(root).resolve(strict=True)
    binding = ss.read(root / "run.json")
    if (binding.get("schema") != SCHEMA or binding.get("protocol") != PROTOCOL
            or binding.get("tools") != tool_hashes()
            or ss.digest({k: v for k, v in binding.items() if k != "bindingSha256"}) != binding.get("bindingSha256")):
        raise ValueError("ROBUSTNESS_BINDING_OR_TOOL_CHANGED")
    source, run, state = _source(binding["sourceRun"])
    before = ss.read(root / "source-before-private.json")
    if (binding["sourceBindingSha256"] != run["bindingSha256"]
            or ss.digest(before) != binding["sourceSnapshotSha256"]):
        raise ValueError("SOURCE_BINDING_CHANGED")
    return root, binding, source, run


def _all_images(rows, partition, source_root):
    records = []
    seen = set()
    for row in rows:
        if set(row) != {"caseId", "subjectId", "evidenceId", "partition", "images"} or row["partition"] != "gallery":
            raise ValueError("UNEXPECTED_MANIFEST_FIELDS")
        for image in row["images"]:
            if set(image) != {"slice", "tightPath", "tightSHA256", "contextPath", "contextSHA256"}:
                raise ValueError("UNEXPECTED_IMAGE_FIELDS")
            for scale in ("tight", "context"):
                path = Path(image[scale + "Path"])
                if path.is_symlink() or not path.resolve(strict=True).is_relative_to(source_root):
                    raise ValueError("IMAGE_OUTSIDE_SOURCE_ROOT")
                sha = image[scale + "SHA256"]
                if ss.file_sha(path) != sha:
                    raise ValueError("IMAGE_HASH_CHANGED")
                key = (str(path), row["caseId"])
                if key in seen:
                    raise ValueError("DUPLICATE_MANIFEST_IMAGE")
                seen.add(key)
                records.append({"path": str(path), "sha256": sha, "caseId": row["caseId"],
                                "subjectId": row["subjectId"], "partition": partition, "scale": scale})
    return records


def fingerprint(path):
    from PIL import Image
    with Image.open(path) as image:
        gray = image.convert("L")
        pixels = np.asarray(gray, dtype=np.uint8)
        pixel_sha = hashlib.sha256(str(pixels.shape).encode() + pixels.tobytes()).hexdigest()
        small = np.asarray(gray.resize((9, 8), Image.Resampling.BILINEAR))
        bits = np.packbits((small[:, 1:] > small[:, :-1]).reshape(-1))
        thumb = np.asarray(gray.resize((32, 32), Image.Resampling.BILINEAR), dtype=np.float32) / 255.0
    return pixel_sha, bits, thumb


def _near_pairs(train, holdout, fingerprints):
    # A perceptual match is a screening flag, not an adjudicated duplicate.
    train_bits = np.stack([fingerprints[x["path"]][1] for x in train])
    lut = np.asarray([i.bit_count() for i in range(256)], dtype=np.uint8)
    matches = []
    for right in holdout:
        right_fp = fingerprints[right["path"]]
        distances = lut[np.bitwise_xor(train_bits, right_fp[1])].sum(axis=1)
        for index in np.flatnonzero(distances <= PROTOCOL["nearDuplicate"]["maxHamming"]):
            left = train[int(index)]
            rmse = float(np.sqrt(np.mean((fingerprints[left["path"]][2] - right_fp[2]) ** 2)))
            if rmse <= PROTOCOL["nearDuplicate"]["maxPixelRmse"]:
                matches.append({"train": left, "holdout": right, "hamming": int(distances[index]), "pixelRmse": rmse})
    return matches


def training_curve(source):
    entries = []
    for line in (source / "training.log").read_text(errors="replace").splitlines():
        try:
            row = json.loads(line)
        except (ValueError, TypeError):
            continue
        if isinstance(row, dict) and "step" in row and "loss" in row:
            entries.append({k: row[k] for k in ("step", "loss", "meanLoss", "elapsedSeconds") if k in row})
    report = ss.read(source / "candidate/training-report.json")
    losses = np.array([x["loss"] for x in entries], dtype=float)
    if len(losses) == 0 or not np.isfinite(losses).all():
        raise ValueError("TRAINING_CURVE_MISSING_OR_NONFINITE")
    return {"loggedPoints": len(entries), "steps": report["steps"], "firstLoss": report["lossFirst"],
            "lastLoss": report["lossLast"], "first20LoggedMean": float(losses[:20].mean()),
            "last20LoggedMean": float(losses[-20:].mean()), "maximumLoggedLoss": float(losses.max()),
            "sampledCurve": entries[::max(1, len(entries) // 30)] + [entries[-1]],
            "interpretation": "LOSS_DECREASE_ALONE_DOES_NOT_ESTABLISH_REPRESENTATION_QUALITY"}


def audit(root):
    root, binding, source, run = load(root)
    if (root / "audit.json").exists():
        return ss.read(root / "audit.json")
    train = ss.read(source / "train-manifest.json")
    holdout = ss.read(source / "holdout-manifest.json")
    train_patients = {x["subjectId"] for x in train}
    holdout_patients = {x["subjectId"] for x in holdout}
    split = ss.read(source / "split-private.json")
    cohort = ss.read(Path(run["parentRoot"]) / "cohort.json")
    queries = {x["subjectId"] for x in cohort["queries"]}
    gallery = {x["caseId"]: x for x in cohort["gallery"]}
    if (train_patients & holdout_patients or (train_patients | holdout_patients) & queries
            or train_patients != set(split["trainingPatients"]) or holdout_patients != set(split["holdoutPatients"])
            or len({x["caseId"] for x in train + holdout}) != len(train + holdout)
            or {x["caseId"] for x in train + holdout} != set(gallery)):
        raise ValueError("PATIENT_OR_CASE_SPLIT_OVERLAP_OR_CHANGED")
    for row in train + holdout:
        ref = gallery[row["caseId"]]
        if (ref.get("authorized") is not True or ref.get("revoked") is not False
                or ref.get("subjectId") != row["subjectId"] or ref.get("evidenceId") != row["evidenceId"]):
            raise ValueError("AUTHORIZATION_OR_IDENTITY_INVALID")
    source_root = Path(run["sourceRoot"]).resolve(strict=True)
    a = _all_images(train, "train", source_root)
    b = _all_images(holdout, "holdout", source_root)
    fingerprints = {x["path"]: fingerprint(x["path"]) for x in a + b}
    file_overlap = {x["sha256"] for x in a} & {x["sha256"] for x in b}
    pixel_overlap = {fingerprints[x["path"]][0] for x in a} & {fingerprints[x["path"]][0] for x in b}
    near = _near_pairs(a, b, fingerprints)
    ss.write(root / "near-duplicates-private.json", near, immutable=True)
    ss.write(root / "fingerprints-private.json", {k: {"pixelSha256": v[0], "dhash": v[1].tobytes().hex()}
                                                 for k, v in fingerprints.items()}, immutable=True)
    flags = []
    if file_overlap or pixel_overlap:
        flags.append("EXACT_CROSS_SPLIT_DUPLICATES")
    if near:
        flags.append("NEAR_DUPLICATES_REQUIRE_REVIEW")
    result = {"status": "FLAGGED" if flags else "NO_OVERLAP_DETECTED", "flags": flags,
              "trainCases": len(train), "holdoutCases": len(holdout), "trainPatients": len(train_patients),
              "holdoutPatients": len(holdout_patients), "excludedQueryPatients": len(queries),
              "trainCropCount": len(a), "holdoutCropCount": len(b), "patientOverlapCount": 0,
              "exactFileOverlapCount": len(file_overlap), "exactPixelOverlapCount": len(pixel_overlap),
              "nearDuplicatePairCount": len(near),
              "affectedHoldoutCases": len({p["holdout"]["caseId"] for p in near}),
              "authorizationScope": "FROZEN_PARENT_SNAPSHOT_ONLY", "queryImageOverlapAudit": "UNAVAILABLE_NO_QUERY_IMAGE_MANIFEST",
              "trainingMembership": "UNKNOWN", "independentValidation": False,
              "bindingSha256": binding["bindingSha256"], "trainingCurve": training_curve(source)}
    ss.write(root / "audit.json", result, immutable=True)
    return result


def augmented(image, view, image_sha):
    from PIL import Image, ImageEnhance, ImageFilter
    image = image.convert("RGB")
    if view == "reference":
        return image
    if view == "original_mild":
        return ImageEnhance.Contrast(ImageEnhance.Brightness(image.transpose(Image.Transpose.FLIP_LEFT_RIGHT)).enhance(1.08)).enhance(0.94)
    if view in {"crop85", "combined"}:
        fraction = 0.85 if view == "crop85" else 0.90
        width, height = image.size
        crop_width, crop_height = max(1, round(width * fraction)), max(1, round(height * fraction))
        left, top = (width - crop_width) // 2, (height - crop_height) // 2
        image = image.crop((left, top, left + crop_width, top + crop_height)).resize((width, height), Image.Resampling.BILINEAR)
    if view == "brightness_contrast":
        image = ImageEnhance.Contrast(ImageEnhance.Brightness(image).enhance(0.80)).enhance(1.20)
    if view == "combined":
        image = ImageEnhance.Brightness(image).enhance(0.90)
    if view in {"noise8", "combined"}:
        seed = int(hashlib.sha256(("42:" + view + ":" + image_sha).encode()).hexdigest()[:16], 16)
        values = np.array(image, dtype=np.float32)
        noise = np.random.default_rng(seed).normal(0, 8.0 if view == "noise8" else 6.0, values.shape)
        image = Image.fromarray(np.clip(np.rint(values + noise), 0, 255).astype(np.uint8))
    if view == "blur1_2":
        image = image.filter(ImageFilter.GaussianBlur(1.2))
    if view not in VIEWS:
        raise ValueError("UNKNOWN_VIEW")
    return image


def contraction(baseline, candidate):
    ratio = candidate["effectiveRank"] / max(baseline["effectiveRank"], 1e-12)
    increase = candidate["meanNegativeCosine"] - baseline["meanNegativeCosine"]
    return {"effectiveRankRatio": ratio, "negativeCosineIncrease": increase,
            "collapsed": candidate["collapsed"],
            "partialContractionWarning": bool(ratio < 0.60 and increase > 0.05),
            "interpretation": "EXPLORATORY_SCREENING_RULE_NOT_A_CLINICAL_THRESHOLD"}


def identity_ranks(first, second):
    a = first / np.linalg.norm(first, axis=1, keepdims=True)
    b = second / np.linalg.norm(second, axis=1, keepdims=True)
    similarity = b @ a.T
    indices = np.arange(len(a))
    def rank(matrix):
        return np.array([int(np.flatnonzero(np.lexsort((indices, -row)) == i)[0]) + 1
                         for i, row in enumerate(matrix)])
    return np.stack([rank(similarity), rank(similarity.T)], axis=1)


def paired_bootstrap(first_ranks, second_ranks, subjects):
    if first_ranks.shape != second_ranks.shape or len(subjects) != len(first_ranks):
        raise ValueError("PAIRED_DENOMINATOR_MISMATCH")
    delta = (second_ranks <= 1).mean(axis=1) - (first_ranks <= 1).mean(axis=1)
    groups = [np.flatnonzero(np.asarray(subjects) == subject) for subject in sorted(set(subjects))]
    sums = np.array([delta[g].sum() for g in groups])
    counts = np.array([len(g) for g in groups])
    rng = np.random.default_rng(42)
    picks = rng.integers(0, len(groups), size=(2000, len(groups)))
    estimates = sums[picks].sum(axis=1) / counts[picks].sum(axis=1)
    low, high = (float(x) for x in np.quantile(estimates, [0.025, 0.975]))
    return {"top1Difference": float(delta.mean()), "ci95": [low, high], "iterations": 2000,
            "samplingUnit": "PATIENT", "status": "IMPROVEMENT_NOT_PROVEN" if low <= 0 <= high
            else "EXPLORATORY_TECHNICAL_DIFFERENCE", "multiplicityAdjusted": False}


def evaluate(root):
    root, binding, source, run = load(root)
    if (root / "evaluation.json").exists():
        return ss.read(root / "evaluation.json")
    if not (root / "audit.json").is_file():
        raise ValueError("AUDIT_REQUIRED")
    if ss.read(root / "audit.json")["exactPixelOverlapCount"] or ss.read(root / "audit.json")["exactFileOverlapCount"]:
        raise ValueError("EXACT_LEAKAGE_BLOCKS_EVALUATION")
    # A prior dispatch with no completion is retained as unknown, never replayed silently.
    if (root / "dispatch.json").exists():
        raise ValueError("PREVIOUS_DISPATCH_REQUIRES_SEPARATE_RECOVERY_RUN")
    samples = ss._image_rows(source / "holdout-manifest.json")
    rows = ss.read(source / "holdout-manifest.json")
    subjects = [r["subjectId"] for r in rows]
    gpu_budget = min(PROTOCOL["maxGpuSeconds"], ss.TOTAL_GPU_SECONDS - binding["sourceGpuSeconds"])
    if gpu_budget <= 0:
        raise ValueError("GPU_BUDGET_EXHAUSTED")
    import torch
    from PIL import Image
    from torchvision import transforms
    from transformers import AutoModel
    if not torch.cuda.is_available():
        raise ValueError("CUDA_REQUIRED")
    torch.manual_seed(42)
    torch.cuda.manual_seed_all(42)
    start = time.monotonic()
    ss.write(root / "dispatch.json", {"status": "DISPATCHED", "bindingSha256": binding["bindingSha256"],
             "startedAt": dt.datetime.now(dt.timezone.utc).isoformat(), "gpuBudgetSeconds": gpu_budget,
             "newModelImages": None, "executionMode": "REAL_GPU_INFERENCE"}, immutable=True)
    transform = transforms.Compose([transforms.Resize(256, antialias=True), transforms.CenterCrop(224),
                                    transforms.ToTensor(), transforms.Normalize((0.5307,) * 3, (0.2583,) * 3)])
    results, ranks = {}, {}
    forwards, model_images = 0, 0
    try:
        for name, model_dir in (("initialization", Path(run["initModelDirectory"])),
                                ("candidate", source / "candidate/backbone")):
            model_start = time.monotonic()
            model = AutoModel.from_pretrained(model_dir, local_files_only=True).cuda().eval()
            views = {}
            for view in VIEWS:
                arrays = []
                for offset in range(0, len(samples), 16):
                    if time.monotonic() - start >= gpu_budget:
                        raise TimeoutError("GPU_BUDGET_EXHAUSTED")
                    pixels = []
                    for path, sha in samples[offset:offset + 16]:
                        with Image.open(path) as image:
                            pixels.append(transform(augmented(image, view, sha)))
                    with torch.inference_mode(), torch.autocast("cuda", dtype=torch.bfloat16):
                        values = model(pixel_values=torch.stack(pixels).cuda()).last_hidden_state[:, 0].float().cpu().numpy()
                    forwards += 1
                    model_images += len(values)
                    if (values.shape != (len(pixels), 768) or not np.isfinite(values).all()
                            or (np.linalg.norm(values, axis=1) <= 1e-12).any()):
                        raise ValueError("INVALID_GPU_EMBEDDINGS")
                    arrays.append(values)
                views[view] = np.concatenate(arrays)
                print(json.dumps({"model": name, "view": view, "completed": len(samples),
                                  "gpuWallSeconds": round(time.monotonic() - start, 2)}), flush=True)
            folder = root / "private-embeddings"
            folder.mkdir(mode=0o700, exist_ok=True)
            np.savez_compressed(folder / (name + ".npz"), **views)
            os.chmod(folder / (name + ".npz"), 0o600)
            metrics, ranks[name] = {}, {}
            for view in VIEWS[1:]:
                metrics[view] = ss._technical_metrics(views["reference"], views[view])
                ranks[name][view] = identity_ranks(views["reference"], views[view])
            results[name] = {"metrics": metrics, "elapsedSeconds": round(time.monotonic() - model_start, 2)}
            ss.write(root / (name + "-result.json"), results[name], immutable=True)
            del model
            torch.cuda.empty_cache()
        comparison = {view: {"contraction": contraction(results["initialization"]["metrics"][view], results["candidate"]["metrics"][view]),
                             "pairedTop1": paired_bootstrap(ranks["initialization"][view], ranks["candidate"][view], subjects)}
                      for view in VIEWS[1:]}
        before = ss.read(root / "source-before-private.json")
        unchanged = snapshot(source) == before
        output = {"status": "COMPLETE" if unchanged else "SOURCE_CHANGED", "denominator": len(samples),
                  "validSamples": len(samples), "failedSamples": 0, "results": results,
                  "comparisons": comparison, "newModelImages": model_images, "modelForwardBatches": forwards,
                  "gpuWallSeconds": round(time.monotonic() - start, 2), "sourceUnchanged": unchanged,
                  "executionMode": "REAL_GPU_INFERENCE", "device": "cuda", "gpuName": torch.cuda.get_device_name(0),
                  "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None}
        ss.write(root / "evaluation.json", output, immutable=True)
        return output
    except BaseException as error:
        ss.write(root / "failure.json", {"status": "FAILED", "errorClass": type(error).__name__,
                 "denominator": len(samples), "metrics": None, "newModelImages": None,
                 "completedModelImages": model_images, "completedForwardBatches": forwards,
                 "gpuWallSeconds": round(time.monotonic() - start, 2), "clinicalStatus": "UNSCORABLE"}, immutable=True)
        raise


def package(root, output):
    root, binding, source, _ = load(root)
    output = Path(output).resolve()
    if output.exists() or output.is_relative_to(root) or output.is_relative_to(source):
        raise ValueError("NEW_SEPARATE_PUBLIC_OUTPUT_REQUIRED")
    before = ss.read(root / "source-before-private.json")
    unchanged = snapshot(source) == before
    evaluation = ss.read(root / "evaluation.json") if (root / "evaluation.json").exists() else None
    audit_result = ss.read(root / "audit.json") if (root / "audit.json").exists() else None
    summary = {"schema": "aic-p1-selfsup-robustness-public-v1", "runId": binding["runId"],
               "bindingSha256": binding["bindingSha256"], "sourceRunId": binding["sourceRunId"],
               "sourceBindingSha256": binding["sourceBindingSha256"], "protocol": PROTOCOL,
               "initializationSha256": binding["initializationSha256"], "candidateModelSha256": binding["candidateModelSha256"],
               "audit": audit_result, "evaluation": evaluation, "sourceUnchanged": unchanged,
               "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
               "independentValidation": False, "modelSelectionAllowed": False,
               "limitations": ["Post-hoc exploratory identity retrieval measures augmentation robustness only.",
                               "Training membership unknown. Screening flags are not confirmed duplicates.",
                               "No clinical relevance labels; repeated holdout use is not independent validation.",
                               "Original query image content was unavailable for duplicate screening."],
               "containsRawPatientData": False, "containsRawMedia": False, "containsVectors": False}
    validate_public(summary)
    ss.write(output / "report.json", summary, immutable=True)
    ss.write(output / "checksums.json", {"files": {"report.json": ss.file_sha(output / "report.json")}}, immutable=True)
    return verify_public(output)


def validate_public(value):
    allowed_strings = {"PATIENT"}
    if isinstance(value, dict):
        forbidden = {"path", "caseid", "subjectid", "patientid", "evidenceid", "vector", "embedding", "image",
                     "modelresponse", "token", "password", "sourceRun".lower()}
        for key, child in value.items():
            if key.lower() in forbidden:
                raise ValueError("PRIVATE_FIELD_IN_PUBLIC_PACKAGE")
            validate_public(child)
    elif isinstance(value, list):
        for child in value:
            validate_public(child)
    elif isinstance(value, str) and value not in allowed_strings:
        if value.startswith(("/", "C:", "D:")) or "\\" in value or "-----BEGIN" in value:
            raise ValueError("PRIVATE_VALUE_IN_PUBLIC_PACKAGE")
    elif isinstance(value, float) and not math.isfinite(value):
        raise ValueError("NONFINITE_PUBLIC_VALUE")


def verify_public(output):
    output = Path(output)
    if {x.name for x in output.iterdir()} != {"report.json", "checksums.json"}:
        raise ValueError("UNEXPECTED_PUBLIC_FILES")
    report = ss.read(output / "report.json")
    validate_public(report)
    if (report.get("schema") != "aic-p1-selfsup-robustness-public-v1"
            or report.get("clinicalStatus") != "UNSCORABLE" or report.get("clinicalMetrics") is not None
            or report.get("technicalOnly") is not True or report.get("independentValidation") is not False):
        raise ValueError("PUBLIC_CONTRACT_INVALID")
    if ss.read(output / "checksums.json") != {"files": {"report.json": ss.file_sha(output / "report.json")}}:
        raise ValueError("PUBLIC_CHECKSUM_INVALID")
    return {"status": "VALID", "clinicalStatus": "UNSCORABLE"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("freeze", "audit", "evaluate", "package", "verify-public"):
        cmd = sub.add_parser(name)
        cmd.add_argument("--root", type=Path, required=True)
        if name == "freeze":
            cmd.add_argument("--source-run", type=Path, required=True)
            cmd.add_argument("--run-id", required=True)
        if name == "package":
            cmd.add_argument("--output", type=Path, required=True)
    args = vars(parser.parse_args())
    command = args.pop("command")
    result = globals()[command.replace("-", "_")](**args) if command != "verify-public" else verify_public(args["root"])
    print(json.dumps(result, ensure_ascii=False, allow_nan=False))


if __name__ == "__main__":
    main()
