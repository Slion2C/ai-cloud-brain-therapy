"""Private no-label CT self-supervision experiment bound to a frozen P1 run."""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import math
import os
from pathlib import Path
import random
import subprocess
import sys
import time

import numpy as np


SCHEMA = "aic-p1-selfsup-run-v1"
LICENSE_SCHEMA = "aic-p1-selfsup-model-source-v1"
MODEL_ID = "microsoft/rad-dino"
MODEL_REVISION = "110cbc18d5133582e320b43d53bf5c44e410c936"
MODEL_SHA256 = "dbfb9f54459c38773505de64a6ab7807bdcb392610fe1e697166342e43fb91ae"
MODEL_CARD_SHA256 = "b2e30be71810db49214d14994ee83ba49e47ec5b9fede2ede12589e9f252ccda"
LICENSE_SHA256 = "18d3bb3458bb9dabcdf5e74dacf256a339b8a6486338ab09a97ba865d3214928"
TOTAL_GPU_SECONDS = 4 * 60 * 60
TRAIN_GPU_SECONDS = 3 * 60 * 60
EVALUATION_RESERVE_SECONDS = 15 * 60
SEED = 42
ROOT = Path(__file__).resolve().parents[3]
TRAIN_SCRIPT = Path(__file__).with_name("train_ct_dino.py")
ENTRYPOINT_SCRIPT = ROOT / "scripts" / "run_aic_p1_selfsup.py"


def digest(value):
    return hashlib.sha256(json.dumps(value, ensure_ascii=False, sort_keys=True,
                                     separators=(",", ":")).encode()).hexdigest()


def file_sha(path):
    hasher = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            hasher.update(block)
    return hasher.hexdigest()


def read(path):
    return json.loads(Path(path).read_text(encoding="utf-8-sig"))


def write(path, value, immutable=False):
    path = Path(path)
    if immutable and path.exists():
        if read(path) != value:
            raise ValueError("IMMUTABLE_ARTIFACT_CONFLICT")
        return
    path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    os.chmod(path.parent, 0o700)
    temporary = path.with_name("." + path.name + ".tmp")
    temporary.write_text(json.dumps(value, ensure_ascii=False, sort_keys=True,
                                    indent=2) + "\n", encoding="utf-8")
    os.chmod(temporary, 0o600)
    os.replace(temporary, path)


def _license_check(path):
    evidence = read(path)
    expected = {
        "schema": LICENSE_SCHEMA,
        "modelId": MODEL_ID,
        "revision": MODEL_REVISION,
        "license": "MIT",
        "modelCardSha256": MODEL_CARD_SHA256,
        "licenseFileSha256": LICENSE_SHA256,
        "weightSha256": MODEL_SHA256,
        "intendedUse": "INITIALIZATION_ONLY",
        "trainingMembership": "UNKNOWN",
    }
    if any(evidence.get(key) != value for key, value in expected.items()):
        raise ValueError("MODEL_LICENSE_OR_REVISION_EVIDENCE_MISMATCH")
    return evidence


def _parent(parent_root):
    root = Path(parent_root)
    run = read(root / "run.json")
    cohort = read(root / "cohort.json")
    if run.get("schema") not in {"aic-p1-run-v1", "aic-p1-run-v2"}:
        raise ValueError("P1_PARENT_SCHEMA_INVALID")
    if digest({key: value for key, value in run.items() if key != "bindingSha256"}) != run.get("bindingSha256"):
        raise ValueError("P1_PARENT_BINDING_INVALID")
    if digest(cohort) != run.get("cohortSha256"):
        raise ValueError("P1_PARENT_COHORT_HASH_INVALID")
    if not cohort.get("gallery") or not cohort.get("queries"):
        raise ValueError("P1_PARENT_COHORT_INCOMPLETE")
    queries = cohort["queries"]
    query_patients = [item.get("subjectId") for item in queries]
    if len(queries) != 100 or any(not isinstance(value, str) or not value for value in query_patients):
        raise ValueError("P1_PARENT_MUST_BIND_ORIGINAL_100_QUERIES")
    if len(set(query_patients)) != 100:
        raise ValueError("P1_PARENT_QUERY_PATIENTS_NOT_UNIQUE")
    safe_cohort = {
        "queries": [{"subjectId": item["subjectId"], "partition": item.get("partition")}
                    for item in queries],
        "gallery": [{key: item.get(key) for key in
                     ("caseId", "subjectId", "evidenceId", "partition", "authorized", "revoked", "sourceSha256")}
                    for item in cohort["gallery"]],
    }
    return run, safe_cohort


def _model_check(model_dir):
    model_dir = Path(model_dir).resolve()
    weight = model_dir / "model.safetensors"
    config_path = model_dir / "config.json"
    if not weight.is_file() or not config_path.is_file() or file_sha(weight) != MODEL_SHA256:
        raise ValueError("INITIALIZATION_WEIGHT_MISSING_OR_HASH_MISMATCH")
    config = read(config_path)
    if config.get("model_type") != "dinov2" or config.get("hidden_size") != 768:
        raise ValueError("INITIALIZATION_MODEL_CONFIG_MISMATCH")
    return model_dir, file_sha(config_path)


def _source_hash(row):
    declared = row.get("sourceSha256")
    if isinstance(declared, str):
        return declared
    source = row.get("sourceRecord")
    # The frozen P1 cohort hashes the complete original source row; only the
    # sanitized crop projection below is written to the training manifest.
    return digest(source if isinstance(source, dict) else row)


