"""Bounded original-query CUDA generation and source-bound private caches."""
from __future__ import annotations

import math
import os
from pathlib import Path
import shutil
import subprocess
import time

from aic_p0.core import digest, file_sha, now, read, within, write
from .smoke_inputs import sources_for_rois, validate_inputs
from .smoke_probe import validate_probe


def prepare(root, source_manifest, source_root, output):
    from .workflow import load
    run, cohort = load(root)
    output, source_root = Path(output), Path(source_root).resolve()
    if output.exists():
        raise ValueError("NEW_BATCH_INPUT_DIRECTORY_REQUIRED")
    config = {"schema": "aic-p1-batch-inputs-v1", "runId": run["runId"],
              "bindingSha256": run["bindingSha256"], "modelRevision": run["versions"]["models"]["encoder"],
              "preprocessing": run["versions"]["preprocessing"],
              "rois": [{"queryId": q["queryId"], "caseId": q["caseId"], "sourceSha256": q["sourceSha256"]}
                       for q in cohort["queries"]], "endpoint": "http://127.0.0.1:18199/gpu/encode"}
    sources = sources_for_rois(run, cohort, config, source_manifest)
    # Check every source before creating the new private input directory.
    for source in sources:
        for image in source["images"]:
            for scale in ("tight", "context"):
                if file_sha(within(source_root, image[scale + "Path"])) != image[scale + "SHA256"]:
                    raise ValueError("BATCH_SOURCE_IMAGE_TAMPERED")
    output.mkdir(parents=True, mode=0o700)
    receipts = []
    for index, (source, roi) in enumerate(zip(sources, config["rois"])):
        images = []
        for n, image in enumerate(source["images"]):
            item = {}
            for scale in ("tight", "context"):
                src = within(source_root, image[scale + "Path"])
                name = f"roi-{index}-{n}-{scale}.png"
                shutil.copyfile(src, output / name)
                (output / name).chmod(0o600)
                sha = file_sha(output / name)
                if sha != image[scale + "SHA256"]:
                    raise ValueError("BATCH_INPUT_COPY_MISMATCH")
                item.update({scale: name, scale + "Sha256": sha})
                receipts.append({"file": name, "sha256": sha, "sourcePathSha256": digest(str(src))})
            images.append(item)
        payload = {"sourceSha256": roi["sourceSha256"], "modelRevision": config["modelRevision"],
                   "preprocessing": config["preprocessing"], "images": images}
        name = f"roi-{index}.json"
        write(output / name, payload, immutable=True)
        roi.update(input=name, inputSha256=file_sha(output / name))
    write(output / "source-manifest.json", sources, immutable=True)
    executable = Path(__file__).resolve().parents[1] / "aic_p1_gpu_adapter.py"
    shutil.copyfile(executable, output / "gpu-adapter.py")
    (output / "gpu-adapter.py").chmod(0o700)
    config.update(sourceManifest="source-manifest.json", sourceManifestSha256=file_sha(output / "source-manifest.json"),
                  executable="gpu-adapter.py", executableSha256=file_sha(output / "gpu-adapter.py"))
    write(output / "batch-inputs.json", config, immutable=True)
    validate(root, output / "batch-inputs.json")
    write(output / "batch-input-migration.json", {"runId": run["runId"], "bindingSha256": run["bindingSha256"],
                                                  "sourceManifestSha256": file_sha(source_manifest), "files": receipts,
                                                  "inputSetSha256": file_sha(output / "batch-inputs.json")}, immutable=True)
    return {"runId": run["runId"], "queryCount": len(sources), "imageFiles": len(receipts), "newModelCalls": 0}


