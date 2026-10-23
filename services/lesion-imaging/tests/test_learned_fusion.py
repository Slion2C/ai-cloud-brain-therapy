import numpy as np
import pytest

from lesion.learned_fusion import (FEATURE_NAMES, STRICT_IMAGE_FEATURE_NAMES,
                                   LearnedFusion, feature_matrix, revision_for)


def test_features_include_scores_gap_and_attribute_completeness():
    query = {"sizeMm": 6, "morphology": {"margin": "spiculated"}}
    candidates = [{"caseId": "a", "sizeMm": 6, "morphology": {"margin": "spiculated"}},
                  {"caseId": "b", "sizeMm": 6, "morphology": {"margin": "smooth"}}]
    matrix = feature_matrix(query, candidates, [0.8, 0.7], [0.9, 0.6], 0.3)
    assert matrix.shape == (2, len(FEATURE_NAMES))
    assert matrix[0, 2] > matrix[1, 2]
    assert np.all(matrix[:, 3] == .3)
    assert np.all(matrix[:, 4] > 0)


def test_strict_features_do_not_use_source_attributes_as_proxy_labels():
    query = {"sizeMm": 6, "morphology": {"margin": "spiculated"}}
    candidates = [{"caseId": "a", "sizeMm": 6, "morphology": {"margin": "spiculated"}},
                  {"caseId": "b", "sizeMm": 6, "morphology": {"margin": "smooth"}}]
    matrix = feature_matrix(query, candidates, [0.8, 0.7], [0.9, 0.6], 0.3,
                            STRICT_IMAGE_FEATURE_NAMES)
    assert matrix.shape == (2, len(STRICT_IMAGE_FEATURE_NAMES))
    assert np.allclose(matrix[:, 0], [0.8, 0.7])
    assert np.allclose(matrix[:, 1], [0.9, 0.6])
    assert np.allclose(matrix[:, 2], .3)


def test_learned_fusion_round_trip_and_dimension_checks(tmp_path):
    path = tmp_path / "fusion.npz"
    mean = np.zeros(5, dtype=np.float32)
    scale = np.ones(5, dtype=np.float32)
    weights = np.arange(5, dtype=np.float32)
    revision = revision_for(weights, 0.2, "base-v1", "adapter-v1")
    np.savez(path, mean=mean, scale=scale, weights=weights, bias=np.float32(.2),
             revision=np.asarray(revision), baseEncoderRevision=np.asarray("base-v1"),
             adapterRevision=np.asarray("adapter-v1"))
    model = LearnedFusion.load(path)
    assert model.revision == revision
    assert model.predict(np.zeros((2, 5), dtype=np.float32)).shape == (2,)
    with pytest.raises(ValueError, match="特征维度"):
        model.predict(np.zeros((2, 4), dtype=np.float32))


def test_strict_model_round_trip_preserves_feature_set(tmp_path):
    path = tmp_path / "strict-fusion.npz"
    mean = np.zeros(3, dtype=np.float32)
    scale = np.ones(3, dtype=np.float32)
    weights = np.ones(3, dtype=np.float32)
    revision = revision_for(weights, 0.0, "base-v1", "adapter-v1",
                            STRICT_IMAGE_FEATURE_NAMES)
    np.savez(path, mean=mean, scale=scale, weights=weights, bias=np.float32(0.0),
             revision=np.asarray(revision), baseEncoderRevision=np.asarray("base-v1"),
             adapterRevision=np.asarray("adapter-v1"),
             featureNames=np.asarray(STRICT_IMAGE_FEATURE_NAMES))
    model = LearnedFusion.load(path)
    assert model.feature_names == STRICT_IMAGE_FEATURE_NAMES
    assert model.ranking_method == "learned-feature-fusion-v2-strict-image"
    assert model.predict(np.zeros((2, 3), dtype=np.float32)).shape == (2,)