def _safe_manifest_rows(manifest_path, source_root, cohort, expected_preprocessing=None):
    source_root = Path(source_root).resolve(strict=True)
    rows = read(manifest_path)
    if not isinstance(rows, list) or not rows:
        raise ValueError("SOURCE_MANIFEST_EMPTY")
    cohort_gallery = {item["caseId"]: item for item in cohort["gallery"]}
    query_patients = {item["subjectId"] for item in cohort["queries"]}
    selected = [row for row in rows if row.get("partition") == "gallery"]
    if len(selected) != len(cohort_gallery):
        raise ValueError("GALLERY_MANIFEST_DENOMINATOR_MISMATCH")
    case_ids, subject_by_case = set(), {}
    sanitized = []
    crop_count = 0
    for row in selected:
        case_id, subject_id, evidence_id = row.get("caseId"), row.get("subjectId"), row.get("evidenceId")
        if not all(isinstance(value, str) and value for value in (case_id, subject_id, evidence_id)):
            raise ValueError("GALLERY_ROW_IDENTITY_MISSING")
        if case_id in case_ids:
            raise ValueError("DUPLICATE_GALLERY_CASE")
        case_ids.add(case_id)
        subject_by_case[case_id] = subject_id
        source = cohort_gallery.get(case_id)
        if (not source or source.get("subjectId") != subject_id or source.get("evidenceId") != evidence_id
                or source.get("partition") != "gallery" or source.get("authorized") is not True
                or source.get("revoked") is not False or source.get("sourceSha256") != _source_hash(row)):
            raise ValueError("GALLERY_AUTHORIZATION_OR_SOURCE_BINDING_MISMATCH")
        if expected_preprocessing and row.get("pipeline") != expected_preprocessing:
            raise ValueError("GALLERY_PREPROCESSING_VERSION_MISMATCH")
        images = row.get("images")
        if not isinstance(images, list) or not images:
            raise ValueError("GALLERY_CROPS_MISSING")
        clean_images = []
        for image in images:
            clean_image = {"slice": image.get("slice")}
            for scale in ("tight", "context"):
                relative = image.get(scale + "Path")
                expected = image.get(scale + "SHA256")
                if not isinstance(relative, str) or not isinstance(expected, str) or len(expected) != 64:
                    raise ValueError("GALLERY_CROP_BINDING_MISSING")
                raw_path = Path(relative)
                if ".." in raw_path.parts:
                    raise ValueError("GALLERY_CROP_PATH_OR_HASH_INVALID")
                path = raw_path if raw_path.is_absolute() else source_root / raw_path
                try:
                    relative_path = path.relative_to(source_root)
                except ValueError as error:
                    raise ValueError("GALLERY_CROP_PATH_OR_HASH_INVALID") from error
                cursor = source_root
                for component in relative_path.parts:
                    cursor = cursor / component
                    if cursor.is_symlink():
                        raise ValueError("GALLERY_CROP_PATH_OR_HASH_INVALID")
                path = path.resolve(strict=True)
                if (not path.is_relative_to(source_root) or not path.is_file()
                        or file_sha(path) != expected):
                    raise ValueError("GALLERY_CROP_PATH_OR_HASH_INVALID")
                clean_image[scale + "Path"] = str(path)
                clean_image[scale + "SHA256"] = expected
            clean_images.append(clean_image)
            crop_count += 1
        sanitized.append({"caseId": case_id, "subjectId": subject_id, "evidenceId": evidence_id,
                          "partition": "gallery", "images": clean_images})
    if case_ids != set(cohort_gallery):
        raise ValueError("GALLERY_CASE_SET_MISMATCH")
    gallery_patients = set(subject_by_case.values())
    if gallery_patients & query_patients:
        raise ValueError("QUERY_PATIENT_ENTERED_GALLERY_TRAINING_SCOPE")
    return sanitized, subject_by_case, crop_count


def _split(rows, subject_by_case, seed=SEED):
    patients = sorted(set(subject_by_case.values()))
    if len(patients) < 100:
        raise ValueError("INSUFFICIENT_GALLERY_PATIENTS")
    random.Random(seed).shuffle(patients)
    holdout_count = max(1, int(math.floor(len(patients) * 0.2 + 0.5)))
    holdout = set(patients[:holdout_count])
    train = [row for row in rows if row["subjectId"] not in holdout]
    evaluate = [row for row in rows if row["subjectId"] in holdout]
    if set(row["subjectId"] for row in train) & set(row["subjectId"] for row in evaluate):
        raise ValueError("PATIENT_SPLIT_OVERLAP")
    if not train or not evaluate:
        raise ValueError("PATIENT_SPLIT_EMPTY")
    train_images = {image[scale + "SHA256"] for row in train for image in row["images"]
                    for scale in ("tight", "context")}
    holdout_images = {image[scale + "SHA256"] for row in evaluate for image in row["images"]
                      for scale in ("tight", "context")}
    if train_images & holdout_images:
        raise ValueError("IMAGE_ASSET_CROSSES_PATIENT_SPLIT")
    return train, evaluate, patients, holdout


