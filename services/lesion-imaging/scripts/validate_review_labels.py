"""Validate blinded lesion-pair review exports before metric calculation."""

from __future__ import annotations

import argparse
import json
from collections import Counter
from datetime import datetime, timedelta
from pathlib import Path
from typing import Any


VALID_STATUSES = {"PENDING_CLINICAL_ADJUDICATION", "BLINDED_REVIEW", "DISPUTED", "ADJUDICATED"}
CLINICAL_LABEL_SCHEMA = "aic-clinical-labels-v1"
CLINICAL_LABEL_SCHEMA_V2 = "aic-clinical-labels-v2"


def _relevance(value: Any, field: str) -> int:
    if isinstance(value, bool) or not isinstance(value, int) or value < 0:
        raise ValueError(f"{field} must be a non-negative integer")
    return value


def validate(payload: dict[str, Any]) -> dict[str, Any]:
    if payload.get("schema") == CLINICAL_LABEL_SCHEMA_V2:
        return _validate_clinical_labels_v2(payload)
    if payload.get("schema") == CLINICAL_LABEL_SCHEMA:
        return _validate_clinical_labels(payload)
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


def _validate_clinical_labels(payload: dict[str, Any]) -> dict[str, Any]:
    """Validate single-expert labels without turning an incomplete set into metrics.

    The label payload is deliberately domain-neutral: clinical teams own the allowed label
    vocabulary, while this gate guarantees traceability and repeat annotation bookkeeping.
    """
    version = payload.get("labelVersion")
    expert = payload.get("expert")
    annotations = payload.get("annotations")
    repeats = payload.get("repeatAnnotations", [])
    if not isinstance(version, str) or not version.strip():
        raise ValueError("labelVersion is required")
    if not isinstance(expert, dict) or not expert.get("id") or not expert.get("role"):
        raise ValueError("expert.id and expert.role are required")
    if not isinstance(annotations, list) or not annotations:
        raise ValueError("annotations must be non-empty")
    if not isinstance(repeats, list):
        raise ValueError("repeatAnnotations must be a list")

    ids: set[str] = set()
    complete = 0
    annotation_times: dict[str, datetime] = {}
    for index, item in enumerate(annotations):
        _require_trace_fields(item, index, "annotations")
        case_id = item["caseId"]
        if case_id in ids:
            raise ValueError(f"annotations[{index}].caseId must be unique")
        ids.add(case_id)
        annotation_times[case_id] = _parse_timestamp(item["annotatedAt"], index, "annotations")
        status = item.get("status", "LABELED")
        if status not in {"LABELED", "PENDING"}:
            raise ValueError(f"annotations[{index}].status is invalid")
        if status == "LABELED":
            if not isinstance(item.get("label"), dict) or not item["label"]:
                raise ValueError(f"annotations[{index}].label must be a non-empty object")
            complete += 1

    repeat_ids: set[str] = set()
    repeats_complete = 0
    repeat_matches = 0
    by_case = {item["caseId"]: item for item in annotations}
    for index, item in enumerate(repeats):
        _require_trace_fields(item, index, "repeatAnnotations")
        case_id = item["caseId"]
        if case_id not in by_case:
            raise ValueError(f"repeatAnnotations[{index}].caseId is not in annotations")
        if case_id in repeat_ids:
            raise ValueError(f"repeatAnnotations[{index}].caseId must be unique")
        repeat_ids.add(case_id)
        repeat_time = _parse_timestamp(item["annotatedAt"], index, "repeatAnnotations")
        if repeat_time < annotation_times[case_id] + timedelta(days=7):
            raise ValueError(f"repeatAnnotations[{index}].annotatedAt must be at least 7 days after the original annotation")
        if item.get("labelVersion") != version:
            raise ValueError(f"repeatAnnotations[{index}].labelVersion must match labelVersion")
        repeat_status = item.get("status", "LABELED")
        if repeat_status not in {"LABELED", "PENDING"}:
            raise ValueError(f"repeatAnnotations[{index}].status is invalid")
        if repeat_status == "LABELED":
            if not isinstance(item.get("label"), dict) or not item["label"]:
                raise ValueError(f"repeatAnnotations[{index}].label must be a non-empty object")
            repeats_complete += 1
            if item["label"] == by_case[case_id].get("label"):
                repeat_matches += 1

    return {
        "schema": "aic-clinical-label-audit-v1",
        "singleExpert": True,
        "interRaterAgreement": None,
        "annotationCount": len(annotations),
        "completeAnnotations": complete,
        "repeatAnnotationCount": len(repeats),
        "completeRepeatAnnotations": repeats_complete,
        "repeatExactAgreement": (repeat_matches / repeats_complete) if repeats_complete else None,
        "metricsMayRun": complete == len(annotations) and repeats_complete == len(repeats),
        "reason": None if complete == len(annotations) and repeats_complete == len(repeats)
        else "单专家标签或重复标注未完成，医学指标不可计算",
    }


