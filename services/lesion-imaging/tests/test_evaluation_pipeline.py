import copy

import pytest

from scripts.evaluate_froc import evaluate
from scripts.freeze_evaluation import freeze
from scripts.validate_review_labels import validate


def test_froc_true_positive_false_positive_and_duplicate():
    scans = [
        {"scanId": "s1", "references": [{"referenceId": "r1", "center": [0, 0, 0], "diameterMm": 10}],
         "candidates": [{"center": [5, 0, 0], "probability": .9},
                        {"center": [0, 0, 0], "probability": .8},
                        {"center": [20, 0, 0], "probability": .7}]},
        {"scanId": "s2", "references": [], "candidates": []},
    ]
    report = evaluate(scans, bootstrap_samples=40, seed=2)
    assert report["points"][1]["truePositives"] == 1
    assert report["points"][-1]["falsePositives"] == 2
    assert report["points"][-1]["falsePositivesPerScan"] == 1
    assert report["confidenceInterval"]["samples"] == 40


def test_froc_rejects_invalid_geometry_and_ids():
    scan = {"scanId": "s", "references": [{"center": [0, 0, 0], "diameterMm": 0}], "candidates": []}
    with pytest.raises(ValueError, match="positive"):
        evaluate([scan])
    scan["references"][0]["diameterMm"] = 4
    with pytest.raises(ValueError, match="unique"):
        evaluate([scan, copy.deepcopy(scan)])


def test_froc_ignored_candidate_is_not_false_positive():
    report = evaluate([{"scanId": "s", "references": [{
        "center": [0, 0, 0], "diameterMm": 10, "ignored": True,
    }], "candidates": [
        {"center": [1, 0, 0], "probability": .9},
    ]}])
    assert report["points"][-1]["falsePositives"] == 0


def test_review_queue_stays_unscorable_until_all_pairs_adjudicated():
    queue = {"schema": "lidc-relevance-review-queue-v1", "pairs": [
        {"pairId": "a", "labelStatus": "PENDING_CLINICAL_ADJUDICATION", "relevance": None},
        {"pairId": "b", "labelStatus": "ADJUDICATED", "relevance": 1,
         "adjudicatedBy": "reader-3", "rationale": "matched morphology"},
    ]}
    assert validate(queue)["metricsMayRun"] is False
    queue["pairs"][0].update(labelStatus="ADJUDICATED", relevance=0,
                             adjudicatedBy="reader-3", rationale="different morphology")
    assert validate(queue)["metricsMayRun"] is True


def test_disputed_review_requires_arbitration():
    queue = {"schema": "lidc-relevance-review-queue-v1", "pairs": [
        {"pairId": "a", "labelStatus": "DISPUTED", "relevance": None, "reviewerA": 0, "reviewerB": 2},
    ]}
    assert validate(queue)["disagreements"] == 1
    assert not validate(queue)["metricsMayRun"]
    queue["pairs"][0]["relevance"] = 2
    with pytest.raises(ValueError, match="must not contain final"):
        validate(queue)


def test_freeze_rejects_patient_split_leakage():
    manifest = [{"caseId": "a", "subjectId": "p", "partition": "gallery"},
                {"caseId": "b", "subjectId": "p", "partition": "test"}]
    with pytest.raises(ValueError, match="Patient leakage"):
        freeze(manifest, {}, {}, {}, training_overlap="UNKNOWN")


def test_freeze_requires_provenance_for_confirmed_absent_training_overlap():
    with pytest.raises(ValueError, match="requires source"):
        freeze([], {"galleryLesions": 0, "outcomes": [], "queryCount": 0,
                    "pipeline": "p", "modelRevisions": {}},
               {"records": [], "pipeline": "p", "modelRevisions": {},
                "clinicalUse": False, "activeIndexModified": False}, {},
               training_overlap="CONFIRMED_ABSENT")


def test_single_expert_repeat_annotation_requires_seven_day_gap_and_timezone():
    payload = {
        "schema": "aic-clinical-labels-v1",
        "labelVersion": "labels-v1",
        "expert": {"id": "clinician-1", "role": "radiologist"},
        "annotations": [{"caseId": "case-1", "source": "manifest-v1", "reason": "clear finding",
                          "labelVersion": "labels-v1", "annotatedAt": "2026-01-01T10:00:00Z",
                          "status": "LABELED", "label": {"relevance": 2}}],
        "repeatAnnotations": [{"caseId": "case-1", "source": "manifest-v1", "reason": "repeat read",
                                "labelVersion": "labels-v1", "annotatedAt": "2026-01-05T10:00:00Z",
                                "status": "LABELED", "label": {"relevance": 2}}],
    }
    with pytest.raises(ValueError, match="7 days"):
        validate(payload)
    payload["repeatAnnotations"][0]["annotatedAt"] = "2026-01-08T10:00:00Z"
    result = validate(payload)
    assert result["repeatExactAgreement"] == 1


def test_v2_labels_require_two_raters_adjudication_and_zero_training_overlap():
    payload = {
        "schema": "aic-clinical-labels-v2", "labelVersion": "labels-v2", "domain": "triage", "split": "test",
        "expert": {"id": "clinician-1", "role": "clinician"},
        "annotationAudit": {"raterIds": ["rater-a", "rater-b"], "adjudicatorRequired": True,
                             "adjudicationStatus": "COMPLETE", "adjudicatorId": "rater-c",
                             "checkedAt": "2026-01-10T10:00:00Z"},
        "trainingOverlap": {"status": "VALIDATED", "overlapCount": 0,
                            "checkedAt": "2026-01-10T10:00:00Z", "method": "sha256"},
        "annotations": [{"annotationId": "a1", "caseId": "c1", "subjectId": "s1", "source": "fixture",
                          "reason": "technical fixture", "labelVersion": "labels-v2",
                          "status": "LABELED", "annotatedAt": "2026-01-01T10:00:00Z", "split": "test",
                          "label": {"redFlag": True}}],
        "repeatAnnotations": [], "splitAudit": {"patientDisjoint": True, "checkedAt": "2026-01-10T10:00:00Z"},
    }
    assert validate(payload)["metricsMayRun"] is True
    payload["trainingOverlap"]["overlapCount"] = 1
    with pytest.raises(ValueError, match="overlapCount"):
        validate(payload)


def test_v2_repeat_row_cannot_be_counted_as_primary_annotation():
    payload = {
        "schema": "aic-clinical-labels-v2", "labelVersion": "labels-v2", "domain": "triage", "split": "test",
        "expert": {"id": "clinician-1", "role": "clinician"},
        "annotationAudit": {"raterIds": ["rater-a", "rater-b"], "adjudicatorRequired": True,
                             "adjudicationStatus": "COMPLETE", "adjudicatorId": "rater-c",
                             "checkedAt": "2026-01-10T10:00:00Z"},
        "trainingOverlap": {"status": "VALIDATED", "overlapCount": 0,
                            "checkedAt": "2026-01-10T10:00:00Z", "method": "sha256"},
        "annotations": [{"annotationId": "a1", "caseId": "c1", "subjectId": "s1", "source": "fixture",
                          "reason": "technical fixture", "labelVersion": "labels-v2", "repeatOf": "old",
                          "status": "LABELED", "annotatedAt": "2026-01-01T10:00:00Z", "split": "test",
                          "label": {"redFlag": True}}],
        "repeatAnnotations": [], "splitAudit": {"patientDisjoint": True, "checkedAt": "2026-01-10T10:00:00Z"},
    }
    with pytest.raises(ValueError, match="repeatOf"):
        validate(payload)
