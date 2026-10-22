"""Private, post-hoc controls; no training, model selection, or clinical labels."""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import math
import os
from pathlib import Path
import random
import time

import numpy as np

import aic_p1_selfsup as ss
import aic_p1_robustness as rb

SCHEMA = "aic-p1-selfsup-controls-v1"
VIEWS = ("reference", "mild", "context", "neighbor", "outer", "center", "outer_mild", "center_mild", "swapped")
TASKS = {
    "same_image": ("reference", "mild"),
    "cross_fov": ("reference", "context"),
    "cross_slice": ("reference", "neighbor"),
    "outer_to_full": ("reference", "outer"),
    "center_to_full": ("reference", "center"),
    "outer_identity": ("outer", "outer_mild"),
    "center_identity": ("center", "center_mild"),
    "background_swap": ("reference", "swapped"),
}
PROTOCOL = {"seed": 42, "views": list(VIEWS), "tasks": {k: list(v) for k, v in TASKS.items()},
            "trainSampling": "RANDOM_SAMPLE_SORTED_CASE_IDS_MATCH_HOLDOUT_COUNT",
            "fixedGallery": "CENTRAL_TIGHT_CROP_PER_CASE_WITHIN_EACH_PARTITION",
            "ranking": "QUERY_TO_GALLERY_COSINE_WITH_INDEX_TIE_BREAK", "centerWidthFraction": 0.5,
            "centerAreaFraction": 0.25, "neutralFillPixels": 135,
            "imageSize": 224, "resizeShortEdge": 256, "bootstrapIterations": 2000,
            "maxGpuSeconds": 900, "geometricMasksAreLesionMasks": False,
            "missingPairs": "KEEP_FULL_DENOMINATOR_AND_NULL_FULL_METRICS",
            "interpretation": "POST_HOC_EXPLORATORY_TECHNICAL_ONLY"}
ENTRY = Path(__file__).resolve().parents[3] / "scripts/run_aic_p1_controls.py"


def tools():
    return {"entrypoint": ss.file_sha(ENTRY), "runner": ss.file_sha(__file__),
            "metrics": ss.file_sha(ss.__file__), "robustness": ss.file_sha(rb.__file__)}


def donors(subjects):
    # A fixed cyclic permutation must replace surroundings with a different patient.
    for offset in range(1, len(subjects)):
        result = (np.arange(len(subjects)) + offset) % len(subjects)
        if all(subjects[i] != subjects[int(j)] for i, j in enumerate(result)):
            return result.tolist()
    raise ValueError("NO_CROSS_PATIENT_DONOR_PERMUTATION")


def select_rows(train, holdout):
    n = len(holdout)
    if n < 2 or len(train) < n:
        raise ValueError("INSUFFICIENT_MATCHED_CASES")
    if len({x["caseId"] for x in train + holdout}) != len(train + holdout):
        raise ValueError("DUPLICATE_CASE_OR_SPLIT_OVERLAP")
    if {x["subjectId"] for x in train} & {x["subjectId"] for x in holdout}:
        raise ValueError("PATIENT_SPLIT_OVERLAP")
    chosen = random.Random(42).sample(sorted(train, key=lambda x: x["caseId"]), n)
    return {"train": sorted(chosen, key=lambda x: x["caseId"]),
            "holdout": sorted(holdout, key=lambda x: x["caseId"])}