def preflight(parent_root, manifest, source_root, model_dir, license_evidence):
    parent_run, cohort = _parent(parent_root)
    model_dir, config_sha = _model_check(model_dir)
    evidence = _license_check(license_evidence)
    parent_preprocessing = parent_run.get("versions", {}).get("preprocessing")
    if not isinstance(parent_preprocessing, str) or not parent_preprocessing:
        raise ValueError("P1_PARENT_PREPROCESSING_VERSION_MISSING")
    rows, subject_by_case, crop_count = _safe_manifest_rows(
        manifest, source_root, cohort, expected_preprocessing=parent_preprocessing)
    train, evaluate_rows, patients, holdout = _split(rows, subject_by_case)
    return {
        "schema": "aic-p1-selfsup-preflight-v1", "status": "READY",
        "parentRunId": parent_run["runId"], "parentBindingSha256": parent_run["bindingSha256"],
        "cohortSha256": parent_run["cohortSha256"], "gallerySha256": parent_run["gallerySha256"],
        "sourceManifestSha256": file_sha(manifest), "sourceRootPathSha256": digest(str(Path(source_root).resolve())),
        "parentPreprocessingVersion": parent_preprocessing,
        "modelId": MODEL_ID, "modelRevision": MODEL_REVISION, "modelSha256": MODEL_SHA256,
        "preprocessingVersion": parent_preprocessing,
        "modelConfigSha256": config_sha, "licenseEvidenceSha256": file_sha(license_evidence),
        "license": evidence["license"], "trainingPatients": len(set(row["subjectId"] for row in train)),
        "holdoutPatients": len(holdout), "galleryCases": len(rows), "verifiedCropSets": crop_count,
        "splitSeed": SEED, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
        "_trainRows": train, "_holdoutRows": evaluate_rows, "_patients": patients,
    }


def freeze(root, parent_root, manifest, source_root, model_dir, license_evidence, run_id):
    root = Path(root).resolve()
    if root.exists() and any(root.iterdir()):
        raise ValueError("NEW_PRIVATE_RUN_DIRECTORY_REQUIRED")
    report = preflight(parent_root, manifest, source_root, model_dir, license_evidence)
    parent_run, _ = _parent(parent_root)
    root.mkdir(parents=True, exist_ok=True, mode=0o700)
    os.chmod(root, 0o700)
    private = {key: report.pop(key) for key in ("_trainRows", "_holdoutRows", "_patients")}
    holdout_patients = sorted({row["subjectId"] for row in private["_holdoutRows"]})
    train_patients = sorted({row["subjectId"] for row in private["_trainRows"]})
    write(root / "train-manifest.json", private["_trainRows"], immutable=True)
    write(root / "holdout-manifest.json", private["_holdoutRows"], immutable=True)
    split = {
        "schema": "aic-p1-selfsup-patient-split-v1", "seed": SEED,
        "trainPatientCount": len(train_patients), "holdoutPatientCount": len(holdout_patients),
        "trainCaseCount": len(private["_trainRows"]), "holdoutCaseCount": len(private["_holdoutRows"]),
        "trainPatientSetSha256": digest(train_patients), "holdoutPatientSetSha256": digest(holdout_patients),
        "trainManifestSha256": file_sha(root / "train-manifest.json"),
        "holdoutManifestSha256": file_sha(root / "holdout-manifest.json"),
        "trainingPatients": train_patients, "holdoutPatients": holdout_patients,
    }
    write(root / "split-private.json", split, immutable=True)
    run = {
        "schema": SCHEMA, "runId": run_id, "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
        "parentRunId": parent_run["runId"], "parentBindingSha256": parent_run["bindingSha256"],
        "cohortSha256": parent_run["cohortSha256"], "gallerySha256": parent_run["gallerySha256"],
        "candidatePoolSha256": parent_run["candidatePoolSha256"],
        "sourceManifestSha256": report["sourceManifestSha256"],
        "trainManifestSha256": split["trainManifestSha256"],
        "holdoutManifestSha256": split["holdoutManifestSha256"],
        "splitSha256": file_sha(root / "split-private.json"), "splitSeed": SEED,
        "splitTrainFraction": 0.8, "parentRoot": str(Path(parent_root).resolve()),
        "sourceRoot": str(Path(source_root).resolve()), "initModelDirectory": str(Path(model_dir).resolve()),
        "initModelId": MODEL_ID, "initModelRevision": MODEL_REVISION, "initModelSha256": MODEL_SHA256,
        "modelConfigSha256": report["modelConfigSha256"],
        "licenseEvidenceSha256": report["licenseEvidenceSha256"],
        "license": "MIT", "trainingMembership": "UNKNOWN",
        "trainPatients": split["trainPatientCount"], "holdoutPatients": split["holdoutPatientCount"],
        "trainCases": split["trainCaseCount"], "holdoutCases": split["holdoutCaseCount"],
        "verifiedCropSets": report["verifiedCropSets"], "globalGpuBudgetSeconds": TOTAL_GPU_SECONDS,
        "maxTrainingGpuSeconds": TRAIN_GPU_SECONDS, "evaluationReserveGpuSeconds": EVALUATION_RESERVE_SECONDS,
        "trainingSeed": SEED, "trainingConfig": {"epochs": 3, "batchSize": 4, "localCrops": 2,
                            "globalSize": 224, "localSize": 98, "amp": "bf16", "sliceStack": False,
                            "crossSliceGlobal": False},
        "preprocessingVersion": report["preprocessingVersion"],
        "historicalModelSelection": True,
        "pretrainingMembership": "UNKNOWN",
        "augmentationProtocol": {"viewA": "resize-256-center-crop-224-normalize-v1",
                                  "viewB": "horizontal-flip-brightness-1.08-contrast-0.94-v1"},
        "toolSha256": {"entrypoint": file_sha(ENTRYPOINT_SCRIPT),
                       "runner": file_sha(Path(__file__)), "trainer": file_sha(TRAIN_SCRIPT)},
        "executionStatus": "FROZEN", "technicalOnly": True,
        "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
        "modelSelectionAllowed": False, "independentValidation": False,
    }
    run["bindingSha256"] = digest(run)
    write(root / "run.json", run, immutable=True)
    write(root / "preflight.json", report, immutable=True)
    write(root / "execution.json", {"schema": "aic-p1-selfsup-execution-v1",
                                      "runId": run_id, "bindingSha256": run["bindingSha256"],
                                      "status": "NOT_STARTED", "gpuStartedAt": None,
                                      "gpuWallSeconds": 0.0, "baselineStatus": "PENDING",
                                      "trainingWallSeconds": 0.0,
                                      "trainingStatus": "PENDING", "evaluationStatus": "PENDING"}, immutable=True)
    return {key: report[key] for key in ("status", "parentRunId", "parentBindingSha256", "trainingPatients",
                                         "holdoutPatients", "galleryCases", "verifiedCropSets", "clinicalStatus")}


