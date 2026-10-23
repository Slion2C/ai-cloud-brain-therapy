import numpy as np

from scripts.evaluate_ct_dino_structured_fusion import attribute_scores, masked_zscore


def test_missing_attributes_are_not_counted_as_mismatches():
    query = {"texture": "solid", "sphericity": "round", "calcification": "",
             "margin": "", "spiculation": ""}
    candidates = [
        {"texture": "solid", "sphericity": "round", "calcification": "",
         "margin": "", "spiculation": ""},
        {"texture": "", "sphericity": "round", "calcification": "",
         "margin": "", "spiculation": ""},
    ]

    values, available = attribute_scores(query, candidates)
    np.testing.assert_allclose(values, [1.0, 1.0])
    assert available.tolist() == [True, True]


def test_masked_zscore_leaves_unknown_candidates_out_of_channel():
    values = masked_zscore([1.0, 3.0, 99.0], np.asarray([True, True, False]))

    np.testing.assert_allclose(values[:2], [-1.0, 1.0])
    assert values[2] == 0.0
