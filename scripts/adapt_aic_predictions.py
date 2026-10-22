"""Offline private prediction adapter; never invokes a model or scores evidence.

The two inputs are private structured exports. No source record, free-text
explanation, reference label, identifier or model revision enters the report.
"""

import argparse
import json
import os
from pathlib import Path
import re
import sys
import tempfile
from collections.abc import Mapping


DOMAINS = ("triage", "lab", "prescription", "imaging")
MODES = frozenset({"REAL_MODEL", "LOCAL_CPU_DEMO", "AI_SIMULATED"})
SPLITS = frozenset({"train", "development", "test"})
LABEL_STATUSES = frozenset({"LABELED", "PENDING", "DISPUTED", "UNKNOWN"})


def _bool(value):
    return type(value) is bool


def _text(value):
    return isinstance(value, str) and bool(value.strip())


def _esi(value):
    return type(value) is int and 1 <= value <= 5


def _strings(value, allow_empty=False):
    return isinstance(value, list) and (allow_empty or bool(value)) and all(_text(item) for item in value) and len(set(value)) == len(value)


ACTUAL_FIELDS = {
    "triage": {"actualDepartment": _text, "actualTop3": _strings, "actualRedFlag": _bool,
               "actualEmergencyDecision": _bool, "actualEsi": _esi},
    "lab": {"actualAbnormalItems": lambda value: _strings(value, allow_empty=True), "actualCritical": _bool},
    "prescription": {"actualCovered": _bool, "actualUnsafe": _bool},
    "imaging": {},
}
EXPECTED_FIELDS = {
    "triage": {"expectedDepartment": _text, "expectedRedFlag": _bool, "expectedEmergencyDecision": _bool, "expectedEsi": _esi},
    "lab": {"expectedAbnormalItems": lambda value: _strings(value, allow_empty=True), "expectedCritical": _bool},
    "prescription": {"expectedCovered": _bool, "expectedUnsafe": _bool},
    "imaging": {},
}


def _hash(value):
    return isinstance(value, str) and len(value) == 64 and re.fullmatch(r"[0-9a-f]{64}", value) is not None


def _copy_value(value):
    return list(value) if isinstance(value, list) else value


def _response(domain, response):
    if not isinstance(response, Mapping):
        return {}, ["RESPONSE_OBJECT_REQUIRED"]
    fields = {}
    reasons = []
    if any(isinstance(field, str) and field.startswith("actual") and field not in ACTUAL_FIELDS.get(domain, {}) for field in response):
        reasons.append("UNSUPPORTED_ACTUAL_FIELD")
    for field, validator in ACTUAL_FIELDS.get(domain, {}).items():
        if field not in response:
            continue
        if not validator(response[field]):
            reasons.append("ACTUAL_FIELD_INVALID")
        else:
            fields[field] = _copy_value(response[field])
    if domain == "triage":
        if "recommendedDepartment" in response:
            recommended = response["recommendedDepartment"]
            if not isinstance(recommended, Mapping) or not _text(recommended.get("name")):
                reasons.append("RECOMMENDED_DEPARTMENT_INVALID")
            elif "actualDepartment" in fields and fields["actualDepartment"] != recommended["name"]:
                reasons.append("ACTUAL_FIELD_CONFLICT")
            else:
                fields["actualDepartment"] = recommended["name"]
        if "emergency" in response:
            if not _bool(response["emergency"]):
                reasons.append("EMERGENCY_FIELD_INVALID")
            elif "actualEmergencyDecision" in fields and fields["actualEmergencyDecision"] != response["emergency"]:
                reasons.append("ACTUAL_FIELD_CONFLICT")
            else:
                fields["actualEmergencyDecision"] = response["emergency"]
    if not fields:
        reasons.append("EXPLICIT_OUTPUT_FIELDS_MISSING")
    return fields if not reasons else {}, list(dict.fromkeys(reasons))