def load_run(root):
    root = Path(root).resolve()
    run = read(root / "run.json")
    if (run.get("schema") != SCHEMA
            or digest({key: value for key, value in run.items() if key != "bindingSha256"}) != run.get("bindingSha256")):
        raise ValueError("SELF_SUPERVISED_RUN_BINDING_INVALID")
    if (run.get("toolSha256", {}).get("entrypoint") != file_sha(ENTRYPOINT_SCRIPT)
            or run.get("toolSha256", {}).get("runner") != file_sha(Path(__file__))
            or run.get("toolSha256", {}).get("trainer") != file_sha(TRAIN_SCRIPT)):
        raise ValueError("SELF_SUPERVISED_TOOL_VERSION_CHANGED_AFTER_FREEZE")
    split = read(root / "split-private.json")
    if file_sha(root / "split-private.json") != run.get("splitSha256"):
        raise ValueError("SELF_SUPERVISED_SPLIT_TAMPERED")
    if (file_sha(root / "train-manifest.json") != run["trainManifestSha256"]
            or file_sha(root / "holdout-manifest.json") != run["holdoutManifestSha256"]):
        raise ValueError("SELF_SUPERVISED_MANIFEST_TAMPERED")
    if set(split["trainingPatients"]) & set(split["holdoutPatients"]):
        raise ValueError("PATIENT_SPLIT_OVERLAP")
    return root, run, split


def _execution(root, run):
    state = read(root / "execution.json")
    if state.get("bindingSha256") != run["bindingSha256"]:
        raise ValueError("EXECUTION_BINDING_MISMATCH")
    return state


def _elapsed(state):
    if not state.get("gpuStartedAt"):
        return 0.0
    started = dt.datetime.fromisoformat(state["gpuStartedAt"])
    return max(0.0, (dt.datetime.now(dt.timezone.utc) - started).total_seconds())


def _training_budget(elapsed_seconds, training_seconds):
    return max(0.0, min(TRAIN_GPU_SECONDS - training_seconds,
                        TOTAL_GPU_SECONDS - elapsed_seconds - EVALUATION_RESERVE_SECONDS))


def _check_gpu():
    result = subprocess.run(["nvidia-smi", "--query-gpu=name", "--format=csv,noheader"],
                            capture_output=True, text=True, timeout=15)
    if result.returncode != 0 or "RTX 4090" not in result.stdout:
        raise ValueError("EXPECTED_AUTODL_RTX4090_GPU_UNAVAILABLE")
    try:
        import torch
    except ImportError as error:
        raise ValueError("GPU_TORCH_RUNTIME_MISSING") from error
    if not torch.cuda.is_available():
        raise ValueError("CUDA_NOT_AVAILABLE")
    return result.stdout.strip().splitlines()[0]


def _state_update(root, state):
    state["gpuWallSeconds"] = round(_elapsed(state), 2)
    state["updatedAt"] = dt.datetime.now(dt.timezone.utc).isoformat()
    write(root / "execution.json", state)


