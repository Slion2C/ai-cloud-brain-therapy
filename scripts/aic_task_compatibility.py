"""Audit declared AIC task/label semantics without reading data or calling models.

This registry establishes field compatibility, not clinical scoring eligibility.
Only approved field names and fixed status/reason codes enter aggregate reports.
"""

from collections.abc import Mapping


SCHEMA = "aic-task-compatibility-v1"
LABEL_STATUSES = frozenset({"LABELED", "PENDING", "DISPUTED", "UNKNOWN", "MISSING"})

# Keep semantic endpoints distinct even when one can be a useful research proxy.
# Adding an endpoint requires an explicit field pair, never a field-name guess.
TASK_REGISTRY = {
    "triage": {
        "productFields": ("actualEsi", "actualRedFlag", "actualEmergencyDecision", "actualDepartment", "actualTop3"),
        "referenceFields": ("expectedEsi", "expectedRedFlag", "expectedEmergencyDecision", "expectedDepartment"),
        "fieldPairs": {
            "actualEsi": "expectedEsi", "actualRedFlag": "expectedRedFlag",
            "actualEmergencyDecision": "expectedEmergencyDecision",
            "actualDepartment": "expectedDepartment", "actualTop3": "expectedDepartment",
        },
        "unsupportedReferenceFields": ("acuity", "expectedAcuity"),
    },
    "lab": {
        "productFields": ("actualCritical", "actualAbnormalItems"),
        "referenceFields": ("expectedCritical", "expectedAbnormalItems"),
        "fieldPairs": {"actualCritical": "expectedCritical", "actualAbnormalItems": "expectedAbnormalItems"},
        "unsupportedReferenceFields": ("abnormal", "expectedAbnormal"),
    },
    "prescription": {
        "productFields": ("actualUnsafe", "actualCovered"),
        "referenceFields": ("expectedUnsafe", "expectedCovered"),
        "fieldPairs": {"actualUnsafe": "expectedUnsafe", "actualCovered": "expectedCovered"},
        "unsupportedReferenceFields": ("knowledgeCoverage", "expectedKnowledgeCoverage"),
    },
    "imaging": {
        "productFields": ("actualCtLesionRelevance",),
        "referenceFields": ("expectedCtLesionRelevance",),
        "fieldPairs": {"actualCtLesionRelevance": "expectedCtLesionRelevance"},
        "unsupportedReferenceFields": ("cxr", "cxrLabel", "expectedCxrFinding", "expectedCxrRelevance"),
    },
}


def _declared_fields(descriptor, key, allowed):
    """Return allowlisted names; a malformed/unknown field never enters output."""
    code = "PRODUCT_FIELDS" if key == "productFields" else "REFERENCE_FIELDS"
    if key not in descriptor:
        return [], [f"{code}_MISSING"]
    values = descriptor[key]
    if not isinstance(values, (list, tuple)):
        return [], [f"{code}_INVALID"]
    reasons = []
    if not values:
        reasons.append(f"{code}_EMPTY")
    valid_names = sorted({value for value in values if isinstance(value, str) and value in allowed})
    if len(valid_names) != len(values):
        reasons.append(f"{code}_UNKNOWN_OR_DUPLICATED")
    return valid_names, reasons


def _mismatch_reasons(task, product, reference):
    reasons = []
    if task == "triage" and "actualEsi" in product and any(name in reference for name in ("acuity", "expectedAcuity")):
        reasons.append("ACUITY_IS_NOT_ESI")
    if task == "lab" and "actualCritical" in product and any(name in reference for name in ("abnormal", "expectedAbnormal", "expectedAbnormalItems")):
        reasons.append("ABNORMAL_IS_NOT_CRITICAL")
    if task == "prescription" and "actualUnsafe" in product and any(name in reference for name in ("knowledgeCoverage", "expectedKnowledgeCoverage", "expectedCovered")):
        reasons.append("KNOWLEDGE_COVERAGE_IS_NOT_UNSAFE")
    if task == "imaging" and any(name in reference for name in TASK_REGISTRY[task]["unsupportedReferenceFields"]):
        reasons.append("CXR_IS_NOT_CT")
    return reasons


