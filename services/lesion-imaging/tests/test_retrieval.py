import json
import numpy as np
import pytest
from PIL import Image

from lesion.algorithms import (normalized, fuse, crops, representative_slices, validate_box,
                               weighted_rrf, retrieval_weight, retrieval_query, position_prior,
                               anatomy_ranking, morphology_ranking, normalize_channel_weights,
                               has_query_attributes)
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


def test_fov_crops_keep_physical_scale():
    import base64, io
    from lesion.algorithms import fov_crops

    def disc_fraction(radius_mm, spacing):
        volume = np.full((200, 200, 5), -1000.0)
        yy, xx = np.mgrid[:200, :200]
        volume[(((xx-100)*spacing[0])**2 + ((yy-100)*spacing[1])**2) <= radius_mm**2] = 40
        r = int(radius_mm/spacing[0])+1
        row = fov_crops(volume, [100-r, 100-r, 1, 101+r, 101+r, 4], spacing)[0]
        image = np.asarray(Image.open(io.BytesIO(base64.b64decode(row["tight"].split(",", 1)[1]))))
        assert image.shape == (512, 512, 3)
        return (image[..., 0] > 128).mean()

    # Same 32 mm field of view regardless of pixel spacing; a 2x larger nodule covers ~4x the area.
    small, large = disc_fraction(4, [.7, .7, 1]), disc_fraction(8, [.7, .7, 1])
    assert large / small == pytest.approx(4, rel=.1)
    assert disc_fraction(4, [.5, .5, 1]) == pytest.approx(small, rel=.1)


def test_fov_crops_pad_outside_image_with_air():
    import base64, io
    from lesion.algorithms import fov_crops
    row = fov_crops(np.full((20, 20, 3), 40.0), [0, 0, 0, 4, 4, 3], [1, 1, 1])[0]
    image = np.asarray(Image.open(io.BytesIO(base64.b64decode(row["context"].split(",", 1)[1]))))
    assert image[0, 0].max() == 0 and image[300, 300].max() > 0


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
    # v4 scores the same image-selected Top-50 pool for every optional channel;
    # the shared Top-20 gate is applied after fusion.
    assert len(calls) == 80
    assert any(int(text) < 20 for _, text in calls)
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


def test_confirmed_size_adds_diameter_list_and_generic_query_skips_bge(tmp_path, monkeypatch):
    calls = []

    class Capture(Ranked):
        def score(self, query, text):
            calls.append(query)
            return 0

    monkeypatch.setattr("lesion.corpus.Reranker", Capture)
    corpus = Corpus(tmp_path)
    # Image vectors favour 0-2; only 3 has a diameter close to the query.
    rows = [{**record(i), "sizeMm": size} for i, size in enumerate([30, 25, 20, 8])]
    corpus.publish(rows, [[1, 0], [.99, .14], [.98, .2], [.6, .8]], "encoder1")
    generic = {"lesionId": "L1", "origin": "DETECTOR", "confidence": .9, "description": "疑似肺结节，待医生核对"}
    result = corpus.search([generic], [[1, 0]], "encoder1")
    assert calls == [] and result["matches"][0]["rankingMethod"] == "confidence-structured-rrf-textgated-v4"
    assert [c["caseId"] for c in result["matches"][0]["cases"]] == ["0", "1", "2"]
    assert result["matches"][0]["cases"][0]["rerankScore"] is None

    before = {r["caseId"]: r["score"] for r in result["caseRanking"]}
    sized = {**generic, "sizeMm": 8}
    result = corpus.search([sized], [[1, 0]], "encoder1")
    assert calls == [] and result["matches"][0]["rankingMethod"] == "confidence-structured-rrf-textgated-v4"
    after = {r["caseId"]: r["score"] for r in result["caseRanking"]}
    # Size is a structured channel, not a reason to invoke BGE. It still
    # changes the fused contribution of the diameter-nearest case.
    assert after["3"] > before["3"]
    assert result["matches"][0]["channelContributions"]["size"]["topCaseId"] == "3"


def test_size_ranking_never_guesses_missing_diameter():
    from lesion.algorithms import size_ranking
    rows = [{"caseId": "a", "sizeMm": 20}, {"caseId": "b"}, {"caseId": "c", "sizeMm": 9}]
    assert [r["caseId"] for r in size_ranking(10, rows)] == ["c", "a"]
    assert not has_query_attributes({"description": "疑似肺结节，待医生核对", "measurement": "", "morphology": {}})
    assert not has_query_attributes({"sizeMm": 10, "description": "疑似肺结节，待医生核对"})
    assert has_query_attributes({"morphology": {"margin": "spiculated"}})


def test_structured_channels_are_optional_and_missing_values_are_neutral():
    rows = [
        {"caseId": "a", "sizeMm": 8, "anatomy": "右肺上叶", "morphology": {"margin": "分叶"}},
        {"caseId": "b", "sizeMm": 8},
        {"caseId": "c", "sizeMm": 12, "anatomy": "左肺下叶", "morphology": {"density": "实性"}},
    ]
    assert [row["caseId"] for row in anatomy_ranking("右肺上叶", rows)] == ["a", "c"]
    assert [row["caseId"] for row in morphology_ranking({"margin": "分叶"}, rows)] == ["a"]
    assert normalize_channel_weights({"image": 1, "size": .5}, {"image"}) == {"image": 1.0}


