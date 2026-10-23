"""Re-crop already staged LIDC ROIs with the fixed-FOV pipeline into a separate directory.

Boxes, partitions and patient isolation are copied from the v2 manifest unchanged; only the encoder
input images differ, so rankings of the two pipelines are directly comparable. The v2 staging and
the active index are never modified.
"""
from __future__ import annotations

import argparse
import base64
import json
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
import pydicom

from lesion.algorithms import FOV_PIPELINE_VERSION, fov_crops
from lesion.dicom import build_volume
from lesion.lidc_staging import sha256_file
from scripts.evaluate_luna_fold import find_series
from scripts.stage_lidc_rois import write_json


def restage_patient(job):
    patient, rows, ct_root, output = job
    geometry = json.loads(Path(rows[0]["geometryPath"]).read_text())
    _, files = find_series(ct_root, patient, geometry["seriesInstanceUID"])
    volume, metadata = build_volume([(pydicom.dcmread(p, force=False), p) for p in files])
    if list(volume.shape) != list(geometry["shape"]) or not np.allclose(metadata["affineLps"], geometry["affineLps"]):
        raise ValueError(f"{patient}: rebuilt geometry differs from v2 staging")
    result = []
    for row in rows:
        lesion_dir = Path(output)/patient/Path(row["maskPath"]).parent.name
        lesion_dir.mkdir(parents=True, exist_ok=True)
        records = []
        for image in fov_crops(volume, row["box"], row["spacing"]):
            entry = {"slice": image["slice"], "sourceSOPInstanceUID": metadata["sourceInstances"][image["slice"]]}
            for scale in ("tight", "context"):
                path = lesion_dir/f"{image['slice']:04d}-{scale}.png"
                path.write_bytes(base64.b64decode(image[scale].split(",", 1)[1]))
                entry[scale+"Path"], entry[scale+"SHA256"] = str(path), sha256_file(path)
            records.append(entry)
        if [r["slice"] for r in records] != [r["slice"] for r in row["images"]]:
            raise ValueError(f"{row['caseId']}: representative slices changed")
        result.append({**row, "images": records, "pipeline": FOV_PIPELINE_VERSION,
                       "sourcePipelineManifestRow": row["pipeline"]})
    return result


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--manifest", type=Path, required=True, help="v2 candidate-manifest.json")
    p.add_argument("--ct-root", required=True)
    p.add_argument("--output", type=Path, required=True)
    p.add_argument("--workers", type=int, default=16)
    a = p.parse_args()
    rows = json.loads(a.manifest.read_text(encoding="utf-8"))
    by_patient = {}
    for row in rows:
        by_patient.setdefault(row["subjectId"], []).append(row)
    a.output.mkdir(parents=True, exist_ok=True)
    jobs = [(patient, group, a.ct_root, str(a.output)) for patient, group in sorted(by_patient.items())]
    restaged = []
    with ProcessPoolExecutor(a.workers) as pool:
        for i, part in enumerate(pool.map(restage_patient, jobs), 1):
            restaged.extend(part)
            if i % 50 == 0 or i == len(jobs):
                print(json.dumps({"patients": i, "total": len(jobs), "lesions": len(restaged)}), flush=True)
    order = {row["caseId"]: i for i, row in enumerate(rows)}
    restaged.sort(key=lambda row: order[row["caseId"]])
    write_json(a.output/"candidate-manifest.json", restaged)
    write_json(a.output/"restage-report.json", {"pipeline": FOV_PIPELINE_VERSION, "lesions": len(restaged),
               "sourceManifestSHA256": sha256_file(a.manifest), "technicalOnly": True, "activeIndexModified": False})


if __name__ == "__main__":
    main()
