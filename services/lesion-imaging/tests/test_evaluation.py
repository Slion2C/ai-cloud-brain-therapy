import pytest

from lesion.evaluation import evaluate_run, validate_dataset


def dataset():
    return {
        "schema": "lesion-rag-evaluation-v1",
        "candidateCases": [
            {"caseId": "A", "subjectId": "patient-a"},
            {"caseId": "B", "subjectId": "patient-b"},
            {"caseId": "C", "subjectId": "patient-c"},
        ],
        "queries": [{
            "queryId": "q-a",
            "queryCaseId": "A",
            "querySubjectId": "patient-a",
            "excludedSubjectIds": ["patient-a"],
            "labels": [
                {"caseId": "A", "relevance": 2, "labelSource": "SOURCE_IDENTITY", "labelStatus": "TECHNICAL"},
                {"caseId": "B", "relevance": 1, "labelSource": "REVIEW", "labelStatus": "ADJUDICATED"},
                {"caseId": "C", "relevance": 0, "labelSource": "REVIEW", "labelStatus": "ADJUDICATED"},
            ],
        }],
    }


def run():
    return {
        "schema": "lesion-rag-ranking-run-v1",
        "queries": [{
            "queryId": "q-a",
            "candidates": [
                {"caseId": "A", "subjectId": "patient-a", "similarity": 0.99, "rerankScore": -2},
                {"caseId": "B", "subjectId": "patient-b", "similarity": 0.80, "rerankScore": -1},
                {"caseId": "C", "subjectId": "patient-c", "similarity": 0.70, "rerankScore": -3},
            ],
        }],
    }


def test_patient_exclusion_happens_before_ranking_and_metrics():
    report = evaluate_run(dataset(), run())
    query = report["queries"][0]
    assert query["excludedCandidateCount"] == 1
    assert [row["caseId"] for row in query["methods"]["image"]["ranked"]] == ["B", "C"]
    assert query["methods"]["image"]["metrics"]["recall@1"] == 1


def test_joint_uses_rank_fusion_without_score_scale_assumption():
    data = dataset()
    data["queries"][0]["excludedSubjectIds"] = ["patient-c"]
    data["queries"][0]["queryCaseId"] = "C"
    data["queries"][0]["querySubjectId"] = "patient-c"
    report = evaluate_run(data, run())
    ranked = [row["caseId"] for row in report["queries"][0]["methods"]["joint"]["ranked"]]
    assert ranked == ["A", "B"]


def test_unscorable_when_only_positive_is_excluded():
    report = evaluate_run(dataset(), run())
    assert report["summary"]["methods"]["image"]["scorableQueryCount"] == 1
    data = dataset()
    data["queries"][0]["labels"][1]["relevance"] = 0
    report = evaluate_run(data, run())
    assert report["summary"]["methods"]["image"]["scorableQueryCount"] == 0
    assert report["summary"]["methods"]["image"]["recall@1"] is None


def test_dataset_requires_query_subject_exclusion():
    data = dataset()
    data["queries"][0]["excludedSubjectIds"] = []
    with pytest.raises(ValueError, match="excludedSubjectIds"):
        validate_dataset(data)


def test_multiple_lesions_from_one_patient_are_allowed_but_excluded_together():
    data = dataset()
    data["candidateCases"].append({"caseId": "A-2", "subjectId": "patient-a"})
    data["queries"][0]["labels"].append({"caseId": "A-2", "relevance": 0, "labelSource": "REVIEW", "labelStatus": "ADJUDICATED"})
    validate_dataset(data)


def test_run_cannot_change_case_subject():
    bad = run()
    bad["queries"][0]["candidates"][1]["subjectId"] = "patient-a"
    with pytest.raises(ValueError, match="subjectId"):
        evaluate_run(dataset(), bad)


def test_missing_positive_in_returned_pool_counts_as_miss():
    truncated = run()
    truncated["queries"][0]["candidates"] = [truncated["queries"][0]["candidates"][2]]
    report = evaluate_run(dataset(), truncated)
    metrics = report["queries"][0]["methods"]["image"]["metrics"]
    assert metrics["scorable"] is True
    assert metrics["recall@1"] == 0
    assert metrics["mrr"] == 0
    assert metrics["ndcg@1"] == 0


