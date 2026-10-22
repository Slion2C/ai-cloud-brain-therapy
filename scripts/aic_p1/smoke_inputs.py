"""Frozen representative-input checks and private, copy-only preparation."""
from __future__ import annotations

from pathlib import Path
import shutil

from aic_p0.core import digest, file_sha, read, within, write
from aic_p1_gpu_adapter import _load_input


def sources_for_rois(run, cohort, config, manifest):
    sources = read(manifest)
    if not isinstance(sources, list) or any(not isinstance(s, dict) for s in sources):
        raise ValueError("SMOKE_SOURCE_MANIFEST_INVALID")
    indexed = {s["caseId"]: s for s in sources}
    if len(indexed) != len(sources):
        raise ValueError("DUPLICATE_SOURCE_CASE")
    queries = {s["caseId"]: s for s in cohort["queries"]}
    subjects, selected = set(), []
    for roi in config["rois"]:
        row, source = queries.get(roi["caseId"]), indexed.get(roi["caseId"])
        if (not row or not source or row.get("authorized") is not True
                or row.get("revoked") is not False or source.get("revoked", False) is not False
                or digest(source) != row["sourceSha256"] or roi["sourceSha256"] != row["sourceSha256"]):
            raise ValueError("SMOKE_ROI_SOURCE_INVALID")
        if (not row.get("subjectId") or row["subjectId"] in subjects
                or any(not row.get(k) or row[k] != source.get(k)
                       for k in ("subjectId", "partition", "evidenceId"))):
            raise ValueError("SMOKE_PATIENT_OR_PARTITION_MISMATCH")
        subjects.add(row["subjectId"])
        if source.get("pipeline") != run["versions"]["preprocessing"]:
            raise ValueError("SMOKE_PREPROCESSING_MISMATCH")
        images = source.get("images")
        if not isinstance(images, list) or not 1 <= len(images) <= 3:
            raise ValueError("SMOKE_FROZEN_IMAGES_INVALID")
        selected.append(source)
    return selected


def validate_inputs(run, cohort, config, adapter_dir):
    manifest = within(adapter_dir, config["sourceManifest"])
    if file_sha(manifest) != config["sourceManifestSha256"]:
        raise ValueError("SMOKE_SOURCE_MANIFEST_TAMPERED")
    sources = sources_for_rois(run, cohort, config, manifest)
    for roi, source in zip(config["rois"], sources):
        input_path = within(adapter_dir, roi["input"])
        payload, _ = _load_input(input_path)
        if (payload["sourceSha256"] != roi["sourceSha256"]
                or payload["modelRevision"] != config["modelRevision"]
                or payload["preprocessing"] != config["preprocessing"]):
            raise ValueError("SMOKE_INPUT_BINDING_MISMATCH")
        expected = [(s["tightSHA256"], s["contextSHA256"]) for s in source["images"]]
        actual = [(s["tightSha256"], s["contextSha256"]) for s in payload["images"]]
        # Compare the ordered pairs, not just their count or individual filenames.
        if actual != expected or len(set(actual)) != len(actual):
            raise ValueError("FROZEN_REPRESENTATIVE_SLICES_MISMATCH")
    return {"roiCount": len(sources), "representativeSlices": [len(s["images"]) for s in sources]}


def prepare(root, source_manifest, source_root, case_ids, output,
            endpoint="http://127.0.0.1:18097/gpu/encode"):
    from .workflow import load

    run, cohort = load(Path(root))
    source_manifest, source_root, output = Path(source_manifest), Path(source_root).resolve(), Path(output)
    if output.exists():
        raise ValueError("NEW_SMOKE_INPUT_DIRECTORY_REQUIRED")
    if len(case_ids) != 2 or len(set(case_ids)) != 2:
        raise ValueError("TWO_DISTINCT_AUTHORIZED_ROIS_REQUIRED")
    queries = {s["caseId"]: s for s in cohort["queries"]}
    config = {"rois": [{"caseId": c, "sourceSha256": queries.get(c, {}).get("sourceSha256")}
                       for c in case_ids]}
    sources = sources_for_rois(run, cohort, config, source_manifest)
    copies, inputs = [], []
    for index, source in enumerate(sources):
        images = []
        for n, image in enumerate(source["images"]):
            item = {}
            for scale in ("tight", "context"):
                path = within(source_root, image[scale + "Path"])
                expected = image[scale + "SHA256"]
                if not path.is_file() or file_sha(path) != expected:
                    raise ValueError("SMOKE_SOURCE_IMAGE_TAMPERED")
                name = f"roi-{index}-{n}-{scale}.png"
                copies.append((path, name, expected))
                item.update({scale: name, scale + "Sha256": expected})
            images.append(item)
        inputs.append({"sourceSha256": digest(source), "modelRevision": run["versions"]["models"]["encoder"],
                       "preprocessing": run["versions"]["preprocessing"], "images": images})
    output.mkdir(parents=True, mode=0o700)
    receipts = []
    for path, name, expected in copies:
        target = output / name
        shutil.copyfile(path, target)
        target.chmod(0o600)
        if file_sha(target) != expected:
            raise ValueError("SMOKE_INPUT_COPY_HASH_MISMATCH")
        receipts.append({"file": name, "sha256": expected, "sourcePathSha256": digest(str(path))})
    # Retain the canonical records whose digests are frozen in the cohort.
    write(output / "source-manifest.json", sources, immutable=True)
    rois = []
    for index, (source, payload) in enumerate(zip(sources, inputs)):
        name = f"roi-{index}.json"
        write(output / name, payload, immutable=True)
        rois.append({"caseId": source["caseId"], "sourceSha256": digest(source),
                     "input": name, "inputSha256": file_sha(output / name)})
    config.update(rois=rois, sourceManifest="source-manifest.json",
                  sourceManifestSha256=file_sha(output / "source-manifest.json"),
                  modelRevision=run["versions"]["models"]["encoder"],
                  preprocessing=run["versions"]["preprocessing"])
    counts = validate_inputs(run, cohort, config, output)
    write(output / "input-binding.json", config, immutable=True)
    executable = Path(__file__).resolve().parents[1] / "aic_p1_gpu_adapter.py"
    target = output / "gpu-adapter.py"
    shutil.copyfile(executable, target)
    target.chmod(0o700)
    if file_sha(target) != file_sha(executable):
        raise ValueError("SMOKE_ADAPTER_COPY_HASH_MISMATCH")
    adapter = {**config, "schema": "aic-p1-gpu-adapter-v2", "bindingSha256": run["bindingSha256"],
               "executable": target.name, "executableSha256": file_sha(target),
               "endpoint": endpoint}
    write(output / "adapter.json", adapter, immutable=True)
    receipt = {"schema": "aic-p1-smoke-input-migration-v1", "runId": run["runId"],
               "bindingSha256": run["bindingSha256"], "sourceManifestSha256": file_sha(source_manifest),
               "files": receipts, "inputsSha256": file_sha(output / "input-binding.json"),
               "adapterSha256": file_sha(output / "adapter.json"), **counts,
               "newModelCalls": 0, "clinicalStatus": "UNSCORABLE"}
    write(output / "input-migration.json", receipt, immutable=True)
    return {k: receipt[k] for k in ("runId", "bindingSha256", "roiCount", "representativeSlices",
                                   "newModelCalls", "clinicalStatus")}
