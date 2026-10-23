"""Strict LIDC SEG geometry and direct SR-to-segment association for research staging."""
from __future__ import annotations
import hashlib
import math
from pathlib import Path
import numpy as np
import pydicom

RATING_FIELDS = ("Subtlety score", "Internal structure", "Calcification", "Sphericity",
                 "Margin", "Lobular Pattern", "Spiculation", "Texture", "Malignancy")

def sha256_file(path):
    h = hashlib.sha256()
    with Path(path).open("rb") as f:
        while block := f.read(1024 * 1024):
            h.update(block)
    return h.hexdigest()

def walk(items):
    for item in items:
        yield item
        yield from walk(item.get("ContentSequence", []))

def concept(item):
    seq = item.get("ConceptNameCodeSequence", [])
    return str(seq[0].get("CodeMeaning", "")) if seq else ""

def value(item):
    kind = str(item.get("ValueType", ""))
    if kind == "CODE":
        c = item.ConceptCodeSequence[0]
        return {"value": str(c.CodeMeaning), "code": str(c.CodeValue),
                "scheme": str(c.CodingSchemeDesignator)}
    if kind == "NUM":
        m = item.MeasuredValueSequence[0]
        n = float(m.NumericValue)
        if not math.isfinite(n):
            raise ValueError("Nonfinite SR numeric measurement")
        u = m.MeasurementUnitsCodeSequence[0]
        return {"value": n, "unit": str(u.CodeValue), "unitMeaning": str(u.CodeMeaning)}
    if kind == "TEXT":
        return {"value": str(item.TextValue)}
    if kind == "UIDREF":
        return {"value": str(item.UID)}
    return None

def read_sr_groups(paths, patient, study, series):
    """Return each measurement group separately; no joining solely on nodule names."""
    groups, errors = [], []
    for path in paths:
        try:
            ds = pydicom.dcmread(path, stop_before_pixels=True, force=False)
            if str(ds.PatientID) != patient or str(ds.StudyInstanceUID) != study or ds.Modality != "SR":
                raise ValueError("SR patient/study/modality mismatch")
            for group_index, group in enumerate(i for i in walk(ds.get("ContentSequence", []))
                                                 if concept(i) == "Measurement Group"):
                fields, refs = {}, []
                for item in walk(group.get("ContentSequence", [])):
                    name = concept(item)
                    parsed = value(item)
                    if parsed is not None and name in (*RATING_FIELDS, "Volume", "Diameter", "Tracking Identifier",
                                                      "Tracking Unique Identifier", "Source series for segmentation",
                                                      "Finding", "Finding Site", "Algorithm Name", "Algorithm Version"):
                        fields.setdefault(name, []).append(parsed)
                    if name == "Referenced Segment":
                        for ref in item.get("ReferencedSOPSequence", []):
                            nums = ref.get("ReferencedSegmentNumber", [])
                            nums = [nums] if isinstance(nums, int) else list(nums)
                            for num in nums:
                                refs.append({"segSOPInstanceUID": str(ref.ReferencedSOPInstanceUID),
                                             "segmentNumber": int(num)})
                if not refs:
                    raise ValueError("SR measurement group has no direct segment reference")
                source_series = [v["value"] for v in fields.get("Source series for segmentation", [])]
                if source_series and source_series != [series]:
                    raise ValueError("SR source series differs from selected CT")
                groups.append({"srPath": str(path), "srSHA256": sha256_file(path),
                               "srSOPInstanceUID": str(ds.SOPInstanceUID), "groupIndex": group_index,
                               "fields": fields, "segmentReferences": refs})
        except Exception as exc:
            errors.append({"path": str(path), "error": f"{type(exc).__name__}: {exc}"})
    return groups, errors

def spatial_group(frame, shared, name):
    seq = frame.get(name, shared.get(name, []))
    if len(seq) != 1:
        raise ValueError(f"Missing/ambiguous {name}")
    return seq[0]