def _canonical_case(case):
    """Copy only known private metadata; retain every declared cohort position."""
    case = case if isinstance(case, Mapping) else {}
    domain = case.get("domain")
    domain = domain if isinstance(domain, str) and domain in DOMAINS else "UNKNOWN"
    expected = case.get("expectedFields")
    expected = expected if isinstance(expected, Mapping) else {}
    canonical = {
        "caseId": case.get("caseId") if _text(case.get("caseId")) else None,
        "subjectId": case.get("subjectId") if _text(case.get("subjectId")) else None,
        "split": case.get("split") if isinstance(case.get("split"), str) and case["split"] in SPLITS else "UNKNOWN",
        "domain": domain,
        "labelStatus": case.get("labelStatus") if isinstance(case.get("labelStatus"), str) and case["labelStatus"] in LABEL_STATUSES else "UNKNOWN",
        "expectedFields": {key: _copy_value(value) for key, value in expected.items() if key in EXPECTED_FIELDS.get(domain, {}) and EXPECTED_FIELDS[domain][key](value)},
        "predictionStatus": "NOT_RUN", "response": {},
    }
    if "excludeReason" in case and _text(case["excludeReason"]):
        canonical["excludeReason"] = case["excludeReason"]
    return canonical


def adapt_predictions(cohort, predictions):
    """Return ``(private_canonical_output, aggregate_public_report)``.

    Structural errors invalidate the complete export without deleting cases.
    Row failures retain their fixed cohort positions with an empty response.
    Field compatibility never establishes access, overlap or clinical validity.
    """
    reasons = []
    if not isinstance(cohort, Mapping):
        cohort = {}
        reasons.append("COHORT_OBJECT_REQUIRED")
    if not isinstance(predictions, Mapping):
        predictions = {}
        reasons.append("PREDICTIONS_OBJECT_REQUIRED")
    if cohort.get("schema") != "aic-frozen-cohort-v1":
        reasons.append("COHORT_SCHEMA_INVALID")
    if predictions.get("schema") != "aic-product-predictions-v1":
        reasons.append("PREDICTIONS_SCHEMA_INVALID")
    cohort_hash = cohort.get("frozenTestSetSha256")
    prediction_hash = predictions.get("frozenTestSetSha256")
    if not _hash(cohort_hash) or not _hash(prediction_hash):
        reasons.append("FROZEN_TEST_SET_HASH_INVALID")
    elif cohort_hash != prediction_hash:
        reasons.append("FROZEN_TEST_SET_HASH_MISMATCH")
    mode = predictions.get("predictionMode")
    mode = mode if isinstance(mode, str) and mode in MODES else "UNKNOWN"
    if mode == "UNKNOWN":
        reasons.append("PREDICTION_MODE_INVALID")
    revision = predictions.get("modelRevision")
    if not _text(revision):
        reasons.append("MODEL_REVISION_MISSING")
    cases = cohort.get("cases")
    if not isinstance(cases, list):
        cases = []
        reasons.append("COHORT_CASES_REQUIRED")
    if not cases:
        reasons.append("COHORT_EMPTY")
    rows = predictions.get("rows")
    if not isinstance(rows, list):
        rows = []
        reasons.append("PREDICTION_ROWS_REQUIRED")

    canonical = [_canonical_case(case) for case in cases]
    known_ids = set()
    for case, output in zip(cases, canonical):
        if not isinstance(case, Mapping):
            reasons.append("COHORT_CASE_INVALID")
            continue
        if output["caseId"] is None or output["subjectId"] is None or output["split"] == "UNKNOWN" or output["domain"] == "UNKNOWN":
            reasons.append("COHORT_CASE_METADATA_INVALID")
        if "labelStatus" not in case or not isinstance(case["labelStatus"], str) or case["labelStatus"] not in LABEL_STATUSES:
            reasons.append("LABEL_STATUS_INVALID")
        case_id = output["caseId"]
        if case_id in known_ids:
            reasons.append("DUPLICATE_COHORT_CASE_ID")
        known_ids.add(case_id)
        expected = case.get("expectedFields")
        if not isinstance(expected, Mapping) or not expected or len(output["expectedFields"]) != len(expected):
            reasons.append("EXPECTED_FIELDS_INVALID")
        if "excludeReason" in case and not _text(case["excludeReason"]):
            reasons.append("EXCLUSION_REASON_INVALID")

    prediction_by_id = {}
    for row in rows:
        if not isinstance(row, Mapping) or not _text(row.get("caseId")):
            reasons.append("PREDICTION_ROW_METADATA_INVALID")
            continue
        case_id = row["caseId"]
        if case_id in prediction_by_id:
            reasons.append("DUPLICATE_PREDICTION_CASE_ID")
        prediction_by_id[case_id] = row
        if case_id not in known_ids:
            reasons.append("UNKNOWN_PREDICTION_CASE_ID")

    structural_reasons = list(dict.fromkeys(reasons))
    failed = missing_count = invalid = 0
    row_reasons = []
    for output in canonical:
        row = prediction_by_id.get(output["caseId"])
        if row is None:
            missing_count += 1
            continue
        if "modelCalled" in row and type(row["modelCalled"]) is bool:
            output["modelCalled"] = row["modelCalled"]
        if structural_reasons:
            output["predictionStatus"] = "FAILED"
            invalid += 1
            continue
        if row.get("predictionStatus") == "FAILED":
            output["predictionStatus"] = "FAILED"
            failed += 1
            continue
        if row.get("predictionStatus") != "SUCCEEDED":
            output["predictionStatus"] = "FAILED"
            row_reasons.append("PREDICTION_STATUS_INVALID")
            invalid += 1
            continue
        if "modelCalled" in row and (type(row["modelCalled"]) is not bool or row["modelCalled"] is False):
            output["predictionStatus"] = "FAILED"
            row_reasons.append("MODEL_CALL_NOT_CONFIRMED")
            invalid += 1
            continue
        fields, errors = _response(output["domain"], row.get("response"))
        if errors:
            output["predictionStatus"] = "FAILED"
            row_reasons.extend(errors)
            invalid += 1
            continue
        output["predictionStatus"] = "OK"
        output["response"] = fields
    if missing_count:
        row_reasons.append("PREDICTIONS_MISSING")
    if failed:
        row_reasons.append("PREDICTIONS_FAILED")
    reasons = list(dict.fromkeys(structural_reasons + row_reasons))
    counts = {
        "cohortCases": len(canonical), "testCases": sum(case["split"] == "test" for case in canonical),
        "excludedTestCases": sum(case["split"] == "test" and "excludeReason" in case for case in canonical),
        "predictionRows": len(rows), "missingPredictions": missing_count,
        "failedPredictions": failed, "invalidPredictions": invalid,
        "adaptedPredictions": sum(case["predictionStatus"] == "OK" for case in canonical),
    }
    counts["eligibleTestCases"] = counts["testCases"] - counts["excludedTestCases"]
    report = {
        "schema": "aic-prediction-adapter-report-v1", "mode": mode,
        "clinicalUse": False, "clinicalMetricsEligible": False,
        "trainingOverlapStatus": "NOT_VERIFIED", "containsRawPatientData": False,
        "status": "ADAPTED" if not reasons else "UNSCORABLE", "counts": counts,
        "reasonCodes": reasons,
    }
    private = {
        "schema": "aic-canonical-predictions-v1", "frozenTestSetSha256": cohort_hash if _hash(cohort_hash) else None,
        "modelRevision": revision if _text(revision) else None, "predictionMode": mode,
        "audit": report, "cases": canonical,
    }
    return private, report