def train(root, resume=False):
    root, run, _ = load_run(root)
    state = _execution(root, run)
    if state.get("trainingStatus") == "SUCCEEDED":
        return {"status": "SUCCEEDED", "steps": state.get("steps"), "clinicalStatus": "UNSCORABLE"}
    candidate_dir = root / "candidate"
    report_path = candidate_dir / "training-report.json"
    state_path = candidate_dir / "training-state.pt"
    if resume:
        if not report_path.is_file() or not state_path.is_file():
            raise ValueError("BOUND_CHECKPOINT_REQUIRED_FOR_RESUME")
        checkpoint_report = read(report_path)
        if (checkpoint_report.get("runBindingSha256") != run["bindingSha256"]
                or checkpoint_report.get("sourceSplitSha256") != run["splitSha256"]
                or checkpoint_report.get("manifestSHA256") != run["trainManifestSha256"]
                or checkpoint_report.get("trainingComplete") is not False):
            raise ValueError("RESUME_CHECKPOINT_BINDING_OR_STATUS_INVALID")
    elif candidate_dir.exists() and any(candidate_dir.iterdir()):
        raise ValueError("CANDIDATE_EXISTS_USE_EXPLICIT_BOUND_RESUME")
    gpu_name = _check_gpu()
    if not state.get("gpuStartedAt"):
        state["gpuStartedAt"] = dt.datetime.now(dt.timezone.utc).isoformat()
        state["gpuName"] = gpu_name
        state["status"] = "RUNNING"
        _state_update(root, state)
        try:
            baseline = evaluate_model(root, run["initModelDirectory"], "initialization")
            state["baselineStatus"] = baseline["status"]
            state["baselineMetrics"] = baseline["metrics"]
            state["baselineReportSha256"] = file_sha(root / "initialization-report.json")
            _state_update(root, state)
        except Exception:
            state["baselineStatus"] = "FAILED"
            state["status"] = "BLOCKED"
            _state_update(root, state)
            raise
    elapsed = _elapsed(state)
    available = _training_budget(elapsed, float(state.get("trainingWallSeconds", 0.0)))
    if available < 1:
        state["trainingStatus"] = "BUDGET_EXHAUSTED"
        state["status"] = "INCOMPLETE"
        _state_update(root, state)
        return {"status": state["trainingStatus"], "trainingSeconds": 0, "clinicalStatus": "UNSCORABLE"}
    init_model_dir = candidate_dir / "backbone" if resume else Path(run["initModelDirectory"])
    command = [sys.executable, str(TRAIN_SCRIPT), "--manifest", str(root / "train-manifest.json"),
               "--init-model-dir", str(init_model_dir), "--output-dir", str(candidate_dir),
               "--epochs", "3", "--batch-size", "4", "--workers", "4", "--global-size", "224",
               "--local-size", "98", "--local-crops", "2", "--amp", "bf16", "--seed", str(SEED),
               "--max-training-seconds", str(int(available)), "--checkpoint-every-steps", "500",
               "--run-binding-sha256", run["bindingSha256"], "--source-split-sha256", run["splitSha256"],
               "--initialization-sha256", run["initModelSha256"]]
    if resume:
        command.extend(("--resume-dir", str(candidate_dir)))
    started = time.monotonic()
    try:
        log_mode = "ab" if resume else "xb"
        log_path = root / "training.log"
        log_mode = "ab" if resume or log_path.exists() else "xb"
        with log_path.open(log_mode) as log:
            completed = subprocess.run(command, cwd=TRAIN_SCRIPT.parent.parent, stdout=log,
                                       stderr=subprocess.STDOUT, timeout=int(available) + 300,
                                       check=False)
    except subprocess.TimeoutExpired:
        completed = None
    except Exception:
        state["trainingStatus"] = "FAILED"
        state["status"] = "INCOMPLETE"
        _state_update(root, state)
        raise
    duration = time.monotonic() - started
    state["trainingWallSeconds"] = round(float(state.get("trainingWallSeconds", 0.0)) + duration, 2)
    if completed is None:
        state["trainingStatus"] = "INTERRUPTED_WITH_CHECKPOINT" if state_path.is_file() else "INTERRUPTED_UNKNOWN_STATE"
    elif completed.returncode != 0:
        state["trainingStatus"] = "FAILED_WITH_CHECKPOINT" if state_path.is_file() else "FAILED"
    else:
        report = read(report_path)
        if (report.get("runBindingSha256") != run["bindingSha256"]
                or report.get("sourceSplitSha256") != run["splitSha256"]):
            state["trainingStatus"] = "BINDING_FAILED"
        else:
            state["trainingStatus"] = "SUCCEEDED" if report.get("trainingComplete") is True else "BUDGET_EXHAUSTED"
            state["steps"] = report.get("steps")
            state["trainingReportSha256"] = file_sha(report_path)
            state["checkpointSha256"] = file_sha(state_path)
    state["status"] = "TRAINED" if state["trainingStatus"] == "SUCCEEDED" else "INCOMPLETE"
    _state_update(root, state)
    return {"status": state["trainingStatus"], "trainingSeconds": round(duration, 2),
            "steps": state.get("steps"), "clinicalStatus": "UNSCORABLE"}