def validate(root, inputs):
    from .workflow import load
    run, cohort = load(root)
    inputs = Path(inputs)
    config = read(inputs)
    if (config.get("schema") != "aic-p1-batch-inputs-v1" or config.get("runId") != run["runId"]
            or config.get("bindingSha256") != run["bindingSha256"]
            or config.get("modelRevision") != run["versions"]["models"]["encoder"]
            or config.get("preprocessing") != run["versions"]["preprocessing"]
            or config.get("endpoint") != "http://127.0.0.1:18199/gpu/encode"):
        raise ValueError("BATCH_INPUT_BINDING_MISMATCH")
    if [(r.get("queryId"), r.get("caseId")) for r in config["rois"]] != [(q["queryId"], q["caseId"]) for q in cohort["queries"]]:
        raise ValueError("BATCH_QUERY_ORDER_MISMATCH")
    for roi in config["rois"]:
        if file_sha(within(inputs.parent, roi["input"])) != roi["inputSha256"]:
            raise ValueError("BATCH_INPUT_TAMPERED")
    if file_sha(within(inputs.parent, config["executable"])) != config["executableSha256"]:
        raise ValueError("BATCH_ADAPTER_TAMPERED")
    validate_inputs(run, cohort, config, inputs.parent)
    return run, cohort, config


def validate_output(data, payload):
    vector, evidence = data.get("vector"), data.get("cudaEvidence", {})
    signature = digest([[i["tightSha256"], i["contextSha256"]] for i in payload["images"]])
    if (data.get("device") != "cuda" or data.get("executionMode") != "REAL_GPU_INFERENCE"
            or type(data.get("modelCallCount")) is not int or data["modelCallCount"] != 1
            or any(data.get(k) != payload[k] for k in ("sourceSha256", "modelRevision", "preprocessing"))
            or not isinstance(vector, list) or len(vector) != 1024
            or any(type(v) not in (float, int) or not math.isfinite(v) for v in vector) or not any(vector)
            or evidence.get("modelParameterDevice") != "cuda" or type(evidence.get("cudaForwardCalls")) is not int
            or evidence["cudaForwardCalls"] < 1 or evidence.get("inputSetSha256") != signature):
        raise ValueError("BATCH_CUDA_OUTPUT_INVALID")


def cached_outputs(cache_root, run):
    from .workflow import load
    if cache_root is None:
        return {}
    cache_root = Path(cache_root)
    old, _ = load(cache_root / "run", verify_tools=False)
    if any(old[k] != run[k] for k in ("cohortSha256", "gallerySha256", "candidatePoolSha256")):
        raise ValueError("BATCH_CACHE_COHORT_MISMATCH")
    smoke = read(cache_root / "run/infer-smoke.json")
    if smoke["status"] != "SUCCEEDED" or smoke["bindingSha256"] != old["bindingSha256"]:
        raise ValueError("BATCH_CACHE_NOT_ACCEPTED")
    adapter = read(cache_root / "input/adapter.json")
    hashes = read(cache_root / "private-files-sha256.json")["files"]
    result = {}
    for attempt in smoke["attempts"]:
        if attempt["status"] != "SUCCEEDED":
            continue
        roi = adapter["rois"][attempt["roi"]]
        relative = f"run/smoke-output/{attempt['roi']}-{attempt['attempt']}.json"
        path = within(cache_root, relative)
        if file_sha(path) != hashes.get(relative):
            raise ValueError("BATCH_CACHE_OUTPUT_TAMPERED")
        result[roi["caseId"]] = {"path": path, "bindingSha256": old["bindingSha256"], "runId": old["runId"]}
    return result


