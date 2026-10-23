"""Check canonical CT objects, identity, source bytes and complete pixel decoding."""
from __future__ import annotations
import argparse
import concurrent.futures
import hashlib
import json
import re
from datetime import datetime, timezone
from pathlib import Path
import numpy as np
import pydicom
from pydicom.uid import CTImageStorage

def check_identity(ds, record):
    expected = {"PatientID": record["subjectId"],
                "SeriesInstanceUID": record["ctSeries"]["seriesInstanceUID"],
                "StudyInstanceUID": record["ctSeries"]["studyInstanceUID"],
                "SOPClassUID": CTImageStorage, "Modality": "CT"}
    for tag, value in expected.items():
        if str(ds.get(tag, "")) != str(value):
            raise ValueError(f"{tag} differs from catalog/CT storage")
    if not str(ds.get("SOPInstanceUID", "")) or int(ds.get("NumberOfFrames", 1)) != 1:
        raise ValueError("Missing SOP UID or unsupported multiframe CT")

def check_pixels(ds):
    pixels = ds.pixel_array
    if pixels.shape != (int(ds.Rows), int(ds.Columns)) or not np.isfinite(pixels).all():
        raise ValueError("Invalid decoded pixels")
    if not np.isfinite([float(ds.RescaleSlope), float(ds.RescaleIntercept)]).all() or float(ds.RescaleSlope) <= 0:
        raise ValueError("Invalid HU calibration")

def quarantine_temporaries(record, root, quarantine):
    """Move recognized s5cmd partials only when their canonical CT decodes."""
    target = root / record["subjectId"] / "CT" / record["ctSeries"]["crdcSeriesUuid"]
    count = 0
    for path in sorted(target.glob("*")):
        match = re.fullmatch(r"(.+\.dcm)\d+", path.name)
        if not path.is_file() or not match:
            continue
        canonical = path.with_name(match[1])
        if not canonical.is_file():
            raise ValueError(f"Temporary has no canonical counterpart: {path}")
        ds = pydicom.dcmread(canonical, force=False)
        check_identity(ds, record)
        check_pixels(ds)
        destination = quarantine / path.relative_to(root)
        destination.parent.mkdir(parents=True, exist_ok=True)
        if destination.exists():
            raise FileExistsError(destination)
        entry = {"source": str(path), "destination": str(destination), "canonical": str(canonical),
                 "bytes": path.stat().st_size, "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
                 "reason": "s5cmd temporary; canonical CT identity and pixels verified"}
        with (quarantine / "moves.jsonl").open("a", encoding="utf-8") as log:
            log.write(json.dumps({**entry, "state": "planned"}) + "\n")
            log.flush()
            path.rename(destination)
            log.write(json.dumps({**entry, "state": "moved"}) + "\n")
        count += 1
    return count

def validate_record(record, root, decode_pixels=True):
    patient = str(record["subjectId"])
    series = record["ctSeries"]
    target = root / patient / "CT" / series["crdcSeriesUuid"]
    files = sorted(target.glob("*.dcm"))
    extras = [str(p) for p in target.iterdir() if p.is_file() and p.suffix != ".dcm"] if target.exists() else []
    uids, errors, actual_bytes = set(), [], 0
    for path in files:
        try:
            actual_bytes += path.stat().st_size
            ds = pydicom.dcmread(path, stop_before_pixels=not decode_pixels, force=False)
            check_identity(ds, record)
            if decode_pixels:
                check_pixels(ds)
            uid = str(ds.SOPInstanceUID)
            if uid in uids:
                raise ValueError("Duplicate canonical SOPInstanceUID")
            uids.add(uid)
        except Exception as exc:
            errors.append({"path": str(path), "error": f"{type(exc).__name__}: {exc}"})
    expected = int(series["instanceCount"])
    # IDC seriesSizeMB uses decimal MB, with six decimal places.
    expected_bytes = round(float(series["seriesSizeMB"]) * 1_000_000) if series.get("seriesSizeMB") is not None else None
    size_match = abs(actual_bytes - expected_bytes) <= 1 if expected_bytes is not None else None
    return {"patientId": patient, "seriesInstanceUID": series["seriesInstanceUID"],
            "crdcSeriesUuid": series["crdcSeriesUuid"], "expectedInstances": expected,
            "fileCount": len(files), "actualInstances": len(uids), "actualBytes": actual_bytes,
            "expectedBytes": expected_bytes, "sourceByteCountMatches": size_match,
            "nonCanonicalFiles": extras, "parseErrors": errors, "pixelsDecoded": decode_pixels,
            "complete": len(files) == len(uids) == expected and not errors and size_match is not False}

def main():
    parser = argparse.ArgumentParser()
    for name in ("catalog", "root", "output"):
        parser.add_argument("--" + name, type=Path, required=True)
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--headers-only", action="store_true")
    parser.add_argument("--quarantine", type=Path, help="Reversibly isolate s5cmd temporaries outside CT root")
    args = parser.parse_args()
    records = json.loads(args.catalog.read_text(encoding="utf-8"))["records"]
    patients = [r["subjectId"] for r in records]
    if len(set(patients)) != len(patients) or not patients:
        raise ValueError("Catalog requires unique, non-empty patients")
    if args.quarantine:
        root, quarantine = args.root.resolve(), args.quarantine.resolve()
        if root == quarantine or root in quarantine.parents:
            raise ValueError("Quarantine must be outside CT root")
        quarantine.mkdir(parents=True, exist_ok=True)
        count = sum(quarantine_temporaries(record, root, quarantine) for record in records)
        print(json.dumps({"quarantinedTemporaryFiles": count}), flush=True)
    validation = []
    with concurrent.futures.ProcessPoolExecutor(max_workers=args.workers) as pool:
        futures = [pool.submit(validate_record, r, args.root, not args.headers_only) for r in records]
        for future in concurrent.futures.as_completed(futures):
            validation.append(future.result())
            if len(validation) % 50 == 0:
                print(json.dumps({"validatedPatients": len(validation), "passed": sum(r["complete"] for r in validation)}), flush=True)
    validation.sort(key=lambda r: r["patientId"])
    result = {"schema": "lidc-ct-download-validation-v2", "createdAt": datetime.now(timezone.utc).isoformat(),
              "catalog": str(args.catalog), "root": str(args.root), "patients": len(validation),
              "completePatients": sum(r["complete"] for r in validation),
              "actualInstances": sum(r["actualInstances"] for r in validation),
              "actualBytes": sum(r["actualBytes"] for r in validation),
              "pixelsDecoded": not args.headers_only, "validation": validation, "technicalOnly": True,
              "limitation": "CT integrity is not SEG geometric matching, physician ROI review or clinical validation."}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    temp = args.output.with_suffix(".json.tmp")
    temp.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temp.replace(args.output)
    print(json.dumps({k: result[k] for k in ("patients", "completePatients", "actualInstances", "actualBytes", "pixelsDecoded")}), flush=True)
    if result["completePatients"] != result["patients"]:
        raise SystemExit(2)

if __name__ == "__main__":
    main()
