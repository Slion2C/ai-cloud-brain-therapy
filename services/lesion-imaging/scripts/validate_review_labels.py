"""Validate blinded lesion-pair review exports before metric calculation."""

from __future__ import annotations

import argparse
import json
from collections import Counter
from pathlib import Path
from typing import Any


VALID_STATUSES = {"PENDING_CLINICAL_ADJUDICATION", "BLINDED_REVIEW", "DISPUTED", "ADJUDICATED"}


def _relevance(value: Any, field: str) -> int:
    if isinstance(value, bool) or not isinstance(value, int) or value < 0:
        raise ValueError(f"{field} must be a non-negative integer")
    return value


def validate(payload: dict[str, Any]) -> dict[str, Any]:
    if payload.get("schema") != "lidc-relevance-review-queue-v1":
        raise ValueError("unexpected review queue schema")
    pairs = payload.get("pairs")
    if not isinstance(pairs, list) or not pairs:
        raise ValueError("review queue pairs must be non-empty")
    seen = set()
    statuses = Counter()
    disagreements = 0
    adjudicated = 0
    for index, pair in enumerate(pairs):
        pair_id = pair.get("pairId")
        if not isinstance(pair_id, str) or not pair_id or pair_id in seen:
            raise ValueError(f"pairs[{index}].pairId must be unique")
        seen.add(pair_id)
        status = pair.get("labelStatus")
        if status not in VALID_STATUSES:
            raise ValueError(f"pairs[{index}] has invalid labelStatus")
        statuses[status] += 1
        relevance = pair.get("relevance")
        review_a = pair.get("reviewerA")
        review_b = pair.get("reviewerB")
        if status == "PENDING_CLINICAL_ADJUDICATION":
            if relevance is not None or review_a is not None or review_b is not None:
                raise ValueError("pending pair must not contain a hidden label")
            continue
        if status == "BLINDED_REVIEW":
            if relevance is not None:
                raise ValueError("blinded pair must not contain final relevance")
            continue
        if status == "DISPUTED":
            if review_a is None or review_b is None:
                raise ValueError("disputed pair requires two reviewer labels")
            _relevance(review_a, "reviewerA")
            _relevance(review_b, "reviewerB")
            if review_a == review_b:
                raise ValueError("equal reviewer labels cannot remain disputed")
            disagreements += 1
            if relevance is not None:
                raise ValueError("disputed pair must not contain final relevance")
            continue
        if status == "ADJUDICATED":
            if pair.get("adjudicatedBy") in (None, "") or pair.get("rationale") in (None, ""):
                raise ValueError("adjudicated pair requires adjudicator and rationale")
            _relevance(relevance, "relevance")
            if review_a is not None:
                _relevance(review_a, "reviewerA")
            if review_b is not None:
                _relevance(review_b, "reviewerB")
            adjudicated += 1
    return {"schema": "lidc-review-label-audit-v1", "clinicalEvaluation": False,
            "pairCount": len(pairs), "adjudicatedPairs": adjudicated,
            "unscorablePairs": len(pairs) - adjudicated, "disagreements": disagreements,
            "labelStatuses": dict(statuses),
            "metricsMayRun": adjudicated == len(pairs),
            "reason": None if adjudicated == len(pairs) else "所有候选对必须完成审核或仲裁后才可计算指标"}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = validate(json.loads(args.input.read_text(encoding="utf-8")))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
