"""Freeze untouched development/test patients before further CT encoder selection."""
from __future__ import annotations

import argparse
import json
from collections import defaultdict
from pathlib import Path

from scripts.evaluate_multiview_embedding_ensemble import sha256_file, validate_manifest


def build(manifest: Path, fov_manifest: Path, diagnostics: Path) -> dict:
    baseline = json.loads(manifest.read_text(encoding="utf-8"))
    fov = json.loads(fov_manifest.read_text(encoding="utf-8"))
    prior = json.loads(diagnostics.read_text(encoding="utf-8"))
    validate_manifest(baseline, fov)
    if not prior.get("patientIsolationVerified") or len(prior.get("outcomes", [])) != 100:
        raise ValueError("expected the frozen original 100-query diagnostics")
    prior_patients = {item["querySubjectId"] for item in prior["outcomes"]}
    if len(prior_patients) != 100:
        raise ValueError("original queries are not one per patient")
    original_dev = sorted((item for item in prior["outcomes"] if item["partition"] == "development"),
                          key=lambda item: item["querySubjectId"])
    if len(original_dev) != 50 or sum(item["partition"] == "test" for item in prior["outcomes"]) != 50:
        raise ValueError("original query partition counts differ from 50/50")
    groups = {partition: defaultdict(list) for partition in ("development", "test")}
    gallery_patients = {row["subjectId"] for row in baseline if row["partition"] == "gallery"}
    for row in baseline:
        if row["partition"] in groups and row["subjectId"] not in prior_patients:
            if row["subjectId"] in gallery_patients:
                raise ValueError("query patient overlaps the gallery")
            groups[row["partition"]][row["subjectId"]].append(row["caseId"])

    def choose(partition):
        return [{"querySubjectId": patient, "queryCaseId": min(case_ids), "partition": partition}
                for patient, case_ids in sorted(groups[partition].items())]

    new_dev = choose("development")
    new_test = choose("test")
    if len(new_dev) < 50 or len(new_test) < 50:
        raise ValueError("too few previously unused development/test patients")
    return {
        "schema": "lesion-ct-dino-untouched-patient-holdout-v1",
        "technicalOnly": True, "clinicalEvaluation": False,
        "policy": "one lexicographically first case per previously unqueried patient; labels not used to select cases",
        "inputSHA256": {"manifest": sha256_file(manifest), "fovManifest": sha256_file(fov_manifest),
                        "originalDiagnostics": sha256_file(diagnostics)},
        "originalDevelopmentQueries": [{"querySubjectId": item["querySubjectId"],
                                        "queryCaseId": item["queryCaseId"], "partition": "development"}
                                       for item in original_dev],
        "newDevelopmentQueries": new_dev,
        "newTestQueries": new_test,
        "counts": {"galleryPatients": len(gallery_patients),
                   "originalDevelopmentQueries": len(original_dev),
                   "newDevelopmentQueries": len(new_dev),
                   "newTestQueries": len(new_test)},
        "evaluationPolicy": "choose model and fusion on development only, then open new test once",
        "warning": "Source-SR suspicion proxy only; not clinical relevance or pathology truth",
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--fov-manifest", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    freeze = build(args.manifest, args.fov_manifest, args.diagnostics)
    content = json.dumps(freeze, ensure_ascii=False, indent=2) + "\n"
    if args.output.exists():
        if args.output.read_text(encoding="utf-8") != content:
            raise ValueError("existing holdout freeze differs; refusing overwrite")
    else:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(content, encoding="utf-8")
    print(json.dumps({"output": str(args.output), "sha256": sha256_file(args.output),
                      "counts": freeze["counts"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
