"""Evaluate a research-only CT DINO-style encoder on the locked ranking protocol."""
from __future__ import annotations

import argparse
import hashlib
import json
import time
from pathlib import Path

import numpy as np

from scripts.evaluate_multiview_embedding_ensemble import (
    METRICS, bootstrap_difference, evaluate_queries, normalize, sha256_file, summarize,
)


GRID = (0.0, 0.25, 0.5, 0.75, 1.0)
SCALES = ("tight", "context")


def selected_rows(baseline_manifest, fov_manifest, diagnostics):
    if len(baseline_manifest) != len(fov_manifest):
        raise ValueError("baseline and FOV manifests have different lengths")
    identities = ("caseId", "subjectId", "evidenceId", "partition", "box", "spacing")
    for position, (left, right) in enumerate(zip(baseline_manifest, fov_manifest)):
        if any(left.get(key) != right.get(key) for key in identities):
            raise ValueError(f"manifest identity mismatch at row {position}")
    query_ids = {row["queryCaseId"] for row in diagnostics["outcomes"]}
    if len(query_ids) != len(diagnostics["outcomes"]):
        raise ValueError("duplicate fixed queries")
    selected = [i for i, row in enumerate(fov_manifest)
                if row["partition"] == "gallery" or row["caseId"] in query_ids]
    rows = [fov_manifest[i] for i in selected]
    expected = sum(row["partition"] == "gallery" for row in fov_manifest) + len(query_ids)
    if len(rows) != expected:
        raise ValueError("gallery or query absent from manifest")
    return selected, rows


def crop_receipt(row, slice_stack=False):
    images = row.get("images") or []
    if not images:
        raise ValueError(f"{row['caseId']}: no ROI images")
    images = sorted(images, key=lambda image: int(image.get("slice", 0)))
    paths = {scale: [] for scale in SCALES}
    hashes = []
    for image in images:
        for scale in SCALES:
            path = Path(image.get(scale + "Path", ""))
            expected = image.get(scale + "SHA256")
            if not path.is_file() or not expected or sha256_file(path) != expected:
                raise ValueError(f"{row['caseId']}: missing or changed {scale} crop")
            paths[scale].append(path)
            hashes.append(expected)
    mode = "slice-stack" if slice_stack else "rgb"
    signature = hashlib.sha256((row["evidenceId"] + "|" + mode + "|" + "|".join(hashes)).encode()).hexdigest()
    return paths, signature


def image_specs(paths, slice_stack):
    if not slice_stack:
        return list(paths)
    return [(paths[max(0, index - 1)], paths[index],
             paths[min(len(paths) - 1, index + 1)]) for index in range(len(paths))]


def load_image_spec(spec, slice_stack):
    from PIL import Image

    if not slice_stack:
        with Image.open(spec) as image:
            return image.convert("RGB").copy()
    channels = []
    for path in spec:
        with Image.open(path) as image:
            channels.append(image.convert("L").copy())
    if len(channels) == 1:
        channels *= 3
    elif len(channels) == 2:
        channels.append(channels[-1].copy())
    return Image.merge("RGB", channels)


