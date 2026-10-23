"""Audit the held-out LIDC ranking run without converting unjudged pairs to negatives."""

from __future__ import annotations

import argparse
import json
from collections import Counter
from pathlib import Path


def load(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def audit(diagnostics: dict, queue: dict, gallery: dict) -> dict:
    records = gallery["records"]
    subjects = {row["caseId"]: row["subjectId"] for row in records}
    if len(subjects) != len(records) or len({row["evidenceId"] for row in records}) != len(records):
        raise ValueError("Gallery has duplicate case/evidence IDs")
    outcomes = diagnostics["outcomes"]
    query_ids = [row["queryCaseId"] for row in outcomes]
    if len(set(query_ids)) != len(query_ids):
        raise ValueError("Repeated query case")
    splits = Counter(row["partition"] for row in outcomes)
    pairs = queue["pairs"]
    pair_ids = {(row["queryCaseId"], row["candidateCaseId"]) for row in pairs}
    if len(pair_ids) != len(pairs):
        raise ValueError("Repeated adjudication pair")
    pool_sizes = []
    expected_pairs = set()
    ranking_checks = 0
    for row in outcomes:
        image = row["imageOrder"]
        if len(image) != len(set(image)) or not image:
            raise ValueError("Empty or duplicated candidate pool")
        if set(image) != set(row["imageScores"]):
            raise ValueError("Image scores do not cover candidate pool")
        expected_image = sorted(image, key=lambda case: (-float(row["imageScores"][case]), case))
        if image != expected_image:
            raise ValueError("Image ranking differs from recorded scores")
        if row["querySubjectId"] not in row["excludedSubjectIds"]:
            raise ValueError("Query patient is not excluded")
        if any(subjects.get(case) is None or subjects[case] in row["excludedSubjectIds"] for case in image):
            raise ValueError("Unknown gallery case or patient leakage")
        for scenario in ("shared_query", "source_attribute_query"):
            entry = row["scenarios"][scenario]
            if set(entry["bgeOrder"]) != set(image) or set(entry["jointOrder"]) != set(image):
                raise ValueError("Reranking changed the candidate set")
            if set(entry["scores"]) != set(image):
                raise ValueError("BGE scores do not cover candidate pool")
            expected_bge = sorted(image, key=lambda case: (-float(entry["scores"][case]), case))
            if entry["bgeOrder"] != expected_bge:
                raise ValueError("BGE ranking differs from recorded scores")
            image_rank = {case: index for index, case in enumerate(image, 1)}
            bge_rank = {case: index for index, case in enumerate(expected_bge, 1)}
            k = diagnostics["rrfK"]
            expected_joint = sorted(image, key=lambda case: (
                -(1 / (k + image_rank[case]) + 1 / (k + bge_rank[case])), case))
            if entry["jointOrder"] != expected_joint:
                raise ValueError("Joint ranking differs from RRF scores")
            ranking_checks += 1
        pool_sizes.append(len(image))
        expected_pairs.update((row["queryCaseId"], case) for case in image)
    if pair_ids != expected_pairs:
        raise ValueError("Adjudication queue does not match ranking pools")
    for row in pairs:
        if row["candidateSubjectId"] != subjects[row["candidateCaseId"]]:
            raise ValueError("Queue candidate patient mismatch")
    status_counts = Counter(row["labelStatus"] for row in pairs)
    judged = [row for row in pairs if row["labelStatus"] == "ADJUDICATED" and row["relevance"] is not None]
    incomplete_count = len(pairs) - len(judged)
    return {
        "schema": "lidc-ranking-audit-v1",
        "technicalOnly": True,
        "clinicalEvaluation": False,
        "sourceSchema": diagnostics["schema"],
        "modelRevisions": diagnostics["modelRevisions"],
        "pipeline": diagnostics["pipeline"],
        "galleryLesions": len(records),
        "galleryPatients": len(set(subjects.values())),
        "queries": len(outcomes),
        "queryPatients": len({row["querySubjectId"] for row in outcomes}),
        "queriesBySplit": dict(splits),
        "poolSizeMin": min(pool_sizes),
        "poolSizeMax": max(pool_sizes),
        "candidatePairs": len(pairs),
        "adjudicatedPairs": len(judged),
        "unjudgedPairs": incomplete_count,
        "labelStatuses": dict(status_counts),
        "patientIsolationVerified": True,
        "sameCandidateSetVerified": True,
        "rankingRecalculationsVerified": ranking_checks,
        "rankingScenarios": diagnostics["summary"],
        "wholeGalleryRecallAtK": None,
        "poolConditionalRecallAtK": None,
        "ndcgAtK": None,
        "mrr": None,
        "sotaComparable": False,
        "limitations": [
            "All candidates were selected by image top-50; BGE and RRF only rerank that pool.",
            "Unjudged cross-patient pairs are not negative labels.",
            "Whole-gallery recall needs relevance assessment beyond the image top-50 pool.",
            "Queries use source SR attributes, not independent physician-authored text.",
            "LIDC may overlap model training; the index is research-only and source ROIs are not physician-reviewed.",
        ],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--queue", type=Path, required=True)
    parser.add_argument("--gallery", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = audit(load(args.diagnostics), load(args.queue), load(args.gallery))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: result[key] for key in ("queries", "candidatePairs", "adjudicatedPairs", "patientIsolationVerified", "sotaComparable")}, ensure_ascii=False))


if __name__ == "__main__":
    main()
