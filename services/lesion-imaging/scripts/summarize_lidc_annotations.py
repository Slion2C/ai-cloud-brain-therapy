"""Summarize downloaded LIDC SEG/SR objects into auditable text descriptions."""

from __future__ import annotations

import argparse
import json
import math
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any, Iterable

import pydicom


def _code(item: Any, name: str) -> str:
    values = item.get(name, [])
    if not values:
        return ""
    value = values[0]
    return str(value.get("CodeMeaning") or value.get("CodeValue") or "")


def _concept(item: Any) -> str:
    return _code(item, "ConceptNameCodeSequence")


def _value(item: Any) -> str:
    value_type = str(item.get("ValueType", ""))
    if value_type == "CODE":
        return _code(item, "ConceptCodeSequence")
    if value_type == "TEXT":
        return str(item.get("TextValue", ""))
    if value_type == "NUM":
        measured = item.get("MeasuredValueSequence", [])
        if not measured:
            return ""
        number = measured[0].get("NumericValue")
        units = _code(measured[0], "MeasurementUnitsCodeSequence")
        return f"{number} {units}".strip()
    return ""


def _walk(sequence: Iterable[Any]) -> Iterable[Any]:
    for item in sequence or []:
        yield item
        yield from _walk(item.get("ContentSequence", []))


def _number(value: str) -> float | None:
    try:
        number = float(str(value).split()[0])
        return number if math.isfinite(number) else None
    except (ValueError, IndexError):
        return None


def _parse_sr(path: Path) -> dict[str, Any]:
    dataset = pydicom.dcmread(path, stop_before_pixels=True, force=False)
    attributes: dict[str, list[str]] = defaultdict(list)
    for item in _walk(dataset.get("ContentSequence", [])):
        name = _concept(item)
        if name in {
            "Tracking Identifier",
            "Volume",
            "Diameter",
            "Subtlety score",
            "Internal structure",
            "Calcification",
            "Sphericity",
            "Margin",
            "Lobular Pattern",
            "Spiculation",
            "Texture",
            "Malignancy",
            "Finding Site",
        }:
            value = _value(item)
            if value:
                attributes[name].append(value)
    return {
        "seriesInstanceUID": str(dataset.get("SeriesInstanceUID", "")),
        "seriesDescription": str(dataset.get("SeriesDescription", "")),
        "attributes": dict(attributes),
    }


def _parse_seg(path: Path) -> dict[str, Any]:
    dataset = pydicom.dcmread(path, stop_before_pixels=True, force=False)
    labels = []
    for segment in dataset.get("SegmentSequence", []):
        labels.append(str(segment.get("SegmentLabel") or segment.get("SegmentDescription") or ""))
    return {
        "seriesInstanceUID": str(dataset.get("SeriesInstanceUID", "")),
        "seriesDescription": str(dataset.get("SeriesDescription", "")),
        "numberOfFrames": int(dataset.get("NumberOfFrames", 0) or 0),
        "segmentLabels": labels,
    }


def _summary_text(row: dict[str, Any], sr: list[dict[str, Any]], seg: list[dict[str, Any]]) -> str:
    diameters = [_number(value) for item in sr for value in item["attributes"].get("Diameter", [])]
    volumes = [_number(value) for item in sr for value in item["attributes"].get("Volume", [])]
    diameters = [value for value in diameters if value is not None]
    volumes = [value for value in volumes if value is not None]
    tracking = sorted({value for item in sr for value in item["attributes"].get("Tracking Identifier", [])})
    ratings = {}
    for field in ("Malignancy", "Texture", "Margin", "Spiculation", "Lobular Pattern", "Sphericity", "Calcification", "Internal structure"):
        values = [value for item in sr for value in item["attributes"].get(field, [])]
        if values:
            ratings[field] = "; ".join(f"{key}={count}" for key, count in Counter(values).most_common())
    parts = [
        f"LIDC-IDRI 患者级影像描述：CT {row['ctSeries']['instanceCount']} 张切片，",
        f"已下载并解析 {len(sr)} 个 SR 读者/测量对象和 {len(seg)} 个 SEG 对象，",
        f"发现 {len(tracking)} 个病灶跟踪标识。",
    ]
    if diameters:
        parts.append(f"SR 中的算法直径记录范围 {min(diameters):.2f}-{max(diameters):.2f} mm。")
    if volumes:
        parts.append(f"算法体积记录范围 {min(volumes):.2f}-{max(volumes):.2f} mm3。")
    if ratings:
        parts.append("读者属性频数：" + "；".join(f"{key}({value})" for key, value in ratings.items()) + "。")
    parts.append("上述属性来自公开 SR/SEG 的读者或算法记录，不是病理确诊；CT-标注空间匹配、ROI 和患者级 split 仍待审核。")
    return "".join(parts)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", required=True, type=Path)
    parser.add_argument("--annotations", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    records = {str(row["subjectId"]): dict(row) for row in catalog["records"]}
    parsed: dict[str, dict[str, list[dict[str, Any]]]] = defaultdict(lambda: {"SR": [], "SEG": []})
    errors = []
    for path in args.annotations.rglob("*.dcm"):
        parts = path.relative_to(args.annotations).parts
        if len(parts) < 3:
            continue
        patient, modality = parts[0], parts[1]
        if patient not in records or modality not in {"SR", "SEG"}:
            continue
        try:
            parsed[patient][modality].append(_parse_sr(path) if modality == "SR" else _parse_seg(path))
        except Exception as exc:
            errors.append({"path": str(path), "error": f"{type(exc).__name__}: {exc}"})
    enriched = []
    for patient, row in records.items():
        sr = parsed[patient]["SR"]
        seg = parsed[patient]["SEG"]
        row["annotationSummary"] = {
            "srObjects": len(sr),
            "segObjects": len(seg),
            "segFrames": sum(item["numberOfFrames"] for item in seg),
            "segLabels": sorted({label for item in seg for label in item["segmentLabels"] if label}),
            "srSeries": sorted({item["seriesInstanceUID"] for item in sr if item["seriesInstanceUID"]}),
        }
        row["textDescription"] = _summary_text(row, sr, seg) if sr or seg else (
            f"LIDC-IDRI 患者级影像描述：CT {row['ctSeries']['instanceCount']} 张切片；"
            "当前目录没有 IDC SEG/SR 标注对象，不能生成病灶级文字描述，需后续补充来源或医生 ROI。"
        )
        row["clinicalReviewStatus"] = "PENDING_DICOM_SEG_ROI"
        enriched.append(row)
    result = {
        "schema": "lesion-lidc-patient-text-catalog-enriched-v1",
        "technicalOnly": True,
        "sourceCatalog": str(args.catalog),
        "annotationRoot": str(args.annotations),
        "patientCount": len(enriched),
        "patientsWithParsedAnnotations": sum(bool(parsed[patient]["SR"] or parsed[patient]["SEG"]) for patient in records),
        "parseErrors": errors,
        "records": enriched,
        "limitation": "文字描述来自 DICOM SR/SEG 的原始读者或算法字段，不构成病理诊断或临床审核。",
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"patientCount": len(enriched), "patientsWithParsedAnnotations": result["patientsWithParsedAnnotations"], "parseErrors": len(errors)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