def encode(rows, model_dir, output_dir, batch_size, input_size, slice_stack=False):
    import torch
    from PIL import Image
    from torchvision import transforms
    from transformers import AutoModel

    if not torch.cuda.is_available():
        raise ValueError("CUDA is required for CT DINO evaluation")
    model_file = model_dir / "model.safetensors"
    if not model_file.is_file():
        raise ValueError("trained backbone is missing model.safetensors")
    model_sha = sha256_file(model_file)
    cache = output_dir / "embedding-cache"
    cache.mkdir(parents=True, exist_ok=True)
    raw = np.empty((len(rows), len(SCALES), 768), dtype=np.float32)
    pending = []
    for index, row in enumerate(rows):
        paths, signature = crop_receipt(row, slice_stack=slice_stack)
        target = cache / f"{row['evidenceId']}.npz"
        if target.is_file():
            with np.load(target, allow_pickle=False) as payload:
                if (str(payload["signature"]) != signature or str(payload["modelSHA256"]) != model_sha
                        or payload["vectors"].shape != (len(SCALES), 768)):
                    raise ValueError(f"{row['caseId']}: stale CT DINO cache")
                raw[index] = payload["vectors"]
        else:
            pending.append((index, paths, signature, target))
    if not pending:
        return raw, model_sha, torch.cuda.get_device_name(0), 0.0

    transform = transforms.Compose([
        transforms.Resize(input_size, antialias=True),
        transforms.CenterCrop(input_size),
        transforms.ToTensor(),
        transforms.Normalize((0.5307, 0.5307, 0.5307), (0.2583, 0.2583, 0.2583)),
    ])
    model = AutoModel.from_pretrained(model_dir, local_files_only=True).cuda().eval()
    started = time.monotonic()
    for offset in range(0, len(pending), batch_size):
        chunk = pending[offset:offset + batch_size]
        image_specs_ = []
        owners = []
        for index, paths, _, _ in chunk:
            for scale_index, scale in enumerate(SCALES):
                for spec in image_specs(paths[scale], slice_stack):
                    image_specs_.append(spec)
                    owners.append((index, scale_index))
        features = []
        for image_offset in range(0, len(image_specs_), batch_size * 2):
            images = []
            for spec in image_specs_[image_offset:image_offset + batch_size * 2]:
                images.append(transform(load_image_spec(spec, slice_stack)))
            pixels = torch.stack(images).cuda(non_blocking=True)
            with torch.inference_mode(), torch.autocast("cuda", dtype=torch.bfloat16):
                cls = model(pixel_values=pixels).last_hidden_state[:, 0].float()
            features.extend(cls.cpu().numpy())
        by_row_scale = {}
        for feature, owner in zip(features, owners):
            by_row_scale.setdefault(owner, []).append(feature)
        for index, paths, signature, target in chunk:
            vectors = []
            for scale_index in range(len(SCALES)):
                values = normalize(np.asarray(by_row_scale[(index, scale_index)], dtype=np.float32))
                vectors.append(normalize(values.mean(axis=0, keepdims=True))[0])
            raw[index] = np.asarray(vectors, dtype=np.float32)
            np.savez_compressed(target, vectors=raw[index], signature=np.asarray(signature),
                                modelSHA256=np.asarray(model_sha))
        if (offset // batch_size + 1) % 10 == 0 or offset + len(chunk) == len(pending):
            print(json.dumps({"encodedLesions": offset + len(chunk), "pendingLesions": len(pending),
                              "elapsedSeconds": round(time.monotonic() - started, 1)}), flush=True)
    del model
    torch.cuda.empty_cache()
    return raw, model_sha, torch.cuda.get_device_name(0), time.monotonic() - started


def run(args):
    baseline_rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    fov_rows = json.loads(args.fov_manifest.read_text(encoding="utf-8"))
    diagnostics = json.loads(args.diagnostics.read_text(encoding="utf-8"))
    if not diagnostics.get("patientIsolationVerified") or not 1 <= len(diagnostics["outcomes"]) <= 500:
        raise ValueError("expected a bounded patient-isolated query diagnostics file")
    selected, rows = selected_rows(baseline_rows, fov_rows, diagnostics)
    baseline_all = normalize(np.load(args.baseline_embeddings, allow_pickle=False))
    if len(baseline_all) != len(baseline_rows):
        raise ValueError("baseline embeddings do not align with frozen manifest")
    training_report_path = args.model_dir.parent / "training-report.json"
    if not training_report_path.is_file():
        raise ValueError("training-report.json is required beside the trained backbone")
    training_report = json.loads(training_report_path.read_text(encoding="utf-8"))
    if training_report.get("partition") != "gallery" or training_report.get("activeIndexModified"):
        raise ValueError("trained model is not a gallery-only research artifact")
    args.output_dir.mkdir(parents=True, exist_ok=True)
    started = time.monotonic()
    if bool(training_report.get("sliceStack", False)) != args.slice_stack:
        raise ValueError("training and evaluation slice-stack modes differ")
    raw, model_sha, gpu, encoding_seconds = encode(rows, args.model_dir, args.output_dir,
                                                    args.batch_size, int(training_report["globalSize"]),
                                                    slice_stack=args.slice_stack)
    baseline = baseline_all[selected]
    baseline_result = evaluate_queries(rows, diagnostics, baseline, baseline, 0, args.tolerance_mm, "vector")
    alternatives = {weight: evaluate_queries(rows, diagnostics, raw[:, 0], raw[:, 1], weight,
                                             args.tolerance_mm, "vector") for weight in GRID}

    def objective(weight):
        summary = summarize(alternatives[weight]["development"])
        return (summary["poolF2At5"]["mean"] or -1,
                summary["sizeControlledPrecisionAt5"]["mean"] or -1,
                -abs(weight - 0.5))

    selected_weight = max(GRID, key=objective)
    chosen = alternatives[selected_weight]
    np.save(args.output_dir / "ct-dino-tight.npy", raw[:, 0], allow_pickle=False)
    np.save(args.output_dir / "ct-dino-context.npy", raw[:, 1], allow_pickle=False)
    np.save(args.output_dir / "ct-dino-selected.npy",
            ((1.0 - selected_weight) * raw[:, 0] + selected_weight * raw[:, 1]) /
            np.maximum(np.linalg.norm((1.0 - selected_weight) * raw[:, 0] + selected_weight * raw[:, 1], axis=1, keepdims=True), 1e-12),
            allow_pickle=False)
    report = {
        "schema": "lesion-ct-rad-dino-style-evaluation-v1", "technicalOnly": True,
        "clinicalEvaluation": False, "clinicalUsePermitted": False,
        "method": "RAD-DINO-style CT-domain multi-crop self-distillation initialized from public RAD-DINO",
        "model": {"backboneSHA256": model_sha, "trainingReportSHA256": sha256_file(training_report_path),
                  "inputModality": "2D central axial CT ROI", "embeddingDimension": 768},
        "pipeline": "fixed-FOV CT crops; tight/context; deterministic center evaluation",
        "sliceStack": args.slice_stack,
        "pool": "fixed original v2 image Top-50 for pool F1/F2; same labelled gallery for full-gallery P@5",
        "label": "source SR reader suspicion high/low proxy; score 3/missing unjudged, not negative",
        "selection": {"partition": "development", "objective": "macro pool F2@5",
                      "contextWeightGrid": list(GRID), "selectedContextWeight": selected_weight,
                      "testUsedForSelection": False},
        "counts": {"indexedGalleryLesions": sum(row["partition"] == "gallery" for row in rows),
                   "fixedQueries": len(diagnostics["outcomes"]), "encodedLesions": len(rows)},
        "inputSHA256": {name: sha256_file(path) for name, path in
                        (("manifest", args.manifest), ("fovManifest", args.fov_manifest),
                         ("baselineEmbeddings", args.baseline_embeddings), ("diagnostics", args.diagnostics))},
        "gpu": gpu, "encodingSeconds": encoding_seconds, "totalSeconds": time.monotonic() - started,
        "developmentGrid": {str(weight): summarize(alternatives[weight]["development"]) for weight in GRID},
        "comparison": {},
        "limitations": ["Source-SR suspicion is not pathology or clinician-adjudicated relevance.",
                        "The model is 2D and does not represent inter-slice CT structure.",
                        "Public RAD-DINO weights are used only for initialization; this is CT self-distillation, not direct transfer.",
                        "No active model, index, gateway, or doctor-facing result was modified."],
    }
    for partition in ("development", "test"):
        report["comparison"][partition] = {
            "baseline": summarize(baseline_result[partition]),
            "ctDino": summarize(chosen[partition]),
            "ctDinoMinusBaseline": {name: bootstrap_difference(
                baseline_result[partition], chosen[partition], name, args.bootstrap_samples, args.seed)
                for name in METRICS},
        }
    (args.output_dir / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--fov-manifest", type=Path, required=True)
    parser.add_argument("--baseline-embeddings", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--model-dir", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--batch-size", type=int, default=8)
    parser.add_argument("--slice-stack", action="store_true",
                        help="encode previous/current/next axial crops as the three input channels")
    parser.add_argument("--tolerance-mm", type=float, default=2.0)
    parser.add_argument("--bootstrap-samples", type=int, default=2000)
    parser.add_argument("--seed", type=int, default=20261006)
    args = parser.parse_args()
    if not 1 <= args.batch_size <= 32 or not 0 < args.tolerance_mm <= 10 or args.bootstrap_samples < 100:
        parser.error("invalid batch-size, tolerance-mm, or bootstrap-samples")
    report = run(args)
    print(json.dumps({"selectedContextWeight": report["selection"]["selectedContextWeight"],
                      "comparison": report["comparison"]}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
