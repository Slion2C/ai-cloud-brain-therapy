"""Freeze research-run inputs and reject patient leakage before evaluation."""

from __future__ import annotations

import argparse
import hashlib
import json
from collections import Counter
from pathlib import Path


def digest(path: Path) -> str:
    hash_ = hashlib.sha256()
    with path.open("rb") as stream:
        while chunk := stream.read(1024 * 1024):
            hash_.update(chunk)
    return hash_.hexdigest()


def freeze(manifest: list[dict], diagnostics: dict, gallery: dict, files: dict[str, Path],
           *, training_overlap: str, overlap_evidence: dict | None = None) -> dict:
    if training_overlap not in {"UNKNOWN", "CONFIRMED_ABSENT", "CONFIRMED_PRESENT"}:
        raise ValueError("training_overlap must be UNKNOWN, CONFIRMED_ABSENT or CONFIRMED_PRESENT")
    overlap_evidence = overlap_evidence or diagnostics.get("trainingOverlapEvidence") or gallery.get("trainingOverlapEvidence")
    if training_overlap == "CONFIRMED_ABSENT":
        if not isinstance(overlap_evidence, dict) or any(not isinstance(overlap_evidence.get(key), str) or not overlap_evidence[key].strip()
                                                         for key in ("source", "reviewedBy", "checkedAt", "statement")):
            raise ValueError("CONFIRMED_ABSENT requires source, reviewedBy, checkedAt and statement evidence")
    partition_by_subject = {}
    for row in manifest:
        subject = row["subjectId"]
        partition = row["partition"]
        if partition not in {"gallery", "development", "test"}:
            raise ValueError(f"Unknown partition: {partition}")
        if subject in partition_by_subject and partition_by_subject[subject] != partition:
            raise ValueError(f"Patient leakage across partitions: {subject}")
        partition_by_subject[subject] = partition
    by_case = {row["caseId"]: row for row in manifest}
    if len(by_case) != len(manifest):
        raise ValueError("Duplicate lesion case ID")
    records = gallery["records"]
    if len(records) != diagnostics["galleryLesions"]:
        raise ValueError("Gallery count differs from diagnostics")
    gallery_cases = {row["caseId"] for row in records}
    if gallery_cases != {row["caseId"] for row in manifest if row["partition"] == "gallery"}:
        raise ValueError("Gallery case set differs from staging manifest")
    for row in records:
        source = by_case[row["caseId"]]
        if row["subjectId"] != source["subjectId"] or row["evidenceId"] != source["evidenceId"]:
            raise ValueError("Gallery patient/evidence ID differs from staging manifest")
        if source["selectedAnnotation"]["geometryStatus"] != "SOURCE_UID_AND_GEOMETRY_MATCHED":
            raise ValueError("Gallery contains unvalidated source ROI")
    queries = diagnostics["outcomes"]
    if len(queries) != diagnostics["queryCount"] or len({q["queryCaseId"] for q in queries}) != len(queries):
        raise ValueError("Query count or uniqueness mismatch")
    for row in queries:
        source = by_case[row["queryCaseId"]]
        if row["partition"] not in {"development", "test"} or source["partition"] != row["partition"]:
            raise ValueError("Query partition mismatch")
        if source["subjectId"] != row["querySubjectId"]:
            raise ValueError("Query subject mismatch")
        if source["selectedAnnotation"]["geometryStatus"] != "SOURCE_UID_AND_GEOMETRY_MATCHED":
            raise ValueError("Query contains unvalidated source ROI")
        if set(row["imageOrder"]) - gallery_cases:
            raise ValueError("Query references a case outside the research gallery")
    if diagnostics["pipeline"] != gallery["pipeline"] or diagnostics["modelRevisions"] != gallery["modelRevisions"]:
        raise ValueError("Model or preprocessing versions differ")
    if gallery.get("clinicalUse") is not False or gallery.get("activeIndexModified") is not False:
        raise ValueError("Research gallery is not isolated")
    return {
        "schema": "lesion-evaluation-freeze-v1",
        "technicalOnly": True,
        "clinicalUse": False,
        "trainingOverlap": training_overlap,
        "trainingOverlapEvidence": overlap_evidence if training_overlap == "CONFIRMED_ABSENT" else None,
        "sotaComparable": False,
        "pipeline": diagnostics["pipeline"],
        "modelRevisions": diagnostics["modelRevisions"],
        "researchIndex": {"galleryLesions": len(records), "activeIndexModified": False},
        "partitionPatients": dict(Counter(partition_by_subject.values())),
        "queries": [{"caseId": row["queryCaseId"], "subjectId": row["querySubjectId"],
                     "partition": row["partition"], "candidateCaseIds": row["imageOrder"]} for row in queries],
        "files": {name: {"sha256": digest(path), "bytes": path.stat().st_size,
                         "name": path.name} for name, path in files.items()},
        "limitations": ["Training overlap is not established by this script; supply independently reviewed provenance.",
                        "Source ROIs are not physician-reviewed; this is not a clinical evaluation."],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--gallery", type=Path, required=True)
    parser.add_argument("--index", type=Path, required=True)
    parser.add_argument("--queue", type=Path, required=True)
    parser.add_argument("--training-overlap", default="UNKNOWN")
    parser.add_argument("--training-overlap-evidence", type=Path,
                        help="JSON proof required when --training-overlap=CONFIRMED_ABSENT")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    files = {name: getattr(args, name) for name in ("manifest", "diagnostics", "gallery", "index", "queue")}
    manifest, diagnostics, gallery = (json.loads(path.read_text(encoding="utf-8")) for path in
                                      (args.manifest, args.diagnostics, args.gallery))
    evidence = json.loads(args.training_overlap_evidence.read_text(encoding="utf-8")) if args.training_overlap_evidence else None
    result = freeze(manifest, diagnostics, gallery, files, training_overlap=args.training_overlap,
                    overlap_evidence=evidence)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"queries": len(result["queries"]), "partitionPatients": result["partitionPatients"],
                      "trainingOverlap": result["trainingOverlap"]}))


if __name__ == "__main__":
    main()