def test_conflicting_structured_channel_requires_review(tmp_path):
    corpus = Corpus(tmp_path)
    rows = [{**record(0), "anatomy": "左肺下叶"}, {**record(1), "anatomy": "右肺上叶"}]
    corpus.publish(rows, [[1, 0], [.9, .1]], "encoder1")
    result = corpus.search([{"lesionId": "L1", "origin": "DOCTOR", "anatomy": "右肺上叶"}], [[1, 0]], "encoder1")
    match = result["matches"][0]
    assert match["retrievalStatus"] == "REVIEW_REQUIRED"
    assert "CHANNEL_DISAGREEMENT" in match["abstainReason"]
    assert match["cases"][0]["channelContributions"]["anatomy"]["rank"] == 2


def test_empty_queries_and_vector_count_mismatch(tmp_path):
    corpus = Corpus(tmp_path)
    corpus.publish([record(1)], [[1, 0]], "encoder1")
    assert corpus.search([], [], "encoder1")["matches"] == []
    with pytest.raises(ValueError, match="数量不匹配"):
        corpus.search([{"lesionId": "L1", "origin": "DOCTOR"}], [], "encoder1")


def test_snapshot_index_is_loaded_once_for_repeated_searches(tmp_path, monkeypatch):
    import faiss

    corpus = Corpus(tmp_path)
    corpus.publish([record(1)], [[1, 0]], "encoder1")
    calls = []
    original = faiss.read_index
    monkeypatch.setattr("lesion.corpus.faiss.read_index", lambda path: (calls.append(path), original(path))[1])
    query = [{"lesionId": "L1", "origin": "DOCTOR"}]
    corpus.search(query, [[1, 0]], "encoder1")
    corpus.search(query, [[1, 0]], "encoder1")
    assert len(calls) == 1


def test_search_expands_candidate_window_after_exclusions(tmp_path, monkeypatch):
    monkeypatch.setattr("lesion.corpus.SEARCH_INITIAL_K", 2)
    corpus = Corpus(tmp_path)
    rows = [record(i, subject=f"subject-{i}") for i in range(10)]
    corpus.publish(rows, [[1, 0]] * 10, "encoder1")
    result = corpus.search([{"lesionId": "L1", "origin": "DOCTOR"}], [[1, 0]], "encoder1",
                           [f"subject-{i}" for i in range(9)])
    assert [row["caseId"] for row in result["matches"][0]["cases"]] == ["9"]
    assert result["timings"]["faissSearchK"] == 10


def test_search_stops_at_available_candidates_after_exclusions(tmp_path, monkeypatch):
    monkeypatch.setattr("lesion.corpus.SEARCH_INITIAL_K", 2)
    corpus = Corpus(tmp_path)
    rows = [record(i, subject=f"subject-{i}") for i in range(10)]
    corpus.publish(rows, [[1, 0]] * 10, "encoder1")
    result = corpus.search([{"lesionId": "L1", "origin": "DOCTOR"}], [[1, 0]], "encoder1",
                           [f"subject-{i}" for i in range(1, 10)])
    assert [row["caseId"] for row in result["matches"][0]["cases"]] == ["0"]
    assert result["timings"]["faissSearchK"] == 2


def test_search_skips_faiss_when_all_evidence_is_excluded(tmp_path, monkeypatch):
    corpus = Corpus(tmp_path)
    rows = [record(i, subject=f"subject-{i}") for i in range(3)]
    corpus.publish(rows, [[1, 0]] * 3, "encoder1")
    result = corpus.search([{"lesionId": "L1", "origin": "DOCTOR"}], [[1, 0]], "encoder1",
                           [f"subject-{i}" for i in range(3)])
    assert result["status"] == "NO_MATCH"
    assert result["matches"][0]["cases"] == []
    assert result["timings"]["faissSearchK"] == 0


def test_adapter_index_uses_effective_encoder_version_and_gallery_only(tmp_path):
    from scripts.build_encoder_adapter_index import build

    metadata = [
        {"evidenceId": "g", "caseId": "g", "subjectId": "p-g", "partition": "gallery"},
        {"evidenceId": "d", "caseId": "d", "subjectId": "p-d", "partition": "development"},
        {"evidenceId": "t", "caseId": "t", "subjectId": "p-t", "partition": "test"},
    ]
    metadata_path = tmp_path / "metadata.json"
    metadata_path.write_text(json.dumps(metadata), encoding="utf-8")
    embeddings_path = tmp_path / "embeddings.npy"
    np.save(embeddings_path, np.asarray([[1., 0.], [0., 1.], [1., 1.]], dtype=np.float32))
    adapter_path = tmp_path / "adapter.npz"
    np.savez(adapter_path, left=np.eye(2, dtype=np.float32), right=np.eye(2, dtype=np.float32),
             scale=np.float32(.1), baseRevision=np.asarray("base-v1"), adapterRevision=np.asarray("adapt-v1"))

    report = build(embeddings_path, metadata_path, adapter_path, tmp_path / "research-v2")
    assert report["encoderVersion"] == "base-v1+adapter-adapt-v1"
    corpus = Corpus(tmp_path / "research-v2")
    result = corpus.search([{"lesionId": "L1", "origin": "DOCTOR"}], [[1., 0.]],
                           "base-v1+adapter-adapt-v1")
    assert [row["caseId"] for row in result["matches"][0]["cases"]] == ["g"]
    with pytest.raises(ValueError, match="版本不匹配"):
        corpus.search([{"lesionId": "L1", "origin": "DOCTOR"}], [[1., 0.]], "base-v1")