def infer(root, inputs, gpu_probe, cache_root=None):
    from aic_p0.workflow import exclusive
    root, inputs = Path(root), Path(inputs)
    with exclusive(root):
        run, cohort, config = validate(root, inputs)
        if (root / "batch-inference.json").exists():
            return read(root / "batch-inference.json")
        probe = read(gpu_probe)
        validate_probe(probe, run, file_sha(inputs))
        cache = cached_outputs(cache_root, run)
        attempts, rows, consecutive_failures = [], [], 0
        for index, roi in enumerate(config["rois"]):
            payload = read(within(inputs.parent, roi["input"]))
            entry = {"queryId": roi["queryId"], "caseId": roi["caseId"], "sourceSha256": roi["sourceSha256"],
                     "status": "NOT_DISPATCHED", "output": None}
            destination = root / "batch-output" / f"{index}.json"
            if roi["caseId"] in cache:
                item = cache[roi["caseId"]]
                data = read(item["path"])
                validate_output(data, payload)
                write(destination, data, immutable=True)
                entry.update(status="CACHE_REUSED", output=str(destination.relative_to(root)),
                             outputSha256=file_sha(destination), cacheRunId=item["runId"],
                             cacheBindingSha256=item["bindingSha256"])
                consecutive_failures = 0
            elif consecutive_failures < 2:
                for n in (1, 2):
                    validate_probe(probe, run, file_sha(inputs))
                    record = root / "batch-attempts" / f"{index}-{n}.json"
                    output = root / "batch-attempt-output" / f"{index}-{n}.json"
                    if record.exists():
                        receipt = read(record)
                    else:
                        receipt = {"queryIndex": index, "attempt": n, "bindingSha256": run["bindingSha256"],
                                   "status": "DISPATCHED_OUTCOME_UNKNOWN", "newModelCalls": None, "createdAt": now()}
                        write(root / "batch-dispatch-intents" / record.name, receipt, immutable=True)
                        write(record, receipt, immutable=True)
                        start = time.monotonic()
                        try:
                            process = subprocess.run([str(within(inputs.parent, config["executable"])),
                                                      "--input", str(within(inputs.parent, roi["input"])),
                                                      "--output", str(output)], capture_output=True, timeout=120,
                                                     env={**os.environ, "AIC_P1_GPU_URL": config["endpoint"]})
                            if process.returncode:
                                raise ValueError("BATCH_ADAPTER_FAILED")
                            validate_output(read(output), payload)
                            receipt.update(status="SUCCEEDED", newModelCalls=1)
                        except (ValueError, KeyError, TypeError, OSError, subprocess.TimeoutExpired) as error:
                            receipt.update(status="FAILED", errorType=type(error).__name__)
                        receipt["seconds"] = time.monotonic() - start
                        write(record, receipt)
                    attempts.append(receipt)
                    if receipt["status"] == "SUCCEEDED":
                        data = read(output)
                        validate_output(data, payload)
                        write(destination, data, immutable=True)
                        entry.update(status="SUCCEEDED", output=str(destination.relative_to(root)), outputSha256=file_sha(destination))
                        consecutive_failures = 0
                        break
                    consecutive_failures += 1
                    entry["status"] = "FAILED"
            rows.append(entry)
        complete = sum(row["status"] in {"SUCCEEDED", "CACHE_REUSED"} for row in rows)
        receipt = {"schema": "aic-p1-batch-inference-v1", "runId": run["runId"], "bindingSha256": run["bindingSha256"],
                   "status": "SUCCEEDED" if complete == len(rows) else "BLOCKED", "queryCount": len(rows),
                   "completedQueries": complete, "pendingQueries": len(rows) - complete,
                   "cacheReused": sum(r["status"] == "CACHE_REUSED" for r in rows), "dispatchAttempts": len(attempts),
                   "newModelCalls": sum(r["newModelCalls"] for r in attempts) if all(r["newModelCalls"] is not None for r in attempts) else None,
                   "executionMode": "REAL_GPU_INFERENCE", "concurrency": 1, "timeoutSeconds": 120,
                   "maxAttemptsPerRoi": 2, "rows": rows, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None}
        write(root / "batch-inference.json", receipt, immutable=True)
        return receipt


