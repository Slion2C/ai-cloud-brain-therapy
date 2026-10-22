"""Research asset inventory and original-protocol verification."""
from __future__ import annotations

import math
from collections import Counter
from pathlib import Path

from aic_p0.core import digest, file_sha, read, verified, within, write


def finite(value):
    return type(value) in (int, float) and math.isfinite(value)


def diameter(row):
    # Same source selection as compare_crop_pipelines.diameter; never infer from pixels.
    groups = row.get("selectedAnnotation", {}).get("directSR", [])
    if not groups:
        return None, None
    first = min(groups, key=lambda g: (g["srSOPInstanceUID"], g["groupIndex"]))
    values = [v["value"] for v in first.get("fields", {}).get("Diameter", [])
              if v.get("unit") == "mm"]
    value = float(values[0]) if values else None
    if value is None or not finite(value) or value <= 0:
        return None, None
    return value, digest({"sr": first["srSOPInstanceUID"], "group": first["groupIndex"],
                          "diameterMm": value})


def numeric_asset(path):
    import numpy as np
    path = Path(path)
    if path.suffix == ".faiss":
        import faiss
        # FAISS's narrow-character Windows fopen cannot read Unicode workspace paths.
        index = faiss.deserialize_index(np.frombuffer(path.read_bytes(), dtype=np.uint8))
        array = index.reconstruct_n(0, index.ntotal)
        arrays = {"vectors": array}
    elif path.suffix == ".npy":
        arrays = {"vectors": np.load(path, allow_pickle=False, mmap_mode="r")}
    else:
        with np.load(path, allow_pickle=False) as data:
            arrays = {k: data[k] for k in data.files}
    details = {}
    for key, array in arrays.items():
        numeric = np.issubdtype(array.dtype, np.number)
        valid = bool(np.isfinite(array).all()) if numeric else None
        if numeric and not valid:
            raise ValueError("NONFINITE_ASSET")
        details[key] = {"shape": list(array.shape), "dtype": str(array.dtype), "finite": valid}
    return details


def inventory(root, output):
    root = Path(root).resolve()
    rows = []
    for path in sorted(root.rglob("*")):
        rel = path.relative_to(root).as_posix()
        if not path.is_file() or any(p.startswith(("aic-p1-", ".")) for p in path.relative_to(root).parts):
            continue
        vector = path.suffix in {".faiss", ".npz"} or (path.suffix == ".npy" and any(
            term in path.name for term in ("embedding", "selected", "vector")))
        report = path.suffix == ".json" and any(term in path.name for term in (
            "report", "selection", "freeze", "diagnostics", "gallery", "config", "records"))
        model = path.suffix in {".safetensors", ".pt", ".pth"}
        if not (vector or report or model):
            continue
        item = {"path": rel, "sha256": file_sha(path), "bytes": path.stat().st_size,
                "kind": "NUMERIC" if vector else "MODEL" if model else "HISTORY"}
        try:
            if vector:
                item["arrays"] = numeric_asset(path)
                mapping = path.parent / "records.json"
                item["rowMappingSha256"] = file_sha(mapping) if mapping.exists() else None
                item["status"] = "NUMERIC_VALID_MAPPING_REQUIRES_PROTOCOL_BINDING"
            elif report:
                data = read(path)
                if isinstance(data, dict):
                    item["schema"] = data.get("schema")
                    item["modelRevision"] = data.get("encoder", data.get("modelRevisions", data.get("studentBackboneSHA256")))
                    item["historicalManifestSha256"] = data.get("manifestSHA256")
                    if isinstance(data.get("retrieval"), dict):
                        item["retrievalConfiguration"] = {k: data["retrieval"][k] for k in
                            ("version", "rrfK", "channelWeights") if k in data["retrieval"]}
                    item["frozenModelConfiguration"] = {k: data[k] for k in (
                        "featureSet", "fusionRevision", "adapterRevision", "baseEncoderRevision",
                        "globalSize", "localSize", "localCrops", "sliceStack", "crossSliceGlobal",
                        "embeddingDimension", "seed", "epochs") if k in data}
                    item["preprocessingVersion"] = data.get("pipeline")
                    item["historicalUse"] = "MODEL_SELECTION_OR_TEST_EXPOSED"
            else:
                item["status"] = "LICENSE_REVISION_AND_PREPROCESSING_REQUIRE_BINDING"
        except (ValueError, RuntimeError, ImportError, OSError) as error:
            item["status"] = "BLOCKED"
            item["reason"] = type(error).__name__  # Library errors may contain private paths.
        rows.append(item)
    result = {"schema": "aic-p1-inventory-v1", "assets": rows,
              "assetCount": len(rows), "inventorySha256": digest(rows),
              "independentValidation": False, "clinicalStatus": "UNSCORABLE"}
    write(output, result, immutable=True)
    return {k: result[k] for k in ("assetCount", "inventorySha256", "clinicalStatus")}


