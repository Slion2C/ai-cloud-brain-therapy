import numpy as np
import pytest
from PIL import Image

from lesion.algorithms import (normalized, fuse, crops, representative_slices, validate_box,
                               weighted_rrf, retrieval_weight, retrieval_query, position_prior)
from lesion.corpus import Corpus


def test_weighted_rrf_uses_confidence_directly_and_dedupes_case():
    rows = weighted_rrf([(.1, [{"caseId":"A"}, {"caseId":"A"}]), (1, [{"caseId":"B"}])])
    assert rows[0]["caseId"] == "B"
    assert rows[1]["score"] == pytest.approx(.1/61)


def test_fusion_normalizes_per_scale_then_per_lesion():
    vector = fuse([[100, 0]], [[0, 2]])
    np.testing.assert_allclose(vector, normalized([.6, .4]), rtol=1e-6)
    assert np.linalg.norm(vector) == pytest.approx(1)


def test_crops_retain_three_sources_and_short_lesions_dedupe():
    assert representative_slices([0, 0, 2, 2, 2, 3]) == [2]
    rows = crops(np.zeros((64, 32, 20)), [10, 10, 2, 20, 15, 18], [1, 2, 2])
    assert len(rows) == 3
    assert all(r["tight"].startswith("data:image/png;base64,") for r in rows)


@pytest.mark.parametrize("box", [[0,0,0,3,3,5], [2,0,0,1,1,1], [0,0,float('nan'),1,1,1]])
def test_invalid_boxes_not_clipped_silently(box):
    with pytest.raises(ValueError):
        validate_box(box, [4,4,4])


def record(i, subject="other", split="retrieval"):
    return {"evidenceId":str(i),"caseId":str(i),"historicalLesionId":"L1","subjectId":subject,"split":split,
            "excerpt":"radiologist rating, not pathology","source":"https://example.org/dataset","version":"1","evidenceType":"RADIOLOGIST_RATING"}


class Ranked:
    def __enter__(self):return self
    def __exit__(self,*args):pass
    def score(self,query,text):return 1


def test_each_lesion_retains_top3_and_exclusions_precede_topk(tmp_path, monkeypatch):
    monkeypatch.setattr("lesion.corpus.Reranker", Ranked)
    corpus = Corpus(tmp_path)
    rows = [record(i, "same-patient" if i<55 else "other") for i in range(60)]
    corpus.publish(rows, [[1,0]]*60, "encoder1")
    lesions = [{"lesionId":f"L{i}","origin":"DOCTOR","description":"nodule"} for i in range(2)]
    result = corpus.search(lesions, [[1,0],[1,0]], "encoder1", ["same-patient"])
    assert len(result["matches"]) == 2
    assert all(len(r["cases"]) == 3 for r in result["matches"])
    assert all(int(c["caseId"])>=55 for r in result["matches"] for c in r["cases"])


def test_revocation_and_encoder_mismatch(tmp_path, monkeypatch):
    monkeypatch.setattr("lesion.corpus.Reranker", Ranked)
    corpus = Corpus(tmp_path)
    snapshot = corpus.publish([record(1)], [[1,0]], "encoder1")
    corpus.revoke("1")
    assert not corpus.valid(["1"])
    result = corpus.search([{"lesionId":"L1","origin":"DOCTOR"}], [[1,0]], "encoder1")
    assert result["status"] == "NO_MATCH"
    with pytest.raises(ValueError, match="版本不匹配"):
        corpus.search([], [], "encoder2")
    corpus.activate(snapshot)
    assert not corpus.valid(["1"]), "rollback must not reenable revoked evidence"


def test_missing_index_never_fabricates_cases(tmp_path):
    assert Corpus(tmp_path).search([], [], "1")["status"] == "NO_MATCH"


def test_patient_level_pathology_cannot_be_ingested(tmp_path):
    row={**record(1),"association":"PATIENT","reviewedBy":"doctor","matchedBy":"doctor"}
    with pytest.raises(ValueError, match="病灶级"):
        Corpus(tmp_path).ingest([row])