def export_assets(root, index, gallery, output):
    """Materialize verified query vectors and full-gallery image rankings on GPU host."""
    import faiss
    import numpy as np
    from aic_p1_research_gpu import bind_index
    from .workflow import load

    root, output = Path(root), Path(output)
    run, cohort = load(root)
    receipt = read(root / "batch-inference.json")
    if (receipt.get("status") != "SUCCEEDED" or receipt.get("bindingSha256") != run["bindingSha256"]
            or [r["queryId"] for r in receipt["rows"]] != [q["queryId"] for q in cohort["queries"]]):
        raise ValueError("COMPLETE_BOUND_BATCH_REQUIRED")
    if output.exists():
        raise ValueError("NEW_BATCH_ASSET_DIRECTORY_REQUIRED")
    config = read(root.parent / "input/batch-inputs.json")
    vectors = []
    for row, roi in zip(receipt["rows"], config["rois"]):
        path = within(root, row["output"])
        if file_sha(path) != row["outputSha256"]:
            raise ValueError("BATCH_OUTPUT_TAMPERED")
        data = read(path)
        validate_output(data, read(within(root.parent / "input", roi["input"])))
        vectors.append(data["vector"])
    vectors = np.asarray(vectors, dtype=np.float32)
    if vectors.shape != (100, 1024):
        raise ValueError("ORIGINAL100_VECTOR_SHAPE_REQUIRED")
    index_binding = bind_index(run, cohort, index, gallery)
    frozen_index = faiss.deserialize_index(np.frombuffer(Path(index).read_bytes(), dtype=np.uint8))
    scores, indices = frozen_index.search(vectors, frozen_index.ntotal)
    output.mkdir(parents=True, mode=0o700)
    np.save(output / "original100-query-vectors.npy", vectors, allow_pickle=False)
    (output / "original100-query-vectors.npy").chmod(0o600)
    mapping = [{k: q[k] for k in ("queryId", "caseId", "subjectId", "partition", "sourceSha256")}
               for q in cohort["queries"]]
    write(output / "original100-rows.json", mapping, immutable=True)
    rankings, diagnostics = [], []
    for n, query in enumerate(cohort["queries"]):
        pairs = [(cohort["gallery"][int(i)]["caseId"], float(s)) for i, s in zip(indices[n], scores[n])]
        order = [case_id for case_id, _ in sorted(pairs, key=lambda item: (-item[1], item[0]))]
        if len(set(order)) != len(cohort["gallery"]):
            raise ValueError("FULL_GALLERY_RANKING_INCOMPLETE")
        rankings.append({"queryId": query["queryId"], "ranking": order})
        pool = set(query["pool"])
        reranked = [c for c in order if c in pool]
        diagnostics.append({"queryId": query["queryId"], "rerankedFrozenPool": reranked,
                            "topKOverlap": {str(k): len(set(reranked[:k]) & set(query["pool"][:k])) / k
                                            for k in (1, 5, 10, 50)}})
    write(output / "image-full-gallery.json", {"schema": "aic-p1-ranking-export-v1", "methodId": "image",
                                                 "scope": "full_gallery", "rows": rankings}, immutable=True)
    write(output / "generation-provenance.json", {"runId": run["runId"], "bindingSha256": run["bindingSha256"],
          "batchReceiptSha256": file_sha(root / "batch-inference.json"), "indexBinding": index_binding,
          "modelRevision": run["versions"]["models"]["encoder"], "preprocessing": run["versions"]["preprocessing"],
          "queryVectorSha256": file_sha(output / "original100-query-vectors.npy"),
          "rowMappingSha256": file_sha(output / "original100-rows.json"), "rows": receipt["rows"]}, immutable=True)
    write(output / "fixed-pool-diagnostics.json", {"fixedScoresReplaced": False, "rows": diagnostics}, immutable=True)
    entries = [{"id": "original100_query_vectors", "kind": "query_vectors", "numeric": True,
                "path": "original100-query-vectors.npy", "shape": [100, 1024], "rowMappingPath": "original100-rows.json",
                "rowMappingSha256": file_sha(output / "original100-rows.json")},
               {"id": "image_full_gallery_ranking", "kind": "ranking_export", "numeric": False,
                "path": "image-full-gallery.json", "methodId": "image", "scope": "full_gallery"}]
    for entry in entries:
        entry.update(sha256=file_sha(output / entry["path"]), protocol="original100",
                     modelRevision=run["versions"]["models"]["encoder"], preprocessing=run["versions"]["preprocessing"])
    write(output / "asset-manifest.json", {"schema": "aic-p1-asset-manifest-v1", "assets": entries}, immutable=True)
    return {"status": "EXPORTED", "queryCount": 100, "dimension": 1024,
            "galleryRows": frozen_index.ntotal, "fixedPoolScoresReplaced": False,
            "cacheReused": receipt["cacheReused"], "newModelCalls": receipt["newModelCalls"],
            "clinicalStatus": "UNSCORABLE"}
