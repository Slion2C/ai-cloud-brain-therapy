import numpy as np
import pytest

from lesion.detection_filter import filter_candidates, near_mask, FILTER_VERSION

SPACING = [1, 1, 1]


def scan():
    volume = np.full((64, 64, 32), -850, dtype=np.float32)
    lung = np.zeros(volume.shape, dtype=bool)
    lung[8:40, 8:56, 4:28] = True
    volume[~lung] = 40                      # chest wall / mediastinum
    volume[20:26, 20:26, 10:16] = 30        # solid nodule inside lung
    volume[30:34, 40:44, 20:24] = -300      # faint GGO inside lung
    return volume, lung


def candidate(i, box, confidence):
    return {"lesionId": f"L{i}", "box": [float(v) for v in box], "confidence": confidence, "origin": "DETECTOR"}


def reasons(result):
    return {r["lesionId"]: r["suppressionReason"] for r in result["suppressed"]}


def test_each_rule_records_reason_and_nothing_is_dropped():
    volume, lung = scan()
    rows = [candidate(1, [20, 20, 10, 26, 26, 16], .95),
            candidate(2, [21, 21, 11, 27, 27, 17], .90),   # same nodule
            candidate(3, [50, 20, 10, 56, 26, 16], .90),   # outside lung, >5 mm away
            candidate(4, [30, 30, 10, 32, 32, 12], .80),   # 2 mm in-plane
            candidate(5, [12, 45, 20, 18, 51, 26], .70),   # empty airspace
            candidate(6, [30, 40, 20, 34, 44, 24], .10)]   # real GGO, below working point
    result = filter_candidates(rows, volume, SPACING, lung)
    assert [r["lesionId"] for r in result["lesions"]] == ["L1"]
    assert reasons(result) == {"L2": "DUPLICATE", "L3": "OUTSIDE_LUNG", "L4": "TOO_SMALL",
                               "L5": "AIR", "L6": "LOW_SCORE"}
    assert result["suppressed"][0]["duplicateOf"] == "L1"
    assert len(result["lesions"]) + len(result["suppressed"]) == len(rows)
    assert result["filterVersion"] == FILTER_VERSION
    assert result["suppressionCounts"]["AIR"] == 1


def test_juxtapleural_nodule_centre_just_outside_lung_is_kept():
    volume, lung = scan()
    volume[38:44, 20:26, 10:16] = 30
    result = filter_candidates([candidate(1, [38, 20, 10, 44, 26, 16], .9)], volume, SPACING, lung)
    assert [r["lesionId"] for r in result["lesions"]] == ["L1"]
    assert near_mask(lung, [42, 23, 13], SPACING, 5)
    assert not near_mask(lung, [50, 23, 13], SPACING, 5)


def test_rank_limit_keeps_highest_confidence_and_mass_type():
    volume, lung = scan()
    volume[8:40, 8:56, 4:28] = 0
    rows = [candidate(i, [8+i*3, 10, 5, 11+i*3, 13, 8], .5+i/100) for i in range(8)]
    rows.append(candidate(99, [8, 20, 5, 40, 52, 27], .99))
    result = filter_candidates(rows, volume, SPACING, lung, max_per_scan=3)
    kept = result["lesions"]
    assert kept[0]["lesionId"] == "L99" and kept[0]["lesionType"] == "MASS"
    assert "肿块" in kept[0]["description"]
    assert all(r["lesionType"] == "NODULE" for r in kept[1:])
    assert len(kept) == 3
    assert set(reasons(result).values()) <= {"RANK_LIMIT", "DUPLICATE"}


def test_anisotropic_spacing_uses_millimetres():
    volume, lung = scan()
    # 4 voxels * 0.7 mm = 2.8 mm in-plane: too small even though voxel extent looks large enough.
    rows = [candidate(1, [20, 20, 10, 24, 24, 16], .9)]
    assert reasons(filter_candidates(rows, volume, [.7, .7, 2.5], lung)) == {"L1": "TOO_SMALL"}
    assert filter_candidates(rows, volume, [.8, .8, 2.5], lung)["lesions"]


def test_missing_or_empty_lung_mask_never_suppresses_everything():
    volume, lung = scan()
    rows = [candidate(1, [50, 20, 10, 56, 26, 16], .9)]
    for mask in (None, np.zeros_like(lung)):
        result = filter_candidates(rows, volume, SPACING, mask)
        assert result["lesions"] and not result["lungMaskApplied"]
        assert result["warnings"]


@pytest.mark.parametrize("kwargs", [{"score_min": 1.5}, {"max_per_scan": 0}])
def test_invalid_working_point(kwargs):
    volume, lung = scan()
    with pytest.raises(ValueError):
        filter_candidates([], volume, SPACING, lung, **kwargs)


def test_mask_shape_and_spacing_are_validated():
    volume, lung = scan()
    with pytest.raises(ValueError, match="尺寸"):
        filter_candidates([], volume, SPACING, lung[:-1])
    with pytest.raises(ValueError, match="间距"):
        filter_candidates([], volume, [1, 0, 1], lung)
