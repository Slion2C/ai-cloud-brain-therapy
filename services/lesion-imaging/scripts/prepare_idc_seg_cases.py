"""Prepare candidate volumes from standard DICOM SEG objects."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Any

import numpy as np
import pydicom


def _box_for_center(mask: np.ndarray, row: dict[str, Any]) -> tuple[list[int], int, bool]:
    coords = np.argwhere(mask > 0)
    try:
        x_text, y_text = str(row["nodule_center_xy_position"]).split(",")[:2]
        center = np.asarray([float(x_text), float(y_text)], dtype=float)
        distances = np.sum((coords[:, :2].astype(float) - center) ** 2, axis=1)
        selected = coords[distances <= 80**2]
        if len(selected) < 20:
            selected = coords[np.argsort(distances)[:max(20, min(len(coords), 5000))]]
            fallback = True
        else:
            fallback = False
    except (KeyError, TypeError, ValueError):
        selected = coords
        fallback = True
    mins = selected.min(axis=0).astype(int)
    maxs = (selected.max(axis=0) + 1).astype(int)
    return [int(v) for v in (*mins, *maxs)], int(len(selected)), fallback


def prepare(case_dir: Path, output_root: Path, service_root: Path, validation: dict[str, Any]) -> list[dict[str, Any]]:
    sys.path.insert(0, str(service_root))
    from lesion.dicom import build_volume

    patient = case_dir.name
    ct_items = [(pydicom.dcmread(path), path) for path in sorted((case_dir / "ct").glob("*.dcm"))]
    volume, metadata = build_volume(ct_items)
    z_by_uid = {uid: z for z, uid in enumerate(metadata["sourceInstances"])}
    seg = pydicom.dcmread(sorted((case_dir / "seg").glob("*.dcm"))[0])
    pixels = seg.pixel_array
    mask = np.zeros(volume.shape, dtype=np.uint8)
    segment_numbers: set[int] = set()
    source_uids: set[str] = set()
    for frame_index, frame in enumerate(seg.PerFrameFunctionalGroupsSequence):
        segment_number = int(frame.SegmentIdentificationSequence[0].ReferencedSegmentNumber)
        segment_numbers.add(segment_number)
        source_uid = str(frame.DerivationImageSequence[0].SourceImageSequence[0].ReferencedSOPInstanceUID)
        source_uids.add(source_uid)
        if segment_number != 2 or source_uid not in z_by_uid:
            continue
        mask[:, :, z_by_uid[source_uid]] |= (pixels[frame_index] > 0).T.astype(np.uint8)
    if not np.any(mask):
        raise ValueError(f"{patient}: Nodule segment is empty")
    source = json.loads((case_dir / "source-record.json").read_text(encoding="utf-8"))
    clinical_rows = source["clinicalRows"]
    destination = output_root / patient
    destination.mkdir(parents=True, exist_ok=True)
    metadata.update({
        "id": patient,
        "sourcePatientId": patient,
        "sourceSegInstances": [str(seg.SOPInstanceUID)],
        "segSourceCTInstances": sorted(source_uids),
        "segmentNumbers": sorted(segment_numbers),
        "maskEncoding": "DICOM_SEG_SEGMENT_2_NODULE",
        "technicalValidationStatus": validation["status"],
        "sourceCollection": "spie_aapm_lung_ct_challenge",
    })
    np.save(destination / "volume.npy", volume, allow_pickle=False)
    np.save(destination / "mask.npy", mask, allow_pickle=False)
    (destination / "metadata.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    candidates = []
    for row in clinical_rows:
        box, selected_voxels, centerFallback = _box_for_center(mask, row)
        diagnosis = str(row.get("final_diagnosis", "UNSPECIFIED")).strip().upper().replace(" ", "_")
        excerpt = {"patient": patient, "finalDiagnosis": row.get("final_diagnosis"), "noduleNumber": row.get("nodule_number"), "centerXY": row.get("nodule_center_xy_position"), "centerImage": row.get("nodule_center_image")}
        nodule = str(row.get("nodule_number", "1"))
        candidates.append({
        "evidenceId": f"IDC-SPIE-{patient}-nodule-{nodule}-v1",
        "caseId": f"{patient}-nodule-{nodule}",
        "historicalLesionId": f"{patient}-nodule-{nodule}",
        "subjectId": patient,
        "split": "pending_review",
        "association": "LESION",
        "evidenceType": "REPORT_DIAGNOSIS",
        "diseaseCategory": diagnosis,
        "source": "https://api.imaging.datacommons.cancer.gov/v3/collections/spie_aapm_lung_ct_challenge",
        "version": "IDC-v3-spie_aapm_lung_ct_challenge",
        "excerpt": "IDC challenge clinical table row(s), 原始字段，待医生 ROI 审核: " + json.dumps(excerpt, ensure_ascii=False, separators=(",", ":")),
        "reviewedBy": "",
        "matchedBy": f"validate_idc_seg.py: {validation['frameSourceInstances']} CT references; segment 2 Nodule",
        "clinicalReviewStatus": "PENDING_DOCTOR_ROI",
        "clinicalAttributes": excerpt,
        "originalAttributes": [{"name": "Nodule count in clinical rows", "value": str(len(clinical_rows))}, {"name": "Texture", "value": "PENDING_REVIEW"}],
        "volumePath": str((destination / "volume.npy").resolve()),
        "metadataPath": str((destination / "metadata.json").resolve()),
        "maskPath": str((destination / "mask.npy").resolve()),
        "box": box,
        "patientHasMultipleLesions": len(clinical_rows) > 1,
        "centerSelectionFallback": centerFallback,
        "selectedMaskVoxels": selected_voxels,
        "sourceManifestPath": str((case_dir / "source-record.json").resolve()),
        })
    return candidates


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
        raise ValueError("all standard SEG cases must pass reference validation")
    candidates = [candidate for case_dir in sorted(args.root.glob("LUNGx-*")) if case_dir.is_dir() for candidate in prepare(case_dir, args.output, args.service_root, validation_by_patient[case_dir.name])]
    args.output.mkdir(parents=True, exist_ok=True)
    (args.output / "candidate-manifest.json").write_text(json.dumps(candidates, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"candidates": len(candidates), "subjects": len({row["subjectId"] for row in candidates}), "multiLesionSubjects": len({row["subjectId"] for row in candidates if row["patientHasMultipleLesions"]})}, ensure_ascii=False))


if __name__ == "__main__":
    main()
