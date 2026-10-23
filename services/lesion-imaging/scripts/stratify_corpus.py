"""Build an auditable stratification inventory for reviewed lesion evidence.

This script only reads a reviewed manifest.  It does not download data, infer
pathology, or publish a FAISS snapshot.  Missing clinical or acquisition
labels remain explicit ``PENDING`` values so the inventory cannot turn an
LIDC reader score into a disease diagnosis.
"""

from __future__ import annotations

import argparse
import json
import re
from collections import Counter
from pathlib import Path
from typing import Any


SCHEMA = "lesion-rag-corpus-stratification-v1"
SIZE_BINS = ("UNDER_6_MM", "6_TO_UNDER_8_MM", "8_MM_OR_LARGER", "UNKNOWN")
DISEASE_EVIDENCE = {"REPORT_DIAGNOSIS", "FOLLOW_UP", "PATHOLOGY"}


def _attrs(row: dict[str, Any]) -> dict[str, str]:
    result: dict[str, str] = {}
    for item in row.get("originalAttributes", []):
        if isinstance(item, dict) and item.get("name"):
            result[str(item["name"])] = str(item.get("value", ""))
    return result


def _number(value: str) -> float | None:
    match = re.search(r"[-+]?\d+(?:\.\d+)?(?:[Ee][-+]?\d+)?", value or "")
    return float(match.group()) if match else None


def _size_bin(diameter_mm: float | None) -> str:
    if diameter_mm is None:
        return "UNKNOWN"
    if diameter_mm < 6:
        return "UNDER_6_MM"
    if diameter_mm < 8:
        return "6_TO_UNDER_8_MM"
    return "8_MM_OR_LARGER"


def _density(attrs: dict[str, str]) -> str:
    text = " ".join(attrs.get(name, "") for name in ("Texture", "Internal structure", "Calcification")).lower()
    if any(term in text for term in ("ground glass", "ggo", "磨玻璃")):
        return "GROUND_GLASS"
    if any(term in text for term in ("part-solid", "part solid", "半实性")):
        return "PART_SOLID"
    if any(term in text for term in ("calc", "钙化")):
        return "CALCIFIED"
    if any(term in text for term in ("solid", "soft tissue", "实性")):
        return "SOLID"
    return "UNKNOWN"


def _morphology(attrs: dict[str, str]) -> dict[str, str]:
    return {
        "sphericity": attrs.get("Sphericity", "PENDING"),
        "margin": attrs.get("Margin", "PENDING"),
        "lobulation": attrs.get("Lobular Pattern", "PENDING"),
        "spiculation": attrs.get("Spiculation", "PENDING"),
    }


def _disease(row: dict[str, Any], attrs: dict[str, str]) -> dict[str, Any]:
    evidence_type = row.get("evidenceType", "PENDING")
    supplied = row.get("diseaseCategory")
    if evidence_type in DISEASE_EVIDENCE and isinstance(supplied, str) and supplied.strip():
        category = supplied.strip()
    else:
        category = "PULMONARY_NODULE_UNRESOLVED"
    return {
        "category": category,
        "diagnosticEvidenceType": evidence_type,
        "pathologyStatus": "AVAILABLE" if evidence_type == "PATHOLOGY" else "NOT_AVAILABLE",
        "malignancyRating": attrs.get("Malignancy", "PENDING"),
    }


def classify(row: dict[str, Any]) -> dict[str, Any]:
    attrs = _attrs(row)
    diameter_mm = _number(attrs.get("Diameter", ""))
    return {
        "caseId": row.get("caseId"),
        "evidenceId": row.get("evidenceId"),
        "subjectId": row.get("subjectId"),
        "source": row.get("source"),
        "clinicalReviewStatus": row.get("clinicalReviewStatus", "PENDING"),
        "disease": _disease(row, attrs),
        "size": {
            "diameterMm": diameter_mm,
            "bin": _size_bin(diameter_mm),
            "measurementNote": "source algorithm diameter; not a clinical long-axis measurement",
        },
        "density": _density(attrs),
        "morphology": _morphology(attrs),
        "scanQuality": {
            "status": "PENDING_REVIEW",
            "reason": "No validated acquisition-quality label is present in the current manifest",
        },
        "patient": {
            "splitUnit": "SUBJECT",
            "split": row.get("split", "PENDING"),
        },
    }


def build_inventory(rows: list[dict[str, Any]]) -> dict[str, Any]:
    if not rows:
        raise ValueError("manifest must contain at least one reviewed record")
    ids: set[str] = set()
    subjects: set[str] = set()
    records = []
    for index, row in enumerate(rows):
        if not isinstance(row, dict):
            raise ValueError(f"manifest[{index}] must be an object")
        case_id = row.get("caseId")
        evidence_id = row.get("evidenceId")
        subject_id = row.get("subjectId")
        if not all(isinstance(value, str) and value.strip() for value in (case_id, evidence_id, subject_id)):
            raise ValueError(f"manifest[{index}] requires caseId, evidenceId and subjectId")
        if evidence_id in ids:
            raise ValueError(f"duplicate evidenceId: {evidence_id}")
        ids.add(evidence_id)
        subjects.add(subject_id)
        records.append(classify(row))

    def counts(path: str) -> dict[str, int]:
        values = []
        for record in records:
            value: Any = record
            for part in path.split("."):
                value = value[part]
            values.append(str(value))
        return dict(sorted(Counter(values).items()))

    return {
        "schema": SCHEMA,
        "technicalOnly": True,
        "records": records,
        "coverage": {
            "caseCount": len(records),
            "subjectCount": len(subjects),
            "dimensions": {
                "diseaseCategory": counts("disease.category"),
                "sizeBin": counts("size.bin"),
                "density": counts("density"),
                "scanQuality": counts("scanQuality.status"),
                "patientSplit": counts("patient.split"),
            },
        },
        "expansionRequirements": [
            "Add authoritative report, follow-up or pathology evidence before assigning a disease diagnosis.",
            "Add qualified review for scan quality and incomplete or low-quality acquisitions.",
            "Keep all splits and relevance labels at subject level; never split slices from one subject across sets.",
            "Rebuild a complete FAISS snapshot only after new records pass source, geometry and ROI review.",
        ],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    result = build_inventory(rows)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result["coverage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