def seg_regions(ds, ct_by_uid, z_by_uid, metadata, patient, study, series):
    """Map every SEG frame by source SOP UID AND physical geometry. Fail closed."""
    if str(ds.get("PatientID", "")) != patient or str(ds.get("StudyInstanceUID", "")) != study:
        raise ValueError("SEG patient/study mismatch")
    if str(ds.get("SOPClassUID", "")) != "1.2.840.10008.5.1.4.1.1.66.4" or ds.get("SegmentationType") != "BINARY":
        raise ValueError("Only standard binary DICOM SEG is supported")
    shared_seq = ds.get("SharedFunctionalGroupsSequence", [])
    if len(shared_seq) != 1:
        raise ValueError("Missing SEG shared functional group")
    shared = shared_seq[0]
    segments = {int(s.SegmentNumber): s for s in ds.SegmentSequence}
    declared = set()
    for reference in ds.get("ReferencedSeriesSequence", []):
        if str(reference.SeriesInstanceUID) != series:
            raise ValueError("SEG references another CT series")
        declared.update(str(r.ReferencedSOPInstanceUID) for r in reference.get("ReferencedInstanceSequence", []))
    if not declared or not declared.issubset(ct_by_uid):
        raise ValueError("SEG source references missing in CT")
    frames = ds.PerFrameFunctionalGroupsSequence
    pixels = ds.pixel_array
    if pixels.ndim == 2:
        pixels = pixels[None]
    if len(frames) != len(pixels) or int(ds.NumberOfFrames) != len(frames):
        raise ValueError("SEG frame count mismatch")
    if not np.isin(pixels, [0, 1]).all():
        raise ValueError("SEG binary pixels contain nonbinary values")
    mapped, seen = {n: [] for n in segments}, set()
    for i, frame in enumerate(frames):
        ident = spatial_group(frame, shared, "SegmentIdentificationSequence")
        number = int(ident.ReferencedSegmentNumber)
        if number not in segments:
            raise ValueError("Unknown segment number")
        derivation = frame.get("DerivationImageSequence", shared.get("DerivationImageSequence", []))
        refs = [r for item in derivation for r in item.get("SourceImageSequence", [])]
        if len(refs) != 1:
            raise ValueError("Expected exactly one source CT per SEG frame")
        uid = str(refs[0].ReferencedSOPInstanceUID)
        if uid not in ct_by_uid or uid not in declared:
            raise ValueError("Frame source absent from selected/declared CT")
        ct = ct_by_uid[uid]
        if (number, uid) in seen:
            raise ValueError("Duplicate frame for one segment/source slice")
        seen.add((number, uid))
        if not str(ds.get("FrameOfReferenceUID", "")) or str(ds.FrameOfReferenceUID) != str(ct.get("FrameOfReferenceUID", "")):
            raise ValueError("FrameOfReferenceUID mismatch")
        if pixels[i].shape != (int(ct.Rows), int(ct.Columns)):
            raise ValueError("SEG and CT matrix sizes differ")
        orientation = spatial_group(frame, shared, "PlaneOrientationSequence").ImageOrientationPatient
        position = spatial_group(frame, shared, "PlanePositionSequence").ImagePositionPatient
        spacing = spatial_group(frame, shared, "PixelMeasuresSequence").PixelSpacing
        for name, left, right, atol in (
            ("orientation", orientation, ct.ImageOrientationPatient, 1e-5),
            ("position", position, ct.ImagePositionPatient, .05),
            ("spacing", spacing, ct.PixelSpacing, 1e-5)):
            a, b = np.asarray(left, float), np.asarray(right, float)
            if a.shape != b.shape or not np.isfinite(a).all() or not np.allclose(a, b, rtol=1e-6, atol=atol):
                raise ValueError(f"SEG/CT {name} mismatch")
        mapped[number].append((z_by_uid[uid], uid, pixels[i].T.astype(np.uint8)))
    regions = []
    for number, entries in mapped.items():
        segment = segments[number]
        property_codes = segment.get("SegmentedPropertyTypeCodeSequence", [])
        if not property_codes or str(property_codes[0].get("CodeMeaning", "")).lower() != "nodule":
            raise ValueError("Segment is not identified as a nodule")
        if not entries:
            raise ValueError("Segment has no mapped frames")
        points = []
        for z, uid, mask in entries:
            xy = np.argwhere(mask)
            if len(xy):
                points.append(np.column_stack([xy, np.full(len(xy), z, dtype=int)]))
        if not points:
            raise ValueError("Empty nodule mask")
        points = np.concatenate(points)
        lo, hi = points.min(0), points.max(0) + 1
        compact = np.zeros(tuple(hi-lo), np.uint8)
        for z, uid, mask in entries:
            if lo[2] <= z < hi[2]:
                compact[:, :, z-lo[2]] = mask[lo[0]:hi[0], lo[1]:hi[1]]
        tracking = str(segment.get("TrackingUID", ""))
        if not tracking:
            raise ValueError("Missing lesion TrackingUID; manual grouping required")
        regions.append({"segmentNumber": number, "trackingUID": tracking,
                        "trackingId": str(segment.get("TrackingID", "")),
                        "segmentLabel": str(segment.get("SegmentLabel", "")),
                        "box": [int(v) for v in (*lo, *hi)],
                        "voxelCount": int(compact.sum()), "mask": compact,
                        "sourceInstances": [uid for _, uid, _ in sorted(entries)],
                        "frameCount": len(entries), "geometryStatus": "SOURCE_UID_AND_GEOMETRY_MATCHED"})
    return regions

def matching_sr(groups, seg_uid, region):
    matches = []
    for group in groups:
        if {"segSOPInstanceUID": seg_uid, "segmentNumber": region["segmentNumber"]} not in group["segmentReferences"]:
            continue
        tracking = [v["value"] for v in group["fields"].get("Tracking Unique Identifier", [])]
        if tracking != [region["trackingUID"]]:
            raise ValueError("Direct SR reference has different/missing TrackingUID")
        matches.append(group)
    return matches

def description(region, sr):
    parts = ["公开 LIDC-IDRI 肺结节源标注，SEG 与 CT 已通过切片引用和空间匹配。",
             f"源 SEG 掩膜体素数 {region['voxelCount']}，轴位范围 {region['box'][2]}–{region['box'][5]-1}（零起点）。"]
    for group in sr:
        attrs = []
        for name in RATING_FIELDS:
            for item in group["fields"].get(name, []):
                attrs.append(f"{name}={item['value']}")
        for name in ("Diameter", "Volume"):
            for item in group["fields"].get(name, []):
                attrs.append(f"SR algorithm {name}={item['value']:g} {item['unit']}")
        parts.append("直接引用该 SEG 的 SR 读者/算法字段：" + "；".join(attrs) + "。")
    if not sr:
        parts.append("未找到直接引用该分割的 SR，保留 SEG 事实，读者属性待补充。")
    parts.append("读者可疑程度不是病理真值；尚未完成医生 ROI 审核。")
    return "".join(parts)