def original_protocol(directory, manifest, freeze_path):
    directory, manifest, freeze_path = Path(directory), Path(manifest), Path(freeze_path)
    freeze = read(freeze_path)
    paths = {"manifest": manifest, "diagnostics": directory / "ranking-diagnostics.json",
             "gallery": directory / "research-gallery.json", "index": directory / "research-gallery.faiss",
             "queue": directory / "relevance-review-queue.json"}
    for name, path in paths.items():
        if file_sha(path) != freeze["files"][name]["sha256"]:
            raise ValueError("HISTORICAL_FREEZE_HASH_MISMATCH:" + name)
    diagnostics, gallery, records = read(paths["diagnostics"]), read(paths["gallery"]), read(manifest)
    for data in (diagnostics, gallery):
        if data["pipeline"] != freeze["pipeline"] or data["modelRevisions"] != freeze["modelRevisions"]:
            raise ValueError("MODEL_OR_PREPROCESSING_MISMATCH")
    if gallery["manifestSHA256"] != file_sha(manifest):
        raise ValueError("ROW_MAPPING_MANIFEST_MISMATCH")
    by_id = {r["caseId"]: r for r in records}
    if len(by_id) != len(records):
        raise ValueError("DUPLICATE_CASE")
    g = gallery["records"]
    if len({r["caseId"] for r in g}) != len(g) or len({r["evidenceId"] for r in g}) != len(g):
        raise ValueError("DUPLICATE_GALLERY_ROW")
    for r in g:
        original = by_id.get(r["caseId"])
        if not original or original["subjectId"] != r["subjectId"] or original["evidenceId"] != r["evidenceId"] or original["partition"] != "gallery":
            raise ValueError("VECTOR_ROW_MAPPING_MISMATCH")
    shapes = numeric_asset(paths["index"])
    if shapes["vectors"]["shape"] != [len(g), 1024]:
        raise ValueError("VECTOR_DIMENSION_OR_ROW_MISMATCH")
    outcomes = diagnostics["outcomes"]
    if Counter(q["partition"] for q in outcomes) != {"development": 50, "test": 50}:
        raise ValueError("ORIGINAL_100_PROTOCOL_INCOMPLETE")
    if len({q["querySubjectId"] for q in outcomes}) != 100:
        raise ValueError("DUPLICATE_QUERY_PATIENT")
    held = set()
    for partition, declared in freeze["partitionPatients"].items():
        patients = {r["subjectId"] for r in records if r["partition"] == partition}
        if (isinstance(declared, int) and len(patients) != declared) or (isinstance(declared, list) and patients != set(declared)):
            raise ValueError("HISTORICAL_PARTITION_MISMATCH")
    for q in outcomes:
        r = by_id[q["queryCaseId"]]
        if q["querySubjectId"] != r["subjectId"] or q["partition"] != r["partition"]:
            raise ValueError("CROSS_PARTITION_REFERENCE")
        held.add(r["subjectId"])
    if held & {r["subjectId"] for r in g}:
        raise ValueError("GALLERY_PATIENT_LEAKAGE")
    expected = [(q["caseId"], q["subjectId"], q["partition"], q["candidateCaseIds"]) for q in freeze["queries"]]
    actual = [(q["queryCaseId"], q["querySubjectId"], q["partition"], q["imageOrder"]) for q in outcomes]
    if expected != actual:
        raise ValueError("FROZEN_QUERY_OR_POOL_MISMATCH")
    # Reuse the historical audit to verify all 200 score/RRF reproductions and the pending queue.
    from scripts.audit_lidc_ranking import audit
    audit(diagnostics, read(paths["queue"]), gallery)
    return freeze, diagnostics, gallery, records, paths
