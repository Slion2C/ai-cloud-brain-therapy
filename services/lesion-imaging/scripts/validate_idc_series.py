"""Validate IDC CT and majority-vote mask series before ROI extraction.

The Lung-Fused-CT-Pathology export labels the mask objects ``Modality=SEG``
but stores one single-frame CT Image Storage object per slice, without a
standard DICOM SEG reference sequence.  This validator therefore requires
same-patient geometry and a one-to-one ImagePositionPatient mapping; it
does not guess associations from filenames.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

import numpy as np
import pydicom


def _read(directory: Path) -> list[tuple[Path, Any]]:
    paths = sorted(directory.glob("*.dcm"))
    if not paths:
        raise ValueError(f"no DICOM objects in {directory}")
    return [(path, pydicom.dcmread(path)) for path in paths]


def _values(ds: Any, name: str, length: int) -> np.ndarray:
    value = np.asarray(getattr(ds, name), dtype=float)
    if value.shape != (length,):
        raise ValueError(f"{name} is not a {length}-vector")
    return value


def validate_case(case_dir: Path) -> dict[str, Any]:
    ct = _read(case_dir / "ct")
    seg = _read(case_dir / "seg")
    errors: list[str] = []
    ct0 = ct[0][1]
    seg0 = seg[0][1]
    for label, items in (("ct", ct), ("seg", seg)):
        for path, ds in items:
            if str(ds.get("PatientID", "")) != str(ct0.get("PatientID", "")):
                errors.append(f"{label} patient mismatch: {path.name}")
            if label == "ct" and str(ds.get("StudyInstanceUID", "")) != str(ct0.get("StudyInstanceUID", "")):
                errors.append(f"{label} study mismatch: {path.name}")
    if str(ct0.get("Modality", "")) != "CT":
        errors.append("CT directory contains a non-CT modality")
    if str(seg0.get("Modality", "")) != "SEG":
        errors.append("mask directory does not declare Modality=SEG")
    if str(seg0.get("SeriesDescription", "")) != "Nodule Segmentation from majority voting based on 3 rater manual":
        errors.append("mask series description is not the expected majority-vote source")
    if str(seg0.get("SOPClassUID", "")) == "1.2.840.10008.5.1.4.1.1.66.4":
        encoding = "DICOM_SEG"
    else:
        encoding = "SINGLE_FRAME_DICOM_IMAGE_MASK"

    ct_uids = {str(ds.get("SOPInstanceUID", "")) for _, ds in ct}
    seg_uids = {str(ds.get("SOPInstanceUID", "")) for _, ds in seg}
    if len(ct_uids) != len(ct) or len(seg_uids) != len(seg):
        errors.append("duplicate SOPInstanceUID")
    try:
        orientation = _values(ct0, "ImageOrientationPatient", 6)
        normal = np.cross(orientation[:3], orientation[3:])
        ct_positions = {}
        for path, ds in ct:
            position = tuple(np.round(_values(ds, "ImagePositionPatient", 3), 4))
            if position in ct_positions:
                errors.append(f"duplicate CT position: {position}")
            ct_positions[position] = (path, ds)
        matched = 0
        mask_voxels = 0
        mask_background_values: set[int] = set()
        for path, ds in seg:
            position = tuple(np.round(_values(ds, "ImagePositionPatient", 3), 4))
            pair = ct_positions.get(position)
            if pair is None:
                errors.append(f"mask position has no CT match: {position}")
                continue
            matched += 1
            ref = pair[1]
            for name in ("Rows", "Columns"):
                if int(getattr(ds, name)) != int(getattr(ref, name)):
                    errors.append(f"{name} mismatch at {position}")
            for name in ("PixelSpacing", "ImageOrientationPatient"):
                if not np.allclose(np.asarray(getattr(ds, name), float), np.asarray(getattr(ref, name), float), atol=1e-5):
                    errors.append(f"{name} mismatch at {position}")
            pixels = ds.pixel_array
            values, counts = np.unique(pixels, return_counts=True)
            background = int(values[int(np.argmax(counts))])
            mask_background_values.add(background)
            mask_voxels += int(np.count_nonzero(pixels != background))
        distances = sorted(float(np.dot(np.asarray(position), normal)) for position in ct_positions)
        deltas = np.diff(distances)
        spacing = float(np.median(deltas)) if len(deltas) else 0.0
        if len(deltas) and (spacing <= 0 or not np.allclose(deltas, spacing, rtol=0.02, atol=0.05)):
            errors.append("CT slices are not evenly spaced")
    except (AttributeError, TypeError, ValueError, IndexError) as exc:
        errors.append(f"geometry parse failed: {exc}")
        spacing = 0.0
        matched = 0
        mask_voxels = 0
        mask_background_values = set()
    if len(ct) != len(seg):
        errors.append(f"slice count mismatch: CT={len(ct)} mask={len(seg)}")
    if matched != len(seg):
        errors.append(f"not all masks matched CT positions: {matched}/{len(seg)}")
    return {
        "patientId": str(ct0.get("PatientID", "")),
        "studyInstanceUID": str(ct0.get("StudyInstanceUID", "")),
        "ctSeriesInstanceUID": str(ct0.get("SeriesInstanceUID", "")),
        "segSeriesInstanceUID": str(seg0.get("SeriesInstanceUID", "")),
        "ctSlices": len(ct),
        "segSlices": len(seg),
        "matchedPositions": matched,
        "spacingBetweenSlicesMm": spacing,
        "shape": [int(ct0.Rows), int(ct0.Columns), len(ct)],
        "maskNonzeroVoxels": mask_voxels,
        "maskBackgroundValues": sorted(mask_background_values),
        "maskEncoding": encoding,
        "status": "GEOMETRY_MATCHED" if not errors else "REVIEW_REQUIRED",
        "errors": sorted(set(errors)),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    records = [validate_case(path) for path in sorted(args.root.glob("LungFCP-*")) if path.is_dir()]
    if not records:
        raise ValueError("no LungFCP case directories found")
    result = {
        "schema": "idc-lung-fused-ct-pathology-validation-v1",
        "technicalOnly": True,
        "records": records,
        "matchedCases": sum(record["status"] == "GEOMETRY_MATCHED" for record in records),
        "clinicalUse": "No diagnosis or RAG activation; physician ROI review remains required.",
    }
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"cases": len(records), "matchedCases": result["matchedCases"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