def _image_rows(manifest):
    rows = read(manifest)
    samples = []
    for row in rows:
        if set(row) != {"caseId", "subjectId", "evidenceId", "partition", "images"}:
            raise ValueError("EVALUATION_MANIFEST_CONTAINS_UNEXPECTED_FIELDS")
        if row.get("partition") != "gallery":
            raise ValueError("EVALUATION_MANIFEST_PARTITION_INVALID")
        images = sorted(row["images"], key=lambda image: int(image.get("slice", 0)))
        if not images:
            raise ValueError("EVALUATION_IMAGE_MISSING")
        for image in images:
            for scale in ("tight", "context"):
                path = Path(image[scale + "Path"])
                if not path.is_file() or file_sha(path) != image[scale + "SHA256"]:
                    raise ValueError("EVALUATION_IMAGE_HASH_MISMATCH")
        image = images[len(images) // 2]
        path = Path(image["tightPath"])
        samples.append((path, image["tightSHA256"]))
    if not samples:
        raise ValueError("EVALUATION_HOLDOUT_EMPTY")
    return samples


def _embed(model_dir, samples, output_path):
    import torch
    from PIL import Image, ImageEnhance
    from torchvision import transforms
    from transformers import AutoModel

    if not torch.cuda.is_available():
        raise ValueError("CUDA_REQUIRED_FOR_SELF_SUPERVISED_EVALUATION")
    base_transform = transforms.Compose([transforms.Resize(256, antialias=True), transforms.CenterCrop(224),
                                         transforms.ToTensor(),
                                         transforms.Normalize((0.5307,) * 3, (0.2583,) * 3)])
    enhanced_transform = transforms.Compose([transforms.Resize(256, antialias=True), transforms.CenterCrop(224),
                                             transforms.ToTensor(),
                                             transforms.Normalize((0.5307,) * 3, (0.2583,) * 3)])
    model = AutoModel.from_pretrained(model_dir, local_files_only=True).cuda().eval()
    views = [[], []]
    with torch.inference_mode():
        for offset in range(0, len(samples), 16):
            chunk = samples[offset:offset + 16]
            images = [[], []]
            for path, _ in chunk:
                with Image.open(path) as image:
                    image = image.convert("RGB")
                    images[0].append(base_transform(image))
                    enhanced = ImageEnhance.Contrast(ImageEnhance.Brightness(image.transpose(Image.Transpose.FLIP_LEFT_RIGHT)).enhance(1.08)).enhance(0.94)
                    images[1].append(enhanced_transform(enhanced))
            for view_index in range(2):
                pixels = torch.stack(images[view_index]).cuda(non_blocking=True)
                with torch.autocast("cuda", dtype=torch.bfloat16):
                    vectors = model(pixel_values=pixels).last_hidden_state[:, 0].float()
                views[view_index].append(vectors.cpu().numpy())
    del model
    torch.cuda.empty_cache()
    first, second = (np.concatenate(values, axis=0).astype(np.float32) for values in views)
    if first.shape != second.shape or first.shape != (len(samples), 768):
        raise ValueError("SELF_SUPERVISED_EMBEDDING_SHAPE_INVALID")
    if not np.isfinite(first).all() or not np.isfinite(second).all():
        raise ValueError("NONFINITE_SELF_SUPERVISED_EMBEDDING")
    norms = np.linalg.norm(first, axis=1)
    norms2 = np.linalg.norm(second, axis=1)
    if (norms <= 1e-12).any() or (norms2 <= 1e-12).any():
        raise ValueError("ZERO_SELF_SUPERVISED_EMBEDDING")
    np.savez_compressed(output_path, viewA=first, viewB=second, normA=norms, normB=norms2)
    return first, second, norms, norms2


def _effective_rank(vectors):
    centered = vectors.astype(np.float64) - vectors.astype(np.float64).mean(axis=0, keepdims=True)
    singular = np.linalg.svd(centered, compute_uv=False)
    energy = singular * singular
    total = float(energy.sum())
    if total <= 1e-12:
        return 0.0
    probabilities = energy[energy > 0] / total
    return float(np.exp(-(probabilities * np.log(probabilities)).sum()))


def _technical_metrics(first, second, norms_a=None, norms_b=None):
    first = np.asarray(first, dtype=np.float64)
    second = np.asarray(second, dtype=np.float64)
    if (first.ndim != 2 or first.shape != second.shape or first.shape[0] == 0
            or not np.isfinite(first).all() or not np.isfinite(second).all()):
        raise ValueError("INVALID_SELF_SUPERVISED_EMBEDDINGS")
    norms_a = np.linalg.norm(first, axis=1) if norms_a is None else np.asarray(norms_a, dtype=np.float64)
    norms_b = np.linalg.norm(second, axis=1) if norms_b is None else np.asarray(norms_b, dtype=np.float64)
    if (norms_a.shape != (len(first),) or norms_b.shape != (len(second),)
            or not np.isfinite(norms_a).all() or not np.isfinite(norms_b).all()
            or (norms_a <= 1e-12).any() or (norms_b <= 1e-12).any()):
        raise ValueError("INVALID_SELF_SUPERVISED_VECTOR_NORMS")
    first = first / norms_a[:, None]
    second = second / norms_b[:, None]
    diagonal = np.arange(len(first))
    forward = second @ first.T
    reverse = first @ second.T

    def ranks_for(similarities):
        ranks = []
        for index, row in enumerate(similarities):
            order = np.lexsort((diagonal, -row))
            ranks.append(int(np.flatnonzero(order == index)[0]) + 1)
        return np.asarray(ranks, dtype=np.int64)

    forward_ranks = ranks_for(forward)
    reverse_ranks = ranks_for(reverse)
    ranks = np.concatenate((forward_ranks, reverse_ranks))
    positive = np.concatenate((forward[diagonal, diagonal], reverse[diagonal, diagonal]))
    negative = np.concatenate((forward[~np.eye(len(first), dtype=bool)],
                               reverse[~np.eye(len(first), dtype=bool)]))
    values = np.concatenate((first, second), axis=0)
    variance = values.var(axis=0)
    rank = _effective_rank(values)
    n = len(first)
    recall = {str(k): float(np.mean(ranks <= min(k, n))) for k in (1, 5, 10, 50)}
    return {
        "identityQueryCount": n, "candidateCount": n,
        "recallAt50EffectiveK": min(50, n),
        "directionCount": 2,
        "sameImageRecallAt1": recall["1"], "sameImageRecallAt5": recall["5"],
        "sameImageRecallAt10": recall["10"], "sameImageRecallAt50": recall["50"],
        "sameImageMrr": float(np.mean(1.0 / ranks)),
        "queryToGalleryRecallAt1": float(np.mean(forward_ranks <= 1)),
        "galleryToQueryRecallAt1": float(np.mean(reverse_ranks <= 1)),
        "meanPositiveCosine": float(positive.mean()),
        "positiveCosineQuantiles": {"p05": float(np.quantile(positive, 0.05)),
                                    "p50": float(np.quantile(positive, 0.50)),
                                    "p95": float(np.quantile(positive, 0.95))},
        "negativeCosineQuantiles": {"p05": float(np.quantile(negative, 0.05)) if len(negative) else None,
                                    "p50": float(np.quantile(negative, 0.50)) if len(negative) else None,
                                    "p95": float(np.quantile(negative, 0.95)) if len(negative) else None},
        "meanNegativeCosine": float(negative.mean()) if len(negative) else None,
        "meanVectorNorm": float(np.concatenate((norms_a, norms_b)).mean()),
        "stdVectorNorm": float(np.concatenate((norms_a, norms_b)).std()),
        "meanDimensionVariance": float(variance.mean()),
        "minDimensionVariance": float(variance.min()),
        "maxDimensionVariance": float(variance.max()),
        "effectiveRank": rank,
        "finiteEmbeddingRows": int(len(values)),
        "embeddingDimension": int(values.shape[1]),
        "collapsed": bool(float(variance.mean()) <= 1e-8 or rank <= 1.0),
    }


def evaluate_model(root, model_dir, model_name):
    root = Path(root)
    run = read(root / "run.json")
    if model_name == "initialization":
        if (file_sha(Path(model_dir) / "model.safetensors") != run["initModelSha256"]
                or file_sha(Path(model_dir) / "config.json") != run["modelConfigSha256"]):
            raise ValueError("INITIALIZATION_MODEL_CHANGED_AFTER_FREEZE")
    samples = _image_rows(root / "holdout-manifest.json")
    output = root / "private-embeddings" / (model_name + ".npz")
    output.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    first, second, norms_a, norms_b = _embed(model_dir, samples, output)
    report = {"schema": "aic-p1-selfsup-technical-report-v1", "model": model_name,
              "runId": run["runId"], "bindingSha256": run["bindingSha256"],
              "sourceSplitSha256": run["splitSha256"],
              "sampleCount": len(samples),
              "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
              "containsRawPatientData": False, "containsRawMedia": False, "containsVectors": False,
              "metrics": _technical_metrics(first, second, norms_a, norms_b)}
    report["metrics"]["collapsed"] = report["metrics"]["collapsed"] or report["metrics"]["effectiveRank"] < 2.0
    write(root / (model_name + "-report.json"), report, immutable=True)
    return {"status": "REJECTED_COLLAPSED" if report["metrics"]["collapsed"] else "TECHNICAL_ONLY",
            "metrics": report["metrics"]}


def evaluate(root):
    root, run, _ = load_run(root)
    state = _execution(root, run)
    if state.get("evaluationStatus") == "COMPLETE":
        return {"status": state.get("candidateStatus"), "metrics": state.get("candidateMetrics"),
                "clinicalStatus": "UNSCORABLE"}
    if state.get("trainingStatus") != "SUCCEEDED":
        raise ValueError("COMPLETE_BOUND_TRAINING_REQUIRED_BEFORE_CANDIDATE_EVALUATION")
    elapsed = _elapsed(state)
    if elapsed >= TOTAL_GPU_SECONDS:
        state["evaluationStatus"] = "BUDGET_EXHAUSTED"
        _state_update(root, state)
        return {"status": "BUDGET_EXHAUSTED", "clinicalStatus": "UNSCORABLE"}
    candidate_report = read(root / "candidate" / "training-report.json")
    if (candidate_report.get("runBindingSha256") != run["bindingSha256"]
            or candidate_report.get("sourceSplitSha256") != run["splitSha256"]
            or candidate_report.get("trainingComplete") is not True
            or candidate_report.get("studentBackboneSHA256") != file_sha(root / "candidate" / "backbone" / "model.safetensors")):
        raise ValueError("CANDIDATE_TRAINING_BINDING_OR_COMPLETION_INVALID")
    result = evaluate_model(root, root / "candidate" / "backbone", "candidate")
    state["candidateStatus"] = result["status"]
    state["candidateMetrics"] = result["metrics"]
    state["candidateReportSha256"] = file_sha(root / "candidate-report.json")
    baseline = state.get("baselineMetrics") or {}
    state["metricDifferences"] = {
        key: round(result["metrics"][key] - baseline[key], 8)
        for key in ("sameImageRecallAt1", "sameImageRecallAt5", "sameImageRecallAt10",
                    "sameImageRecallAt50", "sameImageMrr", "meanPositiveCosine", "effectiveRank")
        if isinstance(result["metrics"].get(key), (int, float)) and isinstance(baseline.get(key), (int, float))
    }
    state["evaluationStatus"] = "COMPLETE"
    state["status"] = "COMPLETE" if result["status"] == "TECHNICAL_ONLY" else "REJECTED_COLLAPSED"
    _state_update(root, state)
    return {"status": result["status"], "metrics": result["metrics"], "clinicalStatus": "UNSCORABLE"}


def package(root, output):
    root, run, _ = load_run(root)
    state = _execution(root, run)
    output = Path(output).resolve()
    if output.exists() or output.is_relative_to(root):
        raise ValueError("NEW_SEPARATE_PUBLIC_OUTPUT_REQUIRED")
    output.mkdir(parents=True, mode=0o700)
    candidate_report = read(root / "candidate-report.json") if (root / "candidate-report.json").is_file() else None
    summary = {
        "schema": "aic-p1-selfsup-public-v1", "runId": run["runId"],
        "bindingSha256": run["bindingSha256"], "parentRunId": run["parentRunId"],
        "parentBindingSha256": run["parentBindingSha256"], "cohortSha256": run["cohortSha256"],
        "gallerySha256": run["gallerySha256"], "candidatePoolSha256": run["candidatePoolSha256"],
        "status": state.get("status"), "trainingStatus": state.get("trainingStatus"),
        "trainingSteps": state.get("steps"), "gpuWallSeconds": state.get("gpuWallSeconds"),
        "gpuName": state.get("gpuName"), "initialization": {"modelId": MODEL_ID,
                          "revision": MODEL_REVISION, "weightSha256": MODEL_SHA256,
                          "license": "MIT", "trainingMembership": "UNKNOWN"},
        "baselineMetrics": state.get("baselineMetrics"),
        "candidateMetrics": state.get("candidateMetrics"),
        "candidateMinusInitialization": state.get("metricDifferences"),
        "candidateModelSha256": candidate_report.get("studentBackboneSHA256") if candidate_report else None,
        "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
        "modelSelectionAllowed": False, "independentValidation": False,
        "limitations": ["Same-image identity retrieval under fixed augmentations is not clinical relevance.",
                        "No human labels or source-attribute proxy labels were used.",
                        "Initialization training membership is unknown; no independent validation claim is made."],
        "containsRawPatientData": False, "containsRawMedia": False,
        "containsVectors": False, "containsModelResponses": False,
    }
    write(output / "report.json", summary, immutable=True)
    files = {path.name: file_sha(path) for path in sorted(output.iterdir()) if path.is_file()}
    write(output / "checksums.json", {"schema": "aic-p1-selfsup-public-checksums-v1", "files": files}, immutable=True)
    verify_public(output)
    return {"status": "PACKAGED", "publicFiles": len(files) + 1,
            "clinicalStatus": "UNSCORABLE", "bindingSha256": run["bindingSha256"]}


def verify_public(output):
    output = Path(output).resolve(strict=True)
    report = read(output / "report.json")
    checksums = read(output / "checksums.json")
    forbidden_keys = {"caseid", "subjectid", "patientid", "evidenceid", "path", "privatepath",
                      "image", "vector", "embedding", "ranking", "modelresponse", "rawmedia"}

    def scan(value):
        if isinstance(value, dict):
            for key, child in value.items():
                normalized = "".join(char for char in key.lower() if char.isalnum())
                if normalized in forbidden_keys:
                    raise ValueError("PUBLIC_PACKAGE_PRIVATE_FIELD_DETECTED")
                scan(child)
        elif isinstance(value, list):
            for child in value:
                scan(child)
        elif isinstance(value, str):
            if (value.startswith("/") or "\\" in value or "model response" in value.lower()
                    or "patient" in value.lower() and len(value) < 160):
                raise ValueError("PUBLIC_PACKAGE_PRIVATE_VALUE_DETECTED")

    scan(report)
    if (report.get("schema") != "aic-p1-selfsup-public-v1"
            or report.get("clinicalStatus") != "UNSCORABLE"
            or report.get("clinicalMetrics") is not None
            or report.get("technicalOnly") is not True
            or report.get("containsRawPatientData") is not False
            or report.get("containsRawMedia") is not False
            or report.get("containsVectors") is not False
            or report.get("containsModelResponses") is not False):
        raise ValueError("PUBLIC_PACKAGE_CONTRACT_INVALID")
    expected = {path.name: file_sha(path) for path in output.iterdir()
                if path.is_file() and path.name != "checksums.json"}
    if checksums.get("schema") != "aic-p1-selfsup-public-checksums-v1" or checksums.get("files") != expected:
        raise ValueError("PUBLIC_PACKAGE_CHECKSUMS_INVALID")
    return {"status": "VALID", "files": len(expected)}


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("preflight", "freeze"):
        command = sub.add_parser(name)
        command.add_argument("--parent-root", type=Path, required=True)
        command.add_argument("--manifest", type=Path, required=True)
        command.add_argument("--source-root", type=Path, required=True)
        command.add_argument("--init-model-dir", type=Path, required=True)
        command.add_argument("--license-evidence", type=Path, required=True)
        if name == "freeze":
            command.add_argument("--root", type=Path, required=True)
            command.add_argument("--run-id", required=True)
    command = sub.add_parser("train")
    command.add_argument("--root", type=Path, required=True)
    command.add_argument("--resume", action="store_true")
    command = sub.add_parser("evaluate")
    command.add_argument("--root", type=Path, required=True)
    command = sub.add_parser("verify-public")
    command.add_argument("--root", type=Path, required=True)
    command = sub.add_parser("package")
    command.add_argument("--root", type=Path, required=True)
    command.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    values = vars(args)
    command = values.pop("command")
    if command == "preflight":
        values["model_dir"] = values.pop("init_model_dir")
        result = preflight(**values)
        result = {key: value for key, value in result.items() if not key.startswith("_")}
    elif command == "freeze":
        values["model_dir"] = values.pop("init_model_dir")
        result = freeze(**values)
    elif command == "train":
        result = train(values["root"], values["resume"])
    elif command == "evaluate":
        result = evaluate(values["root"])
    elif command == "verify-public":
        result = verify_public(values["root"])
    else:
        result = package(values["root"], values["output"])
    print(json.dumps(result, ensure_ascii=False, sort_keys=True))
