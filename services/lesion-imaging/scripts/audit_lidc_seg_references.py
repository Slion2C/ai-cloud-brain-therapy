"""Audit whether downloaded LIDC SEG objects reference the selected CT series."""

from __future__ import annotations

import argparse
import collections
import json
from pathlib import Path

import pydicom


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", required=True, type=Path)
    parser.add_argument("--annotations", required=True, type=Path)
    parser.add_argument("--ct-root", type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    selected = {str(row["subjectId"]): str(row["ctSeries"]["seriesInstanceUID"]) for row in catalog["records"]}
    stats: dict[str, dict[str, object]] = collections.defaultdict(
        lambda: {"segObjects": 0, "referencedSeries": set(), "referencedInstances": 0}
    )
    errors = []
    for path in sorted(args.annotations.glob("*/SEG/*/*.dcm")):
        patient = path.relative_to(args.annotations).parts[0]
        try:
            dataset = pydicom.dcmread(path, stop_before_pixels=True, force=False)
            row = stats[patient]
            row["segObjects"] = int(row["segObjects"]) + 1
            for reference in dataset.get("ReferencedSeriesSequence", []):
                series_uid = str(reference.get("SeriesInstanceUID", ""))
                if series_uid:
                    row["referencedSeries"].add(series_uid)
                row["referencedInstances"] = int(row["referencedInstances"]) + len(reference.get("ReferencedInstanceSequence", []))
        except Exception as exc:
            errors.append({"path": str(path), "error": f"{type(exc).__name__}: {exc}"})
    records = []
    for patient, row in sorted(stats.items()):
        references = sorted(row["referencedSeries"])
        selected_uid = selected.get(patient, "")
        referenced_instances = set()
        for path in sorted((args.annotations / patient / "SEG").glob("*/*.dcm")):
            try:
                dataset = pydicom.dcmread(path, stop_before_pixels=True, force=False)
                for reference in dataset.get("ReferencedSeriesSequence", []):
                    if str(reference.get("SeriesInstanceUID", "")) == selected_uid:
                        referenced_instances.update(str(item.ReferencedSOPInstanceUID) for item in reference.get("ReferencedInstanceSequence", []))
            except Exception:
                continue
        matched_instances = None
        if args.ct_root is not None:
            ct_uids = set()
            for path in sorted((args.ct_root / patient / "CT").glob("*/*.dcm")):
                try:
                    dataset = pydicom.dcmread(path, stop_before_pixels=True, force=False)
                    if str(dataset.get("SeriesInstanceUID", "")) == selected_uid:
                        ct_uids.add(str(dataset.SOPInstanceUID))
                except Exception:
                    continue
            matched_instances = len(referenced_instances & ct_uids)
        records.append({
            "patientId": patient,
            "segObjects": row["segObjects"],
            "referencedSeries": references,
            "selectedSeriesUID": selected_uid,
            "selectedSeriesReferenced": bool(selected_uid and selected_uid in references),
            "referencedInstances": row["referencedInstances"],
            "selectedSeriesReferencedInstances": len(referenced_instances),
            "matchedReferencedInstances": matched_instances,
            "referencedInstanceMatchRate": (matched_instances / len(referenced_instances)) if matched_instances is not None and referenced_instances else None,
        })
    result = {
        "schema": "lidc-seg-reference-audit-v1",
        "technicalOnly": True,
        "patientsWithSEG": len(records),
        "patientsWithSelectedSeriesReference": sum(row["selectedSeriesReferenced"] for row in records),
        "segObjects": sum(int(row["segObjects"]) for row in records),
        "parseErrors": errors,
        "records": records,
        "limitation": "引用匹配不是 ROI 医生审核，也不代表病理真值；不匹配病例需补下载被引用 CT 序列或排除。",
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: result[key] for key in ("patientsWithSEG", "patientsWithSelectedSeriesReference", "segObjects", "parseErrors")}, ensure_ascii=False))


if __name__ == "__main__":
    main()
