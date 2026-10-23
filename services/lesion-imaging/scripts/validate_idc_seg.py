"""Validate standard DICOM SEG references against an IDC CT series."""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

import pydicom


def validate_case(case_dir: Path) -> dict[str, Any]:
    ct_paths = sorted((case_dir / "ct").glob("*.dcm"))
    seg_paths = sorted((case_dir / "seg").glob("*.dcm"))
    if len(seg_paths) != 1:
        raise ValueError(f"{case_dir.name}: expected one DICOM SEG object, got {len(seg_paths)}")
    ct = [pydicom.dcmread(path, stop_before_pixels=True) for path in ct_paths]
    seg = pydicom.dcmread(seg_paths[0], stop_before_pixels=True)
    ct_uids = {str(ds.SOPInstanceUID) for ds in ct}
    errors: list[str] = []
    if str(seg.get("PatientID", "")) != str(ct[0].get("PatientID", "")):
        errors.append("patient mismatch")
    if str(seg.get("Modality", "")) != "SEG" or str(seg.get("SOPClassUID", "")) != "1.2.840.10008.5.1.4.1.1.66.4":
        errors.append("not a standard DICOM SEG")
    referenced = {str(item.ReferencedSOPInstanceUID) for item in seg.ReferencedSeriesSequence[0].ReferencedInstanceSequence}
    if not referenced.issubset(ct_uids):
        errors.append(f"referenced CT instances missing: {len(referenced - ct_uids)}")
    frames = seg.get("PerFrameFunctionalGroupsSequence", [])
    frame_sources: set[str] = set()
    segment_numbers: set[int] = set()
    for frame in frames:
        try:
            source = frame.DerivationImageSequence[0].SourceImageSequence[0].ReferencedSOPInstanceUID
            frame_sources.add(str(source))
            segment_numbers.add(int(frame.SegmentIdentificationSequence[0].ReferencedSegmentNumber))
        except (AttributeError, IndexError, KeyError, TypeError, ValueError):
            errors.append("frame is missing source image or segment number")
    if not frame_sources.issubset(ct_uids):
        errors.append(f"frame source instances missing: {len(frame_sources - ct_uids)}")
    return {
        "patientId": str(ct[0].PatientID),
        "ctSlices": len(ct),
        "segObjects": len(seg_paths),
        "frameCount": int(seg.get("NumberOfFrames", len(frames))),
        "referencedCTInstances": len(referenced),
        "frameSourceInstances": len(frame_sources),
        "segmentNumbers": sorted(segment_numbers),
        "noduleSegmentPresent": 2 in segment_numbers,
        "segSeriesInstanceUID": str(seg.SeriesInstanceUID),
        "status": "REFERENCES_MATCHED" if not errors else "REVIEW_REQUIRED",
        "errors": sorted(set(errors)),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    records = [validate_case(path) for path in sorted(args.root.glob("LUNGx-*")) if path.is_dir()]
    result = {"schema": "idc-standard-seg-validation-v1", "technicalOnly": True, "records": records, "matchedCases": sum(row["status"] == "REFERENCES_MATCHED" for row in records)}
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"cases": len(records), "matchedCases": result["matchedCases"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