def samples_for(rows):
    samples = []
    for row in rows:
        images = sorted(row["images"], key=lambda x: int(x["slice"]))
        if not images:
            raise ValueError("CASE_HAS_NO_IMAGES")
        middle = images[len(images) // 2]
        neighbors = [x for x in images if x["slice"] != middle["slice"]
                     and x["tightSHA256"] != middle["tightSHA256"]]
        neighbor = min(neighbors, key=lambda x: (abs(int(x["slice"]) - int(middle["slice"])), int(x["slice"]))) if neighbors else None
        samples.append({"caseId": row["caseId"], "subjectId": row["subjectId"],
                        "evidenceId": row["evidenceId"], "reference": middle["tightPath"],
                        "referenceSha256": middle["tightSHA256"], "context": middle["contextPath"],
                        "neighbor": neighbor["tightPath"] if neighbor else None,
                        "sliceDistance": abs(int(neighbor["slice"]) - int(middle["slice"])) if neighbor else None})
    return samples


def _binding(root):
    root = Path(root).resolve(strict=True)
    run = ss.read(root / "run.json")
    if (run.get("schema") != SCHEMA or run.get("protocol") != PROTOCOL or run.get("tools") != tools()
            or ss.digest({k: v for k, v in run.items() if k != "bindingSha256"}) != run.get("bindingSha256")):
        raise ValueError("CONTROL_BINDING_OR_TOOLS_CHANGED")
    if ss.file_sha(root / "samples-private.json") != run["samplesSha256"]:
        raise ValueError("CONTROL_SAMPLES_CHANGED")
    source, original, _ = rb._source(run["sourceRun"])
    prior = Path(run["robustnessRun"])
    if (rb.snapshot(source) != ss.read(root / "source-before-private.json")
            or rb.snapshot(prior) != ss.read(root / "robustness-before-private.json")):
        raise ValueError("IMMUTABLE_SOURCE_CHANGED")
    return root, run, source, original


def freeze(source_run, robustness_run, root, run_id):
    source, original, state = rb._source(source_run)
    prior = Path(robustness_run).resolve(strict=True)
    old = ss.read(prior / "run.json")
    audit = ss.read(prior / "audit.json")
    evaluation = ss.read(prior / "evaluation.json")
    if (old["sourceBindingSha256"] != original["bindingSha256"] or evaluation["status"] != "COMPLETE"
            or evaluation["sourceUnchanged"] is not True or audit["exactFileOverlapCount"]
            or audit["exactPixelOverlapCount"]):
        raise ValueError("PRIOR_AUDIT_INVALID")
    before = rb.snapshot(source)
    if before != ss.read(prior / "source-before-private.json"):
        raise ValueError("SOURCE_CHANGED_AFTER_PRIOR_AUDIT")
    rb.check_seal(before, ss.read(source / "PRIVATE-SHA256.json"), source)
    prior_before = rb.snapshot(prior)
    rb.check_seal(prior_before, ss.read(prior / "PRIVATE-SHA256.json"), prior)
    root = Path(root).resolve()
    if (root.exists() or root.is_relative_to(source) or root.is_relative_to(prior)
            or source.is_relative_to(root) or prior.is_relative_to(root)):
        raise ValueError("NEW_SEPARATE_CONTROL_RUN_REQUIRED")
    parts = select_rows(ss.read(source / "train-manifest.json"), ss.read(source / "holdout-manifest.json"))
    # Revalidate every crop under the frozen source root, including unselected train cases.
    for part in ("train", "holdout"):
        rb._all_images(ss.read(source / (part + "-manifest.json")), part, Path(original["sourceRoot"]).resolve(strict=True))
    frozen = {part: {"samples": samples_for(rows), "donors": donors([x["subjectId"] for x in rows])}
              for part, rows in parts.items()}
    prior_seconds = state["gpuWallSeconds"] + evaluation["gpuWallSeconds"]
    if not math.isfinite(prior_seconds) or prior_seconds < 0 or prior_seconds >= ss.TOTAL_GPU_SECONDS:
        raise ValueError("GPU_BUDGET_UNKNOWN_OR_EXHAUSTED")
    ss.write(root / "samples-private.json", frozen, immutable=True)
    run = {"schema": SCHEMA, "runId": run_id, "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
           "sourceRun": str(source), "sourceRunId": original["runId"],
           "sourceBindingSha256": original["bindingSha256"], "robustnessRun": str(prior),
           "robustnessBindingSha256": old["bindingSha256"], "sourceSnapshotSha256": ss.digest(before),
           "robustnessSnapshotSha256": ss.digest(prior_before), "sourceSplitSha256": original["splitSha256"],
           "cohortSha256": original["cohortSha256"], "gallerySha256": original["gallerySha256"],
           "candidatePoolSha256": original["candidatePoolSha256"], "priorGpuSeconds": prior_seconds,
           "samplesSha256": ss.file_sha(root / "samples-private.json"), "protocol": PROTOCOL, "tools": tools(),
           "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
           "modelSelectionAllowed": False, "independentValidation": False}
    run["bindingSha256"] = ss.digest(run)
    ss.write(root / "source-before-private.json", before, immutable=True)
    ss.write(root / "robustness-before-private.json", prior_before, immutable=True)
    ss.write(root / "run.json", run, immutable=True)
    return {"status": "FROZEN", "bindingSha256": run["bindingSha256"],
            "caseCounts": {k: len(v["samples"]) for k, v in frozen.items()},
            "neighborMissingCounts": {k: sum(x["neighbor"] is None for x in v["samples"]) for k, v in frozen.items()}}


def geometric(image, view, donor=None):
    """Masks operate after resizing; regions have no lesion annotation semantics."""
    from PIL import Image
    pixels = np.array(image.convert("RGB"), copy=True)
    if pixels.shape != (224, 224, 3):
        raise ValueError("GEOMETRY_REQUIRES_224_PIXELS")
    low, high = 56, 168
    if view == "outer":
        pixels[low:high, low:high] = 135
    elif view == "center":
        center = pixels[low:high, low:high].copy()
        pixels[:] = 135
        pixels[low:high, low:high] = center
    elif view == "swapped":
        if donor is None or donor.size != (224, 224):
            raise ValueError("DONOR_REQUIRED")
        result = np.array(donor.convert("RGB"), copy=True)
        result[low:high, low:high] = pixels[low:high, low:high]
        pixels = result
    else:
        raise ValueError("UNKNOWN_GEOMETRIC_CONTROL")
    return Image.fromarray(pixels)


def ranks_for(gallery, queries, targets):
    gallery, queries = np.asarray(gallery, dtype=np.float64), np.asarray(queries, dtype=np.float64)
    if (gallery.ndim != 2 or queries.ndim != 2 or gallery.shape[1] != queries.shape[1]
            or not np.isfinite(gallery).all() or not np.isfinite(queries).all()
            or len(targets) != len(queries) or any(t < 0 or t >= len(gallery) for t in targets)):
        raise ValueError("INVALID_CONTROL_VECTORS_OR_TARGETS")
    gnorm, qnorm = np.linalg.norm(gallery, axis=1), np.linalg.norm(queries, axis=1)
    if (gnorm <= 1e-12).any() or (qnorm <= 1e-12).any():
        raise ValueError("ZERO_CONTROL_VECTOR")
    sim = (queries / qnorm[:, None]) @ (gallery / gnorm[:, None]).T
    index = np.arange(len(gallery))
    return np.array([int(np.flatnonzero(np.lexsort((index, -row)) == target)[0]) + 1
                     for row, target in zip(sim, targets)])


def rank_summary(ranks, gallery_size):
    return {"top1": float(np.mean(ranks <= 1)), "top5": float(np.mean(ranks <= min(5, gallery_size))),
            "top10": float(np.mean(ranks <= min(10, gallery_size))), "mrr": float(np.mean(1.0 / ranks))}


def task_result(gallery, queries, targets, denominator):
    valid = np.isfinite(queries).all(axis=1) & (np.linalg.norm(np.nan_to_num(queries), axis=1) > 1e-12)
    ranks = ranks_for(gallery, queries[valid], np.asarray(targets)[valid]) if valid.any() else np.array([], dtype=int)
    available = rank_summary(ranks, len(gallery)) if len(ranks) else None
    complete = len(ranks) == denominator
    return {"status": "COMPLETE" if complete else "INCOMPLETE_PAIRS", "denominator": denominator,
            "availablePairs": len(ranks), "missingPairs": denominator - len(ranks), "galleryCount": len(gallery),
            "metrics": available if complete else None,
            "availablePairMetrics": available if not complete else None,
            "availablePairInterpretation": "DESCRIPTIVE_SUBSET_NOT_FULL_DENOMINATOR" if not complete else None}, valid, ranks


def gap_bootstrap(train_ranks, holdout_ranks, train_subjects, holdout_subjects):
    rng = np.random.default_rng(42)
    estimates = []
    for ranks, subjects in ((train_ranks, train_subjects), (holdout_ranks, holdout_subjects)):
        if len(ranks) != len(subjects):
            raise ValueError("GAP_DENOMINATOR_MISMATCH")
        groups = [np.flatnonzero(np.asarray(subjects) == s) for s in sorted(set(subjects))]
        successes = np.array([(ranks[g] <= 1).sum() for g in groups])
        counts = np.array([len(g) for g in groups])
        picks = rng.integers(0, len(groups), size=(2000, len(groups)))
        estimates.append(successes[picks].sum(axis=1) / counts[picks].sum(axis=1))
    delta = float(np.mean(train_ranks <= 1) - np.mean(holdout_ranks <= 1))
    return {"trainMinusHoldoutTop1": delta, "ci95": np.quantile(estimates[0] - estimates[1], [0.025, 0.975]).tolist(),
            "samplingUnit": "PATIENT", "iterations": 2000, "multiplicityAdjusted": False,
            "interpretation": "EXPLORATORY_GAP_NOT_PROOF_OF_CONTAMINATION_OR_ITS_ABSENCE"}


def evaluate(root):
    root, run, source, original = _binding(root)
    if (root / "evaluation.json").exists():
        return ss.read(root / "evaluation.json")
    if (root / "dispatch.json").exists():
        raise ValueError("PRIOR_DISPATCH_REQUIRES_SEPARATE_RECOVERY_RUN")
    import torch
    from PIL import Image
    from torchvision import transforms
    from transformers import AutoModel
    if not torch.cuda.is_available():
        raise ValueError("CUDA_REQUIRED")
    # Check the report inside the actual checkpoint, not only the separate JSON.
    checkpoint_path = source / "candidate/training-state.pt"
    if ss.file_sha(checkpoint_path) != ss.read(source / "execution.json")["checkpointSha256"]:
        raise ValueError("CHECKPOINT_CHANGED")
    checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=False)
    report = checkpoint["report"]
    if (report["manifestSHA256"] != original["trainManifestSha256"]
            or report["sourceSplitSha256"] != original["splitSha256"]
            or report["runBindingSha256"] != original["bindingSha256"] or report["trainingComplete"] is not True):
        raise ValueError("CHECKPOINT_TRAINING_BINDING_INVALID")
    del checkpoint
    import train_ct_dino
    loader_rows, loader_samples = train_ct_dino.load_rows(source / "train-manifest.json", "gallery", 0)
    holdout = ss.read(source / "holdout-manifest.json")
    if ({x["subjectId"] for x in loader_samples} & {x["subjectId"] for x in holdout}
            or {x["caseId"] for x in loader_samples} & {x["caseId"] for x in holdout}):
        raise ValueError("ACTUAL_TRAIN_LOADER_OVERLAP")
    ss.write(root / "training-provenance.json", {"checkpointReportVerified": True,
             "loaderTrainCases": len(loader_rows), "loaderTrainCrops": len(loader_samples),
             "loaderHoldoutPatientOverlap": 0, "loaderHoldoutCaseOverlap": 0,
             "trainManifestSha256": report["manifestSHA256"]}, immutable=True)
    del loader_rows, loader_samples
    frozen = ss.read(root / "samples-private.json")
    budget = min(PROTOCOL["maxGpuSeconds"], ss.TOTAL_GPU_SECONDS - run["priorGpuSeconds"])
    ss.write(root / "dispatch.json", {"status": "DISPATCHED", "bindingSha256": run["bindingSha256"],
             "startedAt": dt.datetime.now(dt.timezone.utc).isoformat(), "gpuBudgetSeconds": budget,
             "newModelImages": None, "executionMode": "REAL_GPU_INFERENCE"}, immutable=True)
    start, images_done, batches_done = time.monotonic(), 0, 0
    resize = transforms.Compose([transforms.Resize(256, antialias=True), transforms.CenterCrop(224)])
    tensor = transforms.Compose([transforms.ToTensor(), transforms.Normalize((0.5307,) * 3, (0.2583,) * 3)])
    def opened(path):
        with Image.open(path) as image:
            return image.convert("RGB")
    def make_view(samples, index, view, donor_indices):
        item = samples[index]
        if view == "neighbor" and item["neighbor"] is None:
            return None
        path = item[view] if view in {"neighbor", "context"} else item["reference"]
        image = opened(path)
        if view in {"mild", "outer_mild", "center_mild"}:
            image = rb.augmented(image, "original_mild", item["referenceSha256"])
        image = resize(image)
        if view in {"outer", "center", "outer_mild", "center_mild", "swapped"}:
            donor = resize(opened(samples[donor_indices[index]]["reference"])) if view == "swapped" else None
            image = geometric(image, view.replace("_mild", ""), donor)
        return tensor(image)
    results, private_ranks = {}, {}
    try:
        for model_name, model_dir in (("initialization", Path(original["initModelDirectory"])),
                                      ("candidate", source / "candidate/backbone")):
            torch.manual_seed(42)
            model = AutoModel.from_pretrained(model_dir, local_files_only=True).cuda().eval()
            results[model_name], private_ranks[model_name] = {}, {}
            for partition, data in frozen.items():
                samples, donor_indices = data["samples"], data["donors"]
                n, vectors = len(samples), {}
                for view in VIEWS:
                    array = np.full((n, 768), np.nan, dtype=np.float32)
                    for offset in range(0, n, 16):
                        if time.monotonic() - start >= budget:
                            raise TimeoutError("GPU_BUDGET_EXHAUSTED")
                        inputs = [(i, make_view(samples, i, view, donor_indices)) for i in range(offset, min(n, offset + 16))]
                        inputs = [(i, value) for i, value in inputs if value is not None]
                        if not inputs:
                            continue
                        with torch.inference_mode(), torch.autocast("cuda", dtype=torch.bfloat16):
                            output = model(pixel_values=torch.stack([x[1] for x in inputs]).cuda()).last_hidden_state[:, 0].float().cpu().numpy()
                        images_done += len(inputs)
                        batches_done += 1
                        if (output.shape != (len(inputs), 768) or not np.isfinite(output).all()
                                or (np.linalg.norm(output, axis=1) <= 1e-12).any()):
                            raise ValueError("INVALID_CUDA_OUTPUT")
                        array[[x[0] for x in inputs]] = output
                    vectors[view] = array
                    print(f"CONTROL_PROGRESS {model_name} {partition} {view} {time.monotonic() - start:.2f}", flush=True)
                folder = root / "private-embeddings"
                folder.mkdir(mode=0o700, exist_ok=True)
                saved = folder / (model_name + "-" + partition + ".npz")
                np.savez_compressed(saved, **vectors)
                os.chmod(saved, 0o600)
                tasks, rank_data = {}, {}
                for task, (gallery_key, query_key) in TASKS.items():
                    result, valid, ranks = task_result(vectors[gallery_key], vectors[query_key], np.arange(n), n)
                    tasks[task], rank_data[task] = result, ranks
                    if task == "background_swap":
                        donor_ranks = ranks_for(vectors["reference"], vectors["swapped"], donor_indices)
                        result["backgroundDonorTop1"] = float(np.mean(donor_ranks <= 1))
                        result["geometricCenterSourceTop1"] = result["metrics"]["top1"]
                    if task == "same_image":
                        shuffled = ranks_for(vectors["reference"], vectors["mild"], donor_indices)
                        tasks["shuffled_identity"] = {"metrics": rank_summary(shuffled, n), "denominator": n,
                                                      "chanceTop1": 1.0 / n, "interpretation": "FIXED_WRONG_IDENTITY_NEGATIVE_CONTROL"}
                results[model_name][partition] = {"caseCount": n, "patientCount": len({x["subjectId"] for x in samples}),
                                                 "neighborAvailable": sum(x["neighbor"] is not None for x in samples), "tasks": tasks}
                private_ranks[model_name][partition] = rank_data
                ss.write(root / (model_name + "-" + partition + "-result.json"), results[model_name][partition], immutable=True)
            del model
            torch.cuda.empty_cache()
        gaps, comparisons = {}, {}
        for model_name in results:
            gaps[model_name] = {}
            for task in TASKS:
                if all(results[model_name][part]["tasks"][task]["metrics"] is not None for part in frozen):
                    gaps[model_name][task] = gap_bootstrap(private_ranks[model_name]["train"][task],
                        private_ranks[model_name]["holdout"][task], [x["subjectId"] for x in frozen["train"]["samples"]],
                        [x["subjectId"] for x in frozen["holdout"]["samples"]])
                else:
                    gaps[model_name][task] = None
        for task in TASKS:
            if all(results[name]["holdout"]["tasks"][task]["metrics"] is not None for name in results):
                comparisons[task] = rb.paired_bootstrap(private_ranks["initialization"]["holdout"][task][:, None],
                    private_ranks["candidate"]["holdout"][task][:, None], [x["subjectId"] for x in frozen["holdout"]["samples"]])
            else:
                comparisons[task] = None
        _binding(root)
        result = {"status": "COMPLETE_WITH_COVERAGE_LIMITATIONS", "results": results,
                  "trainHoldoutGaps": gaps, "holdoutCandidateVsInitialization": comparisons,
                  "sourceUnchanged": True, "robustnessSourceUnchanged": True,
                  "gpuWallSeconds": round(time.monotonic() - start, 2), "priorGpuSeconds": run["priorGpuSeconds"],
                  "newModelImages": images_done, "modelForwardBatches": batches_done,
                  "device": "cuda", "executionMode": "REAL_GPU_INFERENCE", "gpuName": torch.cuda.get_device_name(0),
                  "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None}
        ss.write(root / "evaluation.json", result, immutable=True)
        return {"status": result["status"], "gpuWallSeconds": result["gpuWallSeconds"], "newModelImages": images_done}
    except BaseException as error:
        ss.write(root / "failure.json", {"status": "FAILED", "errorClass": type(error).__name__,
                 "newModelImages": None, "completedModelImages": images_done, "completedForwardBatches": batches_done,
                 "gpuWallSeconds": round(time.monotonic() - start, 2),
                 "denominators": {part: len(data["samples"]) for part, data in frozen.items()},
                 "metrics": None, "clinicalStatus": "UNSCORABLE"}, immutable=True)
        raise


def package(root, output):
    root, run, _, _ = _binding(root)
    output = Path(output).resolve()
    if output.exists() or any(output.is_relative_to(p) for p in (root, Path(run["sourceRun"]), Path(run["robustnessRun"]))):
        raise ValueError("NEW_SEPARATE_PUBLIC_OUTPUT_REQUIRED")
    report = {"schema": "aic-p1-selfsup-controls-public-v1", "runId": run["runId"],
              "bindingSha256": run["bindingSha256"], "sourceRunId": run["sourceRunId"],
              "sourceBindingSha256": run["sourceBindingSha256"], "sourceSplitSha256": run["sourceSplitSha256"],
              "protocol": PROTOCOL, "evaluation": ss.read(root / "evaluation.json"),
              "trainingProvenance": ss.read(root / "training-provenance.json"),
              "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
              "independentValidation": False, "modelSelectionAllowed": False,
              "containsRawPatientData": False, "containsRawMedia": False, "containsVectors": False,
              "limitations": ["Post-hoc controls reuse the exposed holdout; no independent validation.",
                              "Same-case slice and field-of-view identity is not different-lesion relevance.",
                              "Geometric center and surrounding regions are not lesion/background annotations.",
                              "Artificial swaps and occlusions can introduce distribution shift and boundary artifacts.",
                              "Incomplete cross-slice pairs retain the full denominator and null primary metrics.",
                              "Prior near-duplicate screening flag remains unresolved; pretraining membership unknown.",
                              "An observed generalization gap cannot prove contamination or its absence."]}
    rb.validate_public(report)
    ss.write(output / "report.json", report, immutable=True)
    ss.write(output / "checksums.json", {"files": {"report.json": ss.file_sha(output / "report.json")}}, immutable=True)
    return verify_public(output)


def verify_public(output):
    output = Path(output)
    if {x.name for x in output.iterdir()} != {"report.json", "checksums.json"}:
        raise ValueError("UNEXPECTED_PUBLIC_FILES")
    report = ss.read(output / "report.json")
    rb.validate_public(report)
    if (report.get("schema") != "aic-p1-selfsup-controls-public-v1" or report.get("clinicalStatus") != "UNSCORABLE"
            or report.get("clinicalMetrics") is not None or report.get("technicalOnly") is not True
            or report.get("independentValidation") is not False or report.get("modelSelectionAllowed") is not False):
        raise ValueError("PUBLIC_CONTRACT_INVALID")
    if ss.read(output / "checksums.json") != {"files": {"report.json": ss.file_sha(output / "report.json")}}:
        raise ValueError("PUBLIC_CHECKSUM_INVALID")
    return {"status": "VALID", "clinicalStatus": "UNSCORABLE"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("freeze", "evaluate", "package", "verify-public"):
        cmd = sub.add_parser(name)
        cmd.add_argument("--root", type=Path, required=True)
        if name == "freeze":
            cmd.add_argument("--source-run", type=Path, required=True)
            cmd.add_argument("--robustness-run", type=Path, required=True)
            cmd.add_argument("--run-id", required=True)
        if name == "package":
            cmd.add_argument("--output", type=Path, required=True)
    args = vars(parser.parse_args())
    name = args.pop("command")
    result = verify_public(args["root"]) if name == "verify-public" else globals()[name](**args)
    import json
    print(json.dumps(result, allow_nan=False))


if __name__ == "__main__":
    main()