def _validate_clinical_labels_v2(payload: dict[str, Any]) -> dict[str, Any]:
    """Validate the patient-level v2 contract used by AIC clinical evaluation.

    A row is never silently removed from a denominator: incomplete or disputed rows
    are reported as unscorable. A subject may occur once in a split; repeat labels
    must point to the original annotation and be at least seven days later.
    """
    version = payload.get("labelVersion")
    domain = payload.get("domain")
    split = payload.get("split")
    expert = payload.get("expert")
    annotations = payload.get("annotations")
    repeats = payload.get("repeatAnnotations", [])
    if not isinstance(version, str) or not version.strip():
        raise ValueError("labelVersion is required")
    if domain not in {"triage", "lab", "prescription", "imaging", "evidence"}:
        raise ValueError("domain is invalid")
    valid_splits = {"train", "development", "test"}
    if isinstance(split, list):
        if not split or any(value not in valid_splits for value in split) or len(set(split)) != len(split):
            raise ValueError("split is invalid")
        root_splits = set(split)
    elif split in valid_splits:
        root_splits = {split}
    else:
        raise ValueError("split is invalid")
    if not isinstance(expert, dict) or not expert.get("id") or not expert.get("role"):
        raise ValueError("expert.id and expert.role are required")
    if not isinstance(annotations, list) or not annotations:
        raise ValueError("annotations must be non-empty")
    if not isinstance(repeats, list):
        raise ValueError("repeatAnnotations must be a list")
    split_audit = payload.get("splitAudit")
    if not isinstance(split_audit, dict) or split_audit.get("patientDisjoint") is not True:
        raise ValueError("splitAudit.patientDisjoint must be true")
    annotation_audit = payload.get("annotationAudit")
    if not isinstance(annotation_audit, dict):
        raise ValueError("annotationAudit is required")
    rater_ids = annotation_audit.get("raterIds")
    if (not isinstance(rater_ids, list) or len(rater_ids) < 2
            or any(not isinstance(rater_id, str) or not rater_id.strip() for rater_id in rater_ids)
            or len(set(rater_ids)) != len(rater_ids)):
        raise ValueError("annotationAudit.raterIds must contain at least two unique raters")
    if annotation_audit.get("adjudicatorRequired") is not True:
        raise ValueError("annotationAudit.adjudicatorRequired must be true")
    if annotation_audit.get("adjudicationStatus") != "COMPLETE":
        raise ValueError("annotationAudit.adjudicationStatus must be COMPLETE")
    if not annotation_audit.get("adjudicatorId") or not annotation_audit.get("checkedAt"):
        raise ValueError("completed annotationAudit requires adjudicatorId and checkedAt")
    _parse_timestamp(annotation_audit["checkedAt"], 0, "annotationAudit")
    training_overlap = payload.get("trainingOverlap")
    if not isinstance(training_overlap, dict) or training_overlap.get("status") != "VALIDATED":
        raise ValueError("trainingOverlap.status must be VALIDATED")
    if training_overlap.get("overlapCount") != 0:
        raise ValueError("trainingOverlap.overlapCount must be 0")
    if not training_overlap.get("checkedAt") or not training_overlap.get("method"):
        raise ValueError("trainingOverlap requires checkedAt and method")
    _parse_timestamp(training_overlap["checkedAt"], 0, "trainingOverlap")

    ids: set[str] = set()
    cases: set[str] = set()
    subjects: set[str] = set()
    annotation_times: dict[str, datetime] = {}
    complete = 0
    for index, item in enumerate(annotations):
        if not isinstance(item, dict):
            raise ValueError(f"annotations[{index}] must be an object")
        if item.get("repeatOf"):
            raise ValueError(f"annotations[{index}] repeatOf must be placed in repeatAnnotations")
        for field in ("annotationId", "caseId", "subjectId", "source", "reason", "labelVersion", "annotatedAt", "split"):
            value = item.get(field)
            if not isinstance(value, str) or not value.strip():
                raise ValueError(f"annotations[{index}].{field} is required")
        if item["labelVersion"] != version:
            raise ValueError(f"annotations[{index}] labelVersion must match the root")
        if item["split"] not in root_splits:
            raise ValueError(f"annotations[{index}] split must be in the declared root splits")
        if item["annotationId"] in ids:
            raise ValueError(f"annotations[{index}].annotationId must be unique")
        if item["caseId"] in cases:
            raise ValueError(f"annotations[{index}].caseId must be unique")
        if item["subjectId"] in subjects:
            raise ValueError(f"annotations[{index}].subjectId must be unique; use repeatAnnotations for repeats")
        ids.add(item["annotationId"])
        cases.add(item["caseId"])
        subjects.add(item["subjectId"])
        annotation_times[item["annotationId"]] = _parse_timestamp(item["annotatedAt"], index, "annotations")
        if item.get("status") not in {"LABELED", "PENDING", "DISPUTED"}:
            raise ValueError(f"annotations[{index}].status is invalid")
        if item.get("status") == "LABELED":
            if not isinstance(item.get("label"), dict) or not item["label"]:
                raise ValueError(f"annotations[{index}].label must be a non-empty object")
            complete += 1

    repeat_ids: set[str] = set()
    repeats_complete = 0
    repeat_subjects: set[str] = set()
    for index, item in enumerate(repeats):
        if not isinstance(item, dict):
            raise ValueError(f"repeatAnnotations[{index}] must be an object")
        for field in ("annotationId", "repeatOf", "caseId", "subjectId", "source", "reason", "labelVersion", "annotatedAt", "split", "repeatReason"):
            value = item.get(field)
            if not isinstance(value, str) or not value.strip():
                raise ValueError(f"repeatAnnotations[{index}].{field} is required")
        if item["annotationId"] in ids or item["annotationId"] in repeat_ids:
            raise ValueError(f"repeatAnnotations[{index}].annotationId must be unique")
        if item["repeatOf"] not in annotation_times:
            raise ValueError(f"repeatAnnotations[{index}].repeatOf must reference an original annotation")
        original = next(row for row in annotations if row["annotationId"] == item["repeatOf"])
        if item["caseId"] != original["caseId"] or item["subjectId"] != original["subjectId"]:
            raise ValueError(f"repeatAnnotations[{index}] caseId/subjectId must match the original")
        if item["labelVersion"] != version:
            raise ValueError(f"repeatAnnotations[{index}] labelVersion must match the root")
        if item["split"] not in root_splits:
            raise ValueError(f"repeatAnnotations[{index}] split must be in the declared root splits")
        repeat_time = _parse_timestamp(item["annotatedAt"], index, "repeatAnnotations")
        if repeat_time < annotation_times[item["repeatOf"]] + timedelta(days=7):
            raise ValueError(f"repeatAnnotations[{index}].annotatedAt must be at least 7 days after the original")
        repeat_ids.add(item["annotationId"])
        repeat_subjects.add(item["subjectId"])
        if item.get("status") not in {"LABELED", "PENDING", "DISPUTED"}:
            raise ValueError(f"repeatAnnotations[{index}].status is invalid")
        if item.get("status") == "LABELED":
            if not isinstance(item.get("label"), dict) or not item["label"]:
                raise ValueError(f"repeatAnnotations[{index}].label must be a non-empty object")
            repeats_complete += 1

    complete_ready = complete == len(annotations) and repeats_complete == len(repeats)
    return {
        "schema": "aic-clinical-label-audit-v2",
        "domain": domain,
        "split": split,
        "patientDisjoint": True,
        "annotationCount": len(annotations),
        "uniqueSubjectCount": len(subjects),
        "completeAnnotations": complete,
        "repeatAnnotationCount": len(repeats),
        "completeRepeatAnnotations": repeats_complete,
        "metricsMayRun": complete_ready,
        "reason": None if complete_ready else "存在 PENDING 或 DISPUTED 标签，医学指标不可计算",
    }


def _require_trace_fields(item: Any, index: int, collection: str) -> None:
    if not isinstance(item, dict):
        raise ValueError(f"{collection}[{index}] must be an object")
    for field in ("caseId", "source", "reason", "labelVersion", "annotatedAt"):
        value = item.get(field)
        if not isinstance(value, str) or not value.strip():
            raise ValueError(f"{collection}[{index}].{field} is required")


def _parse_timestamp(value: str, index: int, collection: str) -> datetime:
    try:
        parsed = datetime.fromisoformat(value.strip().replace("Z", "+00:00"))
        if parsed.tzinfo is None:
            raise ValueError("timezone is required")
        return parsed
    except (TypeError, ValueError) as exc:
        raise ValueError(f"{collection}[{index}].annotatedAt must be an ISO-8601 timestamp with timezone") from exc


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