def _task_report(task, descriptor):
    registry = TASK_REGISTRY[task]
    reasons = []
    if descriptor is None:
        descriptor = {}
        reasons.append("TASK_INPUT_MISSING")
    elif not isinstance(descriptor, Mapping):
        descriptor = {}
        reasons.append("TASK_INPUT_INVALID")

    product, product_reasons = _declared_fields(descriptor, "productFields", registry["productFields"])
    reference, reference_reasons = _declared_fields(
        descriptor, "referenceFields", (*registry["referenceFields"], *registry["unsupportedReferenceFields"])
    )
    reasons.extend(product_reasons)
    reasons.extend(reference_reasons)

    supplied_status = descriptor.get("labelStatus")
    if "labelStatus" not in descriptor:
        label_status = "MISSING"
        reasons.append("LABEL_STATUS_MISSING")
    elif not isinstance(supplied_status, str) or supplied_status not in LABEL_STATUSES:
        label_status = "UNKNOWN"
        reasons.append("LABEL_STATUS_INVALID")
    else:
        label_status = supplied_status
    if label_status != "LABELED":
        reasons.append("LABELS_NOT_FROZEN")

    reasons.extend(_mismatch_reasons(task, product, reference))
    if any(name in reference for name in registry["unsupportedReferenceFields"]):
        reasons.append("REFERENCE_SEMANTICS_UNSUPPORTED")
    missing_reference_count = sum(registry["fieldPairs"][field] not in reference for field in product)
    unused_reference_count = sum(field not in {registry["fieldPairs"][value] for value in product} for field in reference)
    if missing_reference_count:
        reasons.append("MATCHING_REFERENCE_FIELDS_MISSING")
    if unused_reference_count:
        reasons.append("REFERENCE_FIELDS_NOT_MATCHED_TO_PRODUCT")
    reasons = list(dict.fromkeys(reasons))
    compatible = not reasons
    return {
        "productFields": product, "referenceFields": reference, "labelStatus": label_status,
        "compatible": compatible, "status": "COMPATIBLE" if compatible else "UNSCORABLE",
        "blockers": reasons, "reasonCodes": reasons.copy(),
        "missingReferenceFieldCount": missing_reference_count,
        "unmatchedReferenceFieldCount": unused_reference_count,
        "clinicalMetricsEligible": False,
    }


def build_task_compatibility_report(task_inputs=None):
    """Build a deterministic aggregate-only registry/preparation report.

    ``task_inputs`` is a mapping from registry task names to descriptors with
    ``productFields``, ``referenceFields`` and ``labelStatus``. Unknown keys and
    descriptor metadata (IDs, free text and raw values) are never copied. A
    compatible field mapping does not prove human review, access authorization,
    patient isolation, model predictions or training/test independence.
    """
    input_reasons = []
    if task_inputs is None:
        task_inputs = {}
    elif not isinstance(task_inputs, Mapping):
        task_inputs = {}
        input_reasons.append("TASK_REGISTRY_INPUT_INVALID")
    unknown_task_count = sum(task not in TASK_REGISTRY for task in task_inputs)
    if unknown_task_count:
        input_reasons.append("UNKNOWN_TASKS_PRESENT")
    tasks = {task: _task_report(task, task_inputs.get(task)) for task in TASK_REGISTRY}
    compatible_count = sum(task["compatible"] for task in tasks.values())
    return {
        "schema": SCHEMA, "artifact": "aggregate-only-task-compatibility",
        "containsRawPatientData": False, "containsRawModelResponses": False,
        "clinicalMetricsEligible": False, "tasks": tasks,
        "summary": {
            "taskCount": len(tasks), "compatibleTasks": compatible_count,
            "blockedTasks": len(tasks) - compatible_count,
            "unknownTaskCount": unknown_task_count, "reasonCodes": input_reasons,
            "status": "COMPATIBLE" if compatible_count == len(tasks) and not input_reasons else "UNSCORABLE",
        },
    }
