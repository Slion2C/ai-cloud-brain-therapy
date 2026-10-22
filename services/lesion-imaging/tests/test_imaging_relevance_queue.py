import importlib.util
import json
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[3]
SCRIPT = ROOT / "scripts" / "build_imaging_relevance_queue.py"
CATALOG = ROOT / "artifacts" / "aic-evaluation" / "dataset-staging" / "lidc-catalog-300.json"


def load_builder():
    spec = importlib.util.spec_from_file_location("build_imaging_relevance_queue", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def test_pending_queue_has_no_hidden_relevance_scores():
    builder = load_builder()
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    public, private = builder.build_queue(builder.eligible_subjects(catalog))
    assert public["eligiblePatientCount"] == 279
    assert public["metrics"] == "UNSCORABLE"
    assert public["pairGrain"] == "PATIENT_SERIES_PENDING_LESION_ROI"
    assert len(public["pairs"]) == 300
    assert len(public["repeatAnnotations"]) == 30
    pair_ids = [pair["pairId"] for pair in public["pairs"]]
    assert len(set(pair_ids)) == 300
    for pair in public["pairs"]:
        assert pair["relevance"] is None
        assert pair["labelStatus"] == "PENDING_CLINICAL_ADJUDICATION"
        assert "reviewerA" not in pair and "reviewerB" not in pair
        assert "LIDC-IDRI" not in pair["pairId"]
    originals = set(pair_ids)
    for repeat in public["repeatAnnotations"]:
        assert repeat["repeatOf"] in originals
        assert repeat["annotatedAt"] is None
        assert repeat["relevance"] is None
        assert repeat["minimumIntervalDays"] == 7
    for pair_id, mapping in private["pairs"].items():
        assert mapping["querySubjectId"] != mapping["candidateSubjectId"]
        assert pair_id in originals

    from scripts.validate_review_labels import validate
    audit = validate(public)
    assert audit["metricsMayRun"] is False
    assert audit["adjudicatedPairs"] == 0
    assert audit["unscorablePairs"] == 300

    public["pairs"][0]["labelStatus"] = "ADJUDICATED"
    public["pairs"][0]["relevance"] = 1
    with pytest.raises(ValueError, match="adjudicator"):
        validate(public)


def test_lesion_pairs_stay_inside_one_split_and_keep_scores_empty():
    builder = load_builder()
    subjects = [f"S{i}" for i in range(25)]
    splits = {subject: "gallery" for subject in subjects}
    splits["S23"] = "test"
    splits["S24"] = "test"
    lesions = {subject: {"annotationId": f"lesion-{subject}", "box": [0, 0, 0, 2, 2, 2], "voxelCount": 8} for subject in subjects}
    public, private = builder.build_queue(subjects, seed=3, splits=splits, lesions=lesions)
    assert public["pairGrain"] == "LESION_TO_LESION"
    assert public["metrics"] == "UNSCORABLE"
    assert len(public["pairs"]) == 300
    assert public["splitPairCounts"]["test"] > 0
    for pair in public["pairs"]:
        assert pair["relevance"] is None
        mapping = private["pairs"][pair["pairId"]]
        assert splits[mapping["querySubjectId"]] == splits[mapping["candidateSubjectId"]] == pair["split"]
        assert mapping["queryLesion"]["annotationId"] == pair["queryLesionRef"]