def test_unjudged_labels_are_not_negatives_or_positives():
    data = dataset()
    data["queries"][0]["labels"][1]["labelStatus"] = "PENDING_CLINICAL_ADJUDICATION"
    report = evaluate_run(data, run())
    metrics = report["queries"][0]["methods"]["image"]["metrics"]
    assert not metrics["scorable"]
    assert metrics["recall@1"] is None
    assert metrics["precision@1"] is None
    assert metrics["hitRate@1"] is None
    assert metrics["averagePrecision"] is None
    assert metrics["unscorableReason"] == "PENDING_RELEVANCE_LABELS"


def test_summary_includes_ndcg():
    report = evaluate_run(dataset(), run())
    assert report["summary"]["methods"]["image"]["ndcg@1"] == 1


def test_additional_metrics_and_patient_bootstrap():
    report = evaluate_run(dataset(), run(), bootstrap_samples=100, bootstrap_seed=7)
    metrics = report["summary"]["methods"]["image"]
    assert metrics["precision@1"] == 1
    assert metrics["hitRate@1"] == 1
    assert metrics["averagePrecision"] == 1
    assert metrics["bootstrap95"]["recall@1"]["lower"] == 1
    assert metrics["bootstrap95"]["recall@1"]["method"] == "patient-cluster bootstrap percentile"


def test_missing_positive_reduces_average_precision():
    truncated = run()
    truncated["queries"][0]["candidates"] = [truncated["queries"][0]["candidates"][2]]
    metrics = evaluate_run(dataset(), truncated)["summary"]["methods"]["image"]
    assert metrics["averagePrecision"] == 0
    assert metrics["precision@1"] == 0
    assert metrics["hitRate@1"] == 0


def test_v4_uses_exported_channel_ranks_and_weights():
    data = dataset()
    run_data = run()
    run_data["queries"][0]["v4Channels"] = {
        "image": ["B", "C", "A"],
        "anatomy": ["C", "B", "A"],
    }
    run_data["queries"][0]["v4Weights"] = {"image": 1, "anatomy": .5}
    report = evaluate_run(data, run_data)
    ranked = [row["caseId"] for row in report["queries"][0]["methods"]["v4"]["ranked"]]
    assert ranked[0] == "B"
    assert report["summary"]["methods"]["v4"]["scorableQueryCount"] == 1


def test_v4_without_structured_export_is_explicitly_unscorable():
    report = evaluate_run(dataset(), run())
    metrics = report["queries"][0]["methods"]["v4"]["metrics"]
    assert metrics["scorable"] is False
    assert metrics["unscorableReason"] == "V4_RANKING_NOT_EXPORTED"


def test_size_baseline_uses_explicit_physical_diameter():
    data = dataset()
    data["queries"][0]["querySizeMm"] = 8
    run_data = run()
    run_data["queries"][0]["candidates"].extend([])
    run_data["queries"][0]["candidates"][0]["sizeMm"] = 8
    run_data["queries"][0]["candidates"][1]["sizeMm"] = 12
    run_data["queries"][0]["candidates"][2]["sizeMm"] = 20
    report = evaluate_run(data, run_data)
    ranked = [row["caseId"] for row in report["queries"][0]["methods"]["size"]["ranked"]]
    assert ranked == ["B", "C"]  # query case A is excluded by patient isolation
    assert report["summary"]["methods"]["size"]["scorableQueryCount"] == 1


def test_exported_ablation_rankings_are_scored_and_keep_patient_isolation():
    run_data = run()
    run_data["queries"][0]["ablationRanks"] = {
        "no_fov": ["B", "C"],
        "no_size": ["C", "B"],
        "no_text_rerank": ["B", "C"],
        "no_source_gate": ["C", "B"],
    }
    report = evaluate_run(dataset(), run_data)
    assert report["summary"]["ablations"]["no_fov"]["recall@1"] == 1
    assert report["queries"][0]["ablations"]["no_size"]["ranked"][0]["caseId"] == "C"
