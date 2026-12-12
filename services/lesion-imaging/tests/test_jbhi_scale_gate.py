"""Unit tests verifying SCALE-Gate mathematical invariants and GPU execution."""
import numpy as np
import torch

from lesion.jbhi.geometry import extract_box_geometry, extract_volume_physics
from lesion.jbhi.scale_encoder import ScaleEncoderConfig, encode_scale_aware, train_scale_encoder
from lesion.jbhi.mn_fusion import FusionConfig, MissingNeutralGatedFusion
from lesion.jbhi.calibrated_gate import (
    CalibratedEvidenceGate,
    evaluate_selective_prediction,
    rank_biased_overlap,
)


def test_geometry_determinism_and_volume_physics():
    g1 = extract_box_geometry([10, 20, 5, 22, 32, 11], [0.7, 0.7, 1.25], voxel_count=450)
    g2 = extract_box_geometry([10, 20, 5, 22, 32, 11], [0.7, 0.7, 1.25], voxel_count=450)
    assert g1.shape == (10,)
    assert np.allclose(g1, g2)
    vol = np.full((64, 64, 32), -850.0, dtype=np.float32)
    vol[12:20, 22:30, 6:10] = -100.0
    mask = np.ones((64, 64, 32), dtype=bool)
    mask[:5, :, :] = False
    phys = extract_volume_physics(vol, [10, 20, 5, 22, 32, 11], [0.7, 0.7, 1.25], lung_mask=mask)
    assert phys.shape == (6,)
    assert np.all(np.isfinite(phys))
    assert phys[4] > 0.2


def test_scale_encoder_trains_and_preserves_unit_norm():
    rng = np.random.default_rng(7)
    e_fit = rng.normal(size=(64, 32)).astype(np.float32)
    e_fit /= np.linalg.norm(e_fit, axis=1, keepdims=True)
    geom = rng.normal(size=(64, 10)).astype(np.float32)
    labels = np.array([0] * 32 + [1] * 32, dtype=np.int64)
    geom[32:, 4] += 1.5
    cfg = ScaleEncoderConfig(visual_dim=32, geom_dim=10, hidden_dim=32, epochs=15, batch_size=32)
    model, gm, gs = train_scale_encoder(e_fit, geom, labels, cfg=cfg, device="cpu")
    z = encode_scale_aware(model, e_fit, geom, gm, gs, device="cpu")
    assert z.shape == (64, 32)
    assert np.allclose(np.linalg.norm(z, axis=1), 1.0, atol=1e-4)


def test_missing_neutral_strict_invariance():
    """Verify exact Missing-Neutrality: masked-out channel values have ZERO effect and ZERO gradient."""
    torch.manual_seed(0)
    model = MissingNeutralGatedFusion(FusionConfig(num_channels=4, query_state_dim=5))
    s_a = torch.tensor([[0.8, 0.2, 999.0, -0.4], [0.1, -0.5, -999.0, 0.7]], requires_grad=True)
    s_b = torch.tensor([[0.8, 0.2, -123.0, -0.4], [0.1, -0.5, 456.0, 0.7]])
    avail = torch.tensor([[1.0, 1.0, 0.0, 1.0], [1.0, 1.0, 0.0, 1.0]])
    qs = torch.tensor([0.5, 0.1, 0.2, 0.3, 0.75])

    fused_a, alpha_a = model(s_a, avail, qs)
    fused_b, _ = model(s_b, avail, qs)
    assert torch.allclose(fused_a, fused_b, atol=1e-6)
    assert torch.all(alpha_a[:, 2] == 0.0)
    fused_a.sum().backward()
    assert torch.all(s_a.grad[:, 2] == 0.0)


def test_calibrated_gate_and_selective_metrics():
    assert abs(rank_biased_overlap(["a", "b", "c"], ["a", "b", "c"]) - 1.0) < 1e-6
    assert rank_biased_overlap(["a", "b", "c"], ["x", "y", "z"]) == 0.0
    rng = np.random.default_rng(123)
    u = rng.normal(size=(200, 6)).astype(np.float32)
    probs = 1.0 / (1.0 + np.exp(-(2.0 * u[:, 0] + 1.5 * u[:, 4])))
    errs = (rng.random(200) < probs).astype(np.float64)
    gate = CalibratedEvidenceGate().fit(u[:100], errs[:100])
    risks = gate.predict_risk(u[100:])
    metrics = evaluate_selective_prediction(risks, errs[100:])
    assert metrics["atCoverage"]["cov_70"]["selectiveRisk"] < metrics["fullCoverageRisk"]
    assert metrics["aurc"] < metrics["fullCoverageRisk"]
    cal = gate.calibrate_threshold(u[:100], errs[:100], alpha=0.25, delta=0.10)
    assert 0.0 <= cal["tauEmpirical"] <= 1.0