def test_fused_top20_actually_controls_each_lesion_reranking(tmp_path, monkeypatch):
    calls = []

    class Capture(Ranked):
        def score(self, query, text):
            calls.append((query, text))
            return float(text)

    monkeypatch.setattr("lesion.corpus.Reranker", Capture)
    corpus = Corpus(tmp_path)
    rows = [{**record(i), "excerpt": str(i)} for i in range(40)]
    corpus.publish(rows, [[1, 0]] * 20 + [[0, 1]] * 20, "encoder1")
    lesions = [{"lesionId": "weak", "origin": "DETECTOR", "confidence": .01, "description": "weak"},
               {"lesionId": "strong", "origin": "DETECTOR", "confidence": 1, "description": "strong"}]
    result = corpus.search(lesions, [[1, 0], [0, 1]], "encoder1")
    assert set(result["fusedCandidateCaseIds"]) == {str(i) for i in range(20, 40)}
    assert len(calls) == 40
    assert all(int(text) >= 20 for _, text in calls)
    assert all(m["cases"][0]["caseId"] == "39" for m in result["matches"])


def test_tiny_low_confidence_roi_is_preserved_without_main_retrieval(tmp_path, monkeypatch):
    monkeypatch.setattr("lesion.corpus.Reranker", Ranked)
    corpus = Corpus(tmp_path)
    corpus.publish([record(1)], [[1, 0]], "encoder1")
    tiny = {"lesionId": "tiny", "origin": "DETECTOR", "confidence": .49, "sizeMm": 1.9}
    result = corpus.search([tiny, {"lesionId": "reviewed", "origin": "DOCTOR"}],
                           [[1, 0], [1, 0]], "encoder1")
    assert result["matches"][0]["cases"] == []
    assert result["matches"][0]["retrievalStatus"] == "LOW_CONFIDENCE_FINDING"
    assert result["matches"][1]["cases"]
    assert result["lowConfidenceFindings"][0]["lesionId"] == "tiny"
    assert result["caseRanking"][0]["score"] == pytest.approx(1 / 61)
    assert corpus.search([tiny], [[1, 0]], "encoder1")["status"] == "NO_MATCH"


def test_size_and_confidence_boundaries_do_not_suppress_other_rois():
    assert retrieval_weight({"origin": "DETECTOR", "confidence": .49, "sizeMm": 2}) == .49
    assert retrieval_weight({"origin": "DETECTOR", "confidence": .5, "sizeMm": 1}) == .5
    assert retrieval_weight({"origin": "DETECTOR", "confidence": .1, "box": [0, 0, 0, 1, 1, 1]}) == .1
    assert retrieval_weight({"origin": "DOCTOR", "confidence": .1, "sizeMm": 1}) == 1
    for confidence in (float("nan"), -.1, 1.1):
        with pytest.raises(ValueError):
            retrieval_weight({"origin": "DETECTOR", "confidence": confidence})


def test_prior_uses_only_retrieved_anatomy_and_preserves_sources():
    rows = [{**record(1), "anatomy": "右肺上叶"}, {**record(2), "anatomy": "右肺上叶"}, record(3)]
    prior = position_prior(rows)
    assert prior["caseCount"] == 3
    assert prior["knownLocationCount"] == 2
    assert prior["locations"] == [{"anatomy": "右肺上叶", "count": 2,
                                   "caseIds": ["1", "2"], "evidenceIds": ["1", "2"]}]
    assert position_prior([record(3)])["locations"] == []


def test_reranker_query_uses_structured_findings_without_patient_text():
    query = retrieval_query({"origin": "DETECTOR", "confidence": .87, "sizeMm": 6.2,
                             "anatomy": "右肺上叶", "morphology": {"margin": "spiculated", "density": "ground_glass"}})
    assert all(text in query for text in ("右肺上叶", "6.2 mm", "spiculated", "ground_glass", "0.87"))


def test_empty_queries_and_vector_count_mismatch(tmp_path):
    corpus = Corpus(tmp_path)
    corpus.publish([record(1)], [[1, 0]], "encoder1")
    assert corpus.search([], [], "encoder1")["matches"] == []
    with pytest.raises(ValueError, match="数量不匹配"):
        corpus.search([{"lesionId": "L1", "origin": "DOCTOR"}], [], "encoder1")
