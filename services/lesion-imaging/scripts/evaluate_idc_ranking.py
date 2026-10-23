"""Technical image/BGE/joint ranking comparison on the IDC candidate batch."""

from __future__ import annotations

import argparse
import json
import time
from pathlib import Path
from typing import Any

import numpy as np

from lesion.algorithms import crops, normalized
from lesion.models import ImageEncoder, Reranker


def _order(scores: list[float]) -> list[int]:
    return sorted(range(len(scores)), key=lambda index: (-scores[index], index))


def _rrf(image_order: list[int], text_order: list[int], k: int) -> list[int]:
    score = {index: 0.0 for index in image_order}
    for rank, index in enumerate(image_order):
        score[index] += 1.0 / (k + rank + 1)
    for rank, index in enumerate(text_order):
        score[index] += 1.0 / (k + rank + 1)
    return sorted(score, key=lambda index: (-score[index], index))


def _result(order: list[int], scores: list[float], rows: list[dict[str, Any]]) -> list[dict[str, Any]]:
    return [{"caseId": rows[index]["caseId"], "subjectId": rows[index]["subjectId"], "score": float(scores[index]), "rank": rank + 1} for rank, index in enumerate(order)]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--rrf-k", type=int, default=60)
    args = parser.parse_args()
    rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    if not rows:
        raise ValueError("candidate batch must contain at least one lesion")
    started = time.monotonic()
    vectors = []
    with ImageEncoder() as encoder:
        for row in rows:
            volume = np.load(row["volumePath"], allow_pickle=False)
            metadata = json.loads(Path(row["metadataPath"]).read_text(encoding="utf-8"))
            images = crops(volume, row["box"], metadata["spacing"])
            vectors.append(encoder.encode_lesion(images))
    matrix = normalized(vectors).astype(np.float32)
    shared_query = "肺结节，公开人工标注区域"
    text_scores: list[list[float]] = []
    with Reranker() as reranker:
        for _ in rows:
            text_scores.append([reranker.score(shared_query, candidate["excerpt"]) for candidate in rows])
    outcomes = []
    for query_index, row in enumerate(rows):
        eligible = [index for index, candidate in enumerate(rows) if index != query_index and candidate["subjectId"] != row["subjectId"]]
        image_scores = [float(np.dot(matrix[query_index], matrix[index])) if index in eligible else float("-inf") for index in range(len(rows))]
        bge = [score if index in eligible else float("-inf") for index, score in enumerate(text_scores[query_index])]
        image_order = [index for index in _order(image_scores) if index in eligible]
        text_order = [index for index in _order(bge) if index in eligible]
        joint_order = _rrf(image_order, text_order, args.rrf_k)
        outcomes.append({
            "queryCaseId": row["caseId"],
            "excludedSubjectIds": [row["subjectId"]],
            "sharedQuery": shared_query,
            "imageOnly": _result(image_order, image_scores, rows),
            "bgeOnly": _result(text_order, bge, rows),
            "jointRRF": [{"caseId": rows[index]["caseId"], "subjectId": rows[index]["subjectId"], "rank": rank + 1} for rank, index in enumerate(joint_order)],
        })
    result = {
        "schema": "idc-image-bge-joint-ranking-v1",
        "technicalOnly": True,
        "clinicalEvaluation": False,
        "relevanceLabels": "NONE: rankings are score-behavior diagnostics until qualified relevance labels are added",
        "patientIsolation": "verified: one distinct subject per candidate and query subject excluded",
        "candidateCount": len(rows),
        "subjectCount": len({row["subjectId"] for row in rows}),
        "multipleLesionsPerSubject": len({row["subjectId"] for row in rows}) < len(rows),
        "embeddingDimensions": int(matrix.shape[1]),
        "rrfK": args.rrf_k,
        "elapsedSeconds": time.monotonic() - started,
        "outcomes": outcomes,
        "limitation": "A shared text query intentionally tests BGE text dominance; this is not a SOTA or clinical performance claim.",
    }
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"candidateCount": len(rows), "embeddingDimensions": int(matrix.shape[1]), "elapsedSeconds": result["elapsedSeconds"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
