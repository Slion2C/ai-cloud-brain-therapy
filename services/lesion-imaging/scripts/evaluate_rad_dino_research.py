"""Research-only RAD-DINO transfer probe on frozen, patient-isolated CT ROIs.

This does not modify the active encoder, FAISS index, or clinical service. RAD-DINO
is a 2D chest-X-ray encoder used here as an out-of-domain image-only comparator.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import time
from pathlib import Path

import numpy as np

from scripts.evaluate_multiview_embedding_ensemble import (
    METRICS, blend, bootstrap_difference, evaluate_queries, normalize, sha256_file,
    summarize, validate_manifest,
)


RAD_REVISION = "110cbc18d5133582e320b43d53bf5c44e410c936"
SCALES = ("tight", "context")
GRID = (0.0, 0.5, 1.0)  # Fraction of the 64 mm context view.


def selected_rows(baseline_manifest, fov_manifest, diagnostics):
    validate_manifest(baseline_manifest, fov_manifest)
    query_ids = {row["queryCaseId"] for row in diagnostics["outcomes"]}
    if len(query_ids) != len(diagnostics["outcomes"]):
        raise ValueError("duplicate fixed queries")
    selected = [i for i, row in enumerate(fov_manifest)
                if row["partition"] == "gallery" or row["caseId"] in query_ids]
    rows = [fov_manifest[i] for i in selected]
    if len(rows) != sum(row["partition"] == "gallery" for row in fov_manifest) + len(query_ids):
        raise ValueError("gallery or query absent from manifest")
    return selected, rows


def crop_sources(row):
    images = row.get("images") or []
    if not images:
        raise ValueError(f"{row['caseId']}: no ROI image receipts")
    center = images[len(images) // 2]
    paths = []
    for scale in SCALES:
        path = Path(center[f"{scale}Path"])
        expected = center[f"{scale}SHA256"]
        if not path.is_file() or sha256_file(path) != expected:
            raise ValueError(f"{row['caseId']}: missing or changed {scale} crop")
        paths.append(path)
    signature = hashlib.sha256((RAD_REVISION + "|central-axial-fov32-64|" +
                                "|".join(center[f"{scale}SHA256"] for scale in SCALES)).encode()).hexdigest()
    return paths, signature


def encode(rows, model_dir, output_dir, batch_size):
    import torch
    from PIL import Image
    from transformers import AutoImageProcessor, AutoModel

    if not torch.cuda.is_available():
        raise ValueError("CUDA is required for this research encoding run")
    model_sha = sha256_file(model_dir / "model.safetensors")
    cache = output_dir / "embedding-cache"
    cache.mkdir(parents=True, exist_ok=True)
    vectors = np.empty((len(rows), len(SCALES), 768), dtype=np.float32)
    pending = []
    for i, row in enumerate(rows):
        paths, signature = crop_sources(row)
        path = cache / f"{row['evidenceId']}.npz"
        if path.exists():
            with np.load(path, allow_pickle=False) as payload:
                if (str(payload["signature"]) != signature or str(payload["modelSHA256"]) != model_sha
                        or payload["vectors"].shape != (len(SCALES), 768)):
                    raise ValueError(f"{row['caseId']}: stale RAD-DINO embedding cache")
                vectors[i] = payload["vectors"]
        else:
            pending.append((i, paths, signature, path))
    if not pending:
        return vectors, model_sha, torch.cuda.get_device_name(0), 0

    processor = AutoImageProcessor.from_pretrained(model_dir, local_files_only=True, trust_remote_code=False)
    model = AutoModel.from_pretrained(model_dir, local_files_only=True, trust_remote_code=False)
    model = model.to("cuda").eval()
    started = time.monotonic()
    for offset in range(0, len(pending), batch_size):
        chunk = pending[offset:offset + batch_size]
        images = []
        for _, paths, _, _ in chunk:
            for path in paths:
                with Image.open(path) as image:
                    images.append(image.convert("RGB"))
        inputs = processor(images=images, return_tensors="pt")
        pixels = inputs["pixel_values"].to("cuda")
        with torch.inference_mode(), torch.autocast("cuda", dtype=torch.float16):
            cls = model(pixel_values=pixels).last_hidden_state[:, 0].float()
        encoded = torch.nn.functional.normalize(cls, dim=1).cpu().numpy().reshape(len(chunk), len(SCALES), -1)
        if encoded.shape[2] != 768 or not np.isfinite(encoded).all():
            raise ValueError("RAD-DINO returned an invalid CLS embedding")
        for (index, _, signature, path), item in zip(chunk, encoded):
            vectors[index] = item
            np.savez_compressed(path, vectors=item, signature=np.asarray(signature),
                                modelSHA256=np.asarray(model_sha))
        if (offset // batch_size + 1) % 20 == 0 or offset + len(chunk) == len(pending):
            print(json.dumps({"encodedLesions": offset + len(chunk), "pendingLesions": len(pending),
                              "elapsedSeconds": round(time.monotonic() - started, 1)}), flush=True)
    return vectors, model_sha, torch.cuda.get_device_name(0), time.monotonic() - started


def run(args):
    if not args.model_dir.is_dir() or not (args.model_dir / "model.safetensors").is_file():
        raise ValueError("RAD-DINO weights must be installed in the isolated research directory")
    config = json.loads((args.model_dir / "config.json").read_text(encoding="utf-8"))
    if config.get("model_type") != "dinov2" or config.get("hidden_size") != 768 or config.get("image_size") != 518:
        raise ValueError("unexpected RAD-DINO model architecture")
    baseline_rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    fov_rows = json.loads(args.fov_manifest.read_text(encoding="utf-8"))
    diagnostics = json.loads(args.diagnostics.read_text(encoding="utf-8"))
    if not diagnostics.get("patientIsolationVerified") or len(diagnostics["outcomes"]) != 100:
        raise ValueError("expected the frozen 100 patient-isolated query diagnostics")
    selected, rows = selected_rows(baseline_rows, fov_rows, diagnostics)
    baseline_all = normalize(np.load(args.baseline_embeddings, allow_pickle=False))
    if len(baseline_all) != len(baseline_rows):
        raise ValueError("baseline embeddings do not align with frozen manifest")
    args.output_dir.mkdir(parents=True, exist_ok=True)
    started = time.monotonic()
    raw, model_sha, gpu, encoding_seconds = encode(rows, args.model_dir, args.output_dir, args.batch_size)
    np.save(args.output_dir / "rad-dino-central-tight.npy", raw[:, 0], allow_pickle=False)
    np.save(args.output_dir / "rad-dino-central-context.npy", raw[:, 1], allow_pickle=False)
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
    np.save(args.output_dir / "rad-dino-central-selected.npy",
            blend(raw[:, 0], raw[:, 1], selected_weight), allow_pickle=False)
    report = {
        "schema": "lesion-rad-dino-ct-transfer-probe-v1", "technicalOnly": True,
        "clinicalEvaluation": False, "clinicalUsePermitted": False,
        "model": {"repository": "microsoft/rad-dino", "revision": RAD_REVISION,
                  "weightSHA256": model_sha, "architecture": "Dinov2Model ViT-B/14",
                  "pretrainingModality": "2D chest X-ray", "inputModality": "2D central axial CT ROI",
                  "checkpointNote": "Public checkpoint: 882,775 public CXR images, selected at 35,000 steps; different from the paper's main checkpoint"},
        "pipeline": "central axial slice; 32 mm tight and 64 mm context; fixed physical FOV",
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
        "limitations": ["RAD-DINO is a 2D chest-X-ray model, not a trained CT nodule encoder.",
                        "Only the central axial slice was used in this transfer probe.",
                        "Source-SR suspicion is not pathology or clinician-adjudicated relevance.",
                        "Diameter strongly confounds the suspicion proxy.",
                        "No active model, index, gateway, or doctor-facing result was modified."],
    }
    for partition in ("development", "test"):
        report["comparison"][partition] = {
            "baseline": summarize(baseline_result[partition]),
            "radDino": summarize(chosen[partition]),
            "radDinoMinusBaseline": {name: bootstrap_difference(
                baseline_result[partition], chosen[partition], name, args.bootstrap_samples, args.seed)
                for name in METRICS},
        }
    report_path = args.output_dir / "report.json"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--fov-manifest", type=Path, required=True)
    parser.add_argument("--baseline-embeddings", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--model-dir", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    parser.add_argument("--batch-size", type=int, default=2)
    parser.add_argument("--tolerance-mm", type=float, default=2.0)
    parser.add_argument("--bootstrap-samples", type=int, default=2000)
    parser.add_argument("--seed", type=int, default=20261006)
    args = parser.parse_args()
    if not 1 <= args.batch_size <= 8 or not 0 < args.tolerance_mm <= 10 or args.bootstrap_samples < 100:
        parser.error("invalid batch-size, tolerance-mm, or bootstrap-samples")
    report = run(args)
    print(json.dumps({"selectedContextWeight": report["selection"]["selectedContextWeight"],
                      "comparison": report["comparison"]}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