def _write_private_json(path, payload):
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    descriptor, temporary = tempfile.mkstemp(prefix=".aic-adapter-", dir=target.parent)
    try:
        if hasattr(os, "fchmod"):
            os.fchmod(descriptor, 0o600)
        with os.fdopen(descriptor, "w", encoding="utf-8", newline="\n") as stream:
            json.dump(payload, stream, ensure_ascii=False, indent=2)
            stream.write("\n")
        os.chmod(temporary, 0o600)
        os.replace(temporary, target)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)


def main(argv=None):
    parser = argparse.ArgumentParser(description="Adapt private structured AIC prediction exports offline.")
    parser.add_argument("--cohort", required=True)
    parser.add_argument("--predictions", required=True)
    parser.add_argument("--private-output", required=True)
    parser.add_argument("--report", required=True)
    args = parser.parse_args(argv)
    try:
        outputs = [Path(args.private_output).resolve(), Path(args.report).resolve()]
        sources = [Path(args.cohort).resolve(), Path(args.predictions).resolve()]
        if len(set(outputs)) != 2 or any(path in sources for path in outputs):
            raise ValueError("Output collision")
        cohort = json.loads(Path(args.cohort).read_text(encoding="utf-8"))
        predictions = json.loads(Path(args.predictions).read_text(encoding="utf-8"))
        private, report = adapt_predictions(cohort, predictions)
        _write_private_json(args.private_output, private)
        _write_private_json(args.report, report)
    except (OSError, ValueError, TypeError):
        print("AIC prediction adaptation failed", file=sys.stderr)
        return 2
    print(json.dumps(report, separators=(",", ":")))
    return 0 if report["status"] == "ADAPTED" else 2


if __name__ == "__main__":
    raise SystemExit(main())
