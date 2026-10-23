"""Convert validated IDC CT/mask objects into RAG candidate assets.

This command creates HU volumes, aligned binary masks, bounding boxes and a
pending-review candidate manifest.  It never changes the active corpus.  The
mask source is the Lung-Fused-CT-Pathology majority-vote export; its DICOM
objects are single-frame images labelled ``SEG``, so the validator's geometry
result is carried into the candidate record.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sys
from pathlib import Path
from typing import Any

import numpy as np
import pydicom


def _position(ds: Any) -> tuple[float, float, float]:
    return tuple(np.round(np.asarray(ds.ImagePositionPatient, dtype=float), 4))


def _digest(volume: np.ndarray, mask: np.ndarray, metadata: dict[str, Any]) -> str:
    digest = hashlib.sha256()
    digest.update(volume.tobytes())
    digest.update(mask.tobytes())
    digest.update(json.dumps(metadata["affineLps"], sort_keys=True).encode())
    return digest.hexdigest()


def prepare_case(case_dir: Path, output_root: Path, service_root: Path, validation: dict[str, Any]) -> dict[str, Any]:
    sys.path.insert(0, str(service_root))
    from lesion.dicom import build_volume

    patient = case_dir.name
    ct_items = [(pydicom.dcmread(path), path) for path in sorted((case_dir / "ct").glob("*.dcm"))]
    seg_items = [(pydicom.dcmread(path), path) for path in sorted((case_dir / "seg").glob("*.dcm"))]
    volume, metadata = build_volume(ct_items)
    ct_by_uid = {str(ds.SOPInstanceUID): ds for ds, _ in ct_items}
    seg_by_position = {_position(ds): (ds, path) for ds, path in seg_items}
    mask = np.zeros(volume.shape, dtype=np.uint8)
    seg_uids: list[str] = []
    background_values: set[int] = set()
    for z, uid in enumerate(metadata["sourceInstances"]):
        ct_ds = ct_by_uid[uid]
        item = seg_by_position.get(_position(ct_ds))
        if item is None:
            raise ValueError(f"{patient}: no mask for CT position {_position(ct_ds)}")
        seg_ds, _ = item
        pixels = seg_ds.pixel_array
        values, counts = np.unique(pixels, return_counts=True)
        background = int(values[int(np.argmax(counts))])
        background_values.add(background)
        mask[:, :, z] = (pixels != background).T.astype(np.uint8)
        seg_uids.append(str(seg_ds.SOPInstanceUID))
    if not np.any(mask):
        raise ValueError(f"{patient}: aligned mask is empty")
    coords = np.argwhere(mask > 0)
    mins = coords.min(axis=0).astype(int)
    maxs = (coords.max(axis=0) + 1).astype(int)
    box = [int(v) for v in (*mins, *maxs)]
    clinical = json.loads((case_dir / "source-record.json").read_text(encoding="utf-8"))["clinical"]
    destination = output_root / patient
    destination.mkdir(parents=True, exist_ok=True)
    metadata.update({
        "id": patient,
        "sourcePatientId": patient,
        "sourceInstances": metadata["sourceInstances"],
        "sourceSegInstances": seg_uids,
        "maskBackgroundValues": sorted(background_values),
        "maskEncoding": validation["maskEncoding"],
        "sourceCollection": "lung_fused_ct_pathology",
        "technicalValidationStatus": validation["status"],
    })
    metadata["digest"] = _digest(volume, mask, metadata)
    np.save(destination / "volume.npy", volume, allow_pickle=False)
    np.save(destination / "mask.npy", mask, allow_pickle=False)
    (destination / "metadata.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    excerpt = {
        "dicom_patient_id": clinical.get("dicom_patient_id"),
        "nodule_location": clinical.get("nodule_location"),
        "ct_nodule_size_mm": clinical.get("ct_nodule_size_mm"),
        "ct_nodule_solid_component_mm": clinical.get("ct_nodule_solid_component_mm"),
        "ct_nodule_volume_ml": clinical.get("ct_nodule_volume_ml"),
        "ct_slicethicknessmm": clinical.get("ct_slicethicknessmm"),
        "invasive_adenocarcinoma": clinical.get("invasive_adenocarcinoma"),
        "ct_nodule_to_histology_nodule_dice_overlap": clinical.get("ct_nodule_to_histology__nodule_dice_overlap_"),
    }
    return {
        "evidenceId": f"IDC-{patient}-nodule-v1",
        "caseId": patient,
        "historicalLesionId": f"{patient}-nodule-1",
        "subjectId": patient,
        "split": "pending_review",
        "association": "LESION",
        "evidenceType": "PATHOLOGY",
        "diseaseCategory": "LUNG_ADENOCARCINOMA_INVASIVE",
        "source": "https://api.imaging.datacommons.cancer.gov/v3/collections/lung_fused_ct_pathology",
        "version": "IDC-v3-lung_fused_ct_pathology",
        "excerpt": "IDC clinical table row (原始字段，待医生 ROI 审核): " + json.dumps(excerpt, ensure_ascii=False, separators=(",", ":")),
        "reviewedBy": "",
        "matchedBy": f"validate_idc_series.py: {validation['matchedPositions']}/{validation['ctSlices']} positions; mask foreground {validation['maskNonzeroVoxels']} voxels",
        "clinicalReviewStatus": "PENDING_DOCTOR_ROI",
        "clinicalAttributes": excerpt,
        "originalAttributes": [
            {"name": "Diameter", "value": str(clinical.get("ct_nodule_size_mm", ""))},
            {"name": "Solid component", "value": str(clinical.get("ct_nodule_solid_component_mm", ""))},
            {"name": "Texture", "value": "part-solid derived from source CT nodule size and solid component; pending qualified review"},
            {"name": "Slice thickness", "value": str(clinical.get("ct_slicethicknessmm", ""))},
        ],
        "volumePath": str((destination / "volume.npy").resolve()),
        "metadataPath": str((destination / "metadata.json").resolve()),
        "maskPath": str((destination / "mask.npy").resolve()),
        "box": box,
        "sourceManifestPath": str((case_dir / "source-record.json").resolve()),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--validation", required=True, type=Path)
    parser.add_argument("--service-root", required=True, type=Path)
    args = parser.parse_args()
    validation = json.loads(args.validation.read_text(encoding="utf-8"))
    validation_by_patient = {row["patientId"]: row for row in validation["records"]}
    if validation.get("matchedCases") != len(validation_by_patient):
        raise ValueError("all cases must pass technical validation before preparation")
    candidates = []
    for case_dir in sorted(args.root.glob("LungFCP-*")):
        if case_dir.is_dir():
            candidates.append(prepare_case(case_dir, args.output, args.service_root, validation_by_patient[case_dir.name]))
    if len(candidates) != len(validation_by_patient):
        raise ValueError("case and validation counts differ")
    args.output.mkdir(parents=True, exist_ok=True)
    (args.output / "candidate-manifest.json").write_text(json.dumps(candidates, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"candidates": len(candidates), "output": str(args.output)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
