"""Deterministic provider contract tests: validation, metadata and no silent fallback."""
import hashlib
import json

import numpy as np
import pytest

from lesion import providers
from lesion.models import detect_chest
from lesion.providers import (
    CUSTOM_PROVIDER,
    CustomDetectorProvider,
    MonaiDetectorProvider,
    active_provider,
    detector_metadata,
    register_custom_detector,
    resolve_detector,
    unregister_custom_detector,
    validate_custom_provider,
)


def _entry(tmp_path, *, weight=b"weights", digest=None):
    (tmp_path / "model.bin").write_bytes(weight)
    sha = hashlib.sha256(weight).hexdigest() if digest is None else digest
    return {
        "kind": "custom-lung-nodule-3d",
        "revision": "custom-detector-v1",
        "directory": str(tmp_path),
        "sha256": {"model.bin": sha},
        "config": {"inputShape": [1, 1, 1]},
    }


def _manifest(entry):
    return {
        "detector": {"revision": "monai-v1", "termsReviewedBy": "audit", "termsSource": "s"},
        "encoder": {"revision": "enc-v1", "termsReviewedBy": "audit", "termsSource": "s"},
        "reranker": {"revision": "rerank-v1", "termsReviewedBy": "audit", "termsSource": "s"},
        "providers": {"custom": entry},
    }


def _lesion(**overrides):
    row = {"lesionId": "L1", "box": [0, 0, 0, 2, 2, 2], "confidence": 0.5, "origin": "DETECTOR"}
    row.update(overrides)
    return row


def _detect_with(entry, volume, lesions):
    register_custom_detector(lambda entry, volume, affine: {"lesions": lesions, "warnings": []})
    try:
        return CustomDetectorProvider(entry).detect(volume, np.eye(4))
    finally:
        unregister_custom_detector()


def test_active_provider_defaults_to_monai_and_rejects_unknown(monkeypatch):
    monkeypatch.delenv("LESION_REMOTE_MODEL_PROVIDER", raising=False)
    assert active_provider() == "monai"
    monkeypatch.setenv("LESION_REMOTE_MODEL_PROVIDER", "custom")
    assert active_provider() == "custom"
    monkeypatch.setenv("LESION_REMOTE_MODEL_PROVIDER", "bogus")
    with pytest.raises(ValueError, match="LESION_REMOTE_MODEL_PROVIDER"):
        active_provider()


def test_custom_manifest_validation_rejects_missing_or_invalid_fields(tmp_path):
    entry = _entry(tmp_path)
    assert validate_custom_provider(entry)["revision"] == "custom-detector-v1"
    # missing revision
    bad = {**entry, "revision": None}
    with pytest.raises(ValueError, match="revision"):
        validate_custom_provider(bad)
    # invalid revision format
    bad = {**entry, "revision": "-starts-with-dash"}
    with pytest.raises(ValueError, match="revision"):
        validate_custom_provider(bad)
    # wrong kind discriminator
    with pytest.raises(ValueError, match="kind"):
        validate_custom_provider({**entry, "kind": "other-model"})
    # missing hash object
    with pytest.raises(ValueError, match="摘要"):
        validate_custom_provider({**entry, "sha256": None})
    # empty hash object
    with pytest.raises(ValueError, match="摘要"):
        validate_custom_provider({**entry, "sha256": {}})
    # malformed digest
    with pytest.raises(ValueError, match="十六进制"):
        validate_custom_provider({**entry, "sha256": {"model.bin": "xyz"}})
    with pytest.raises(ValueError, match="十六进制"):
        validate_custom_provider({**entry, "sha256": {"model.bin": "a" * 63}})
    # unsafe filename
    with pytest.raises(ValueError, match="文件名"):
        validate_custom_provider({**entry, "sha256": {"../model.bin": "a" * 64}})
    # missing config
    with pytest.raises(ValueError, match="config"):
        validate_custom_provider({**entry, "config": None})
    with pytest.raises(ValueError, match="config"):
        validate_custom_provider({**entry, "config": {}})


def test_resolve_detector_requires_custom_manifest_entry(tmp_path):
    with pytest.raises(ValueError, match="providers.custom"):
        resolve_detector("custom", {})
    with pytest.raises(ValueError, match="providers.custom"):
        resolve_detector("custom", {"providers": {}})
    provider = resolve_detector("custom", {"providers": {"custom": _entry(tmp_path)}})
    assert isinstance(provider, CustomDetectorProvider)
    assert resolve_detector("monai", {}) is not None
    assert isinstance(resolve_detector("monai", {}), MonaiDetectorProvider)


def test_monai_provider_preserves_existing_detect(monkeypatch):
    sentinel = {"lesions": [], "warnings": [], "modelVersion": "monai-v1"}
    monkeypatch.setattr("lesion.models.detect", lambda *args: sentinel)
    assert MonaiDetectorProvider().detect(np.zeros((4, 4, 3)), np.eye(4)) is sentinel


def test_custom_provider_without_adapter_fails_without_fallback(tmp_path, monkeypatch):
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    unregister_custom_detector()
    monkeypatch.setattr("lesion.models.detect",
                        lambda *args: (_ for _ in ()).throw(AssertionError("must not fall back to MONAI")))
    provider = CustomDetectorProvider(_entry(tmp_path))
    with pytest.raises(ValueError, match="未注册"):
        provider.detect(np.zeros((4, 4, 3)), np.eye(4))


def test_custom_provider_metadata_and_weight_verification(tmp_path, monkeypatch):
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    entry = _entry(tmp_path)
    register_custom_detector(lambda entry, volume, affine: {"lesions": [], "warnings": []})
    try:
        result = CustomDetectorProvider(entry).detect(np.zeros((4, 4, 3)), np.eye(4))
    finally:
        unregister_custom_detector()
    assert result["executionMode"] == "REMOTE_GPU"
    assert result["researchStatus"] == "RESEARCH_ONLY"
    assert result["researchOnly"] is True
    assert result["clinicalStatus"] == "UNSCORABLE"
    assert result["demoOnly"] is False
    assert result["predictionMode"] == "REAL_MODEL"
    assert result["modelProvider"] == CUSTOM_PROVIDER
    assert result["modelVersion"] == "custom-detector-v1"


def test_custom_provider_rejects_hash_mismatch(tmp_path, monkeypatch):
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    entry = _entry(tmp_path, weight=b"real", digest=hashlib.sha256(b"expected").hexdigest())
    register_custom_detector(lambda entry, volume, affine: {"lesions": []})
    try:
        with pytest.raises(ValueError, match="摘要不匹配"):
            CustomDetectorProvider(entry).detect(np.zeros((4, 4, 3)), np.eye(4))
    finally:
        unregister_custom_detector()


def test_custom_provider_enforces_adapter_result_contract(tmp_path, monkeypatch):
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    entry = _entry(tmp_path)
    register_custom_detector(lambda entry, volume, affine: ["not", "a", "dict"])
    try:
        with pytest.raises(ValueError, match="字典"):
            CustomDetectorProvider(entry).detect(np.zeros((4, 4, 3)), np.eye(4))
    finally:
        unregister_custom_detector()
    register_custom_detector(lambda entry, volume, affine: {"warnings": []})
    try:
        with pytest.raises(ValueError, match="lesions"):
            CustomDetectorProvider(entry).detect(np.zeros((4, 4, 3)), np.eye(4))
    finally:
        unregister_custom_detector()


def test_detector_metadata_contract():
    assert detector_metadata("custom") == {
        "executionMode": "REMOTE_GPU",
        "modelProvider": "custom",
        "demoOnly": False,
        "predictionMode": "REAL_MODEL",
        "researchOnly": True,
        "researchStatus": "RESEARCH_ONLY",
        "clinicalStatus": "UNSCORABLE",
    }


def test_custom_provider_overrides_adapter_model_version_and_flags(tmp_path, monkeypatch):
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    entry = _entry(tmp_path)
    register_custom_detector(lambda entry, volume, affine: {
        "lesions": [_lesion()],
        "warnings": [],
        "modelVersion": "adapter-lies",
        "demoOnly": True,
        "predictionMode": "DEMO_ONLY",
        "researchOnly": False,
        "clinicalStatus": "SCORABLE",
    })
    try:
        result = CustomDetectorProvider(entry).detect(np.zeros((4, 4, 3)), np.eye(4))
    finally:
        unregister_custom_detector()
    assert result["modelVersion"] == "custom-detector-v1"
    assert result["demoOnly"] is False
    assert result["predictionMode"] == "REAL_MODEL"
    assert result["researchOnly"] is True
    assert result["clinicalStatus"] == "UNSCORABLE"


def test_custom_provider_rejects_malformed_lesion_rows(tmp_path, monkeypatch):
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    entry = _entry(tmp_path)
    volume = np.zeros((4, 4, 3))
    cases = [
        ([42], "JSON 对象"),
        ([_lesion(box=[0, 0, 0, 2, 2])], "box"),
        ([_lesion(box=[0, 0, 0, 2, 2, 2, 9])], "box"),
        ([_lesion(box=[0, 0, 0, 9, 2, 2])], "box"),
        ([_lesion(confidence=None)], "confidence"),
        ([_lesion(confidence=float("nan"))], "confidence"),
        ([_lesion(confidence=True)], "confidence"),
        ([_lesion(lesionId="")], "lesionId"),
    ]
    for lesions, match in cases:
        with pytest.raises(ValueError, match=match):
            _detect_with(entry, volume, lesions)


def test_custom_provider_accepts_valid_lesion_row(tmp_path, monkeypatch):
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    entry = _entry(tmp_path)
    result = _detect_with(entry, np.zeros((4, 4, 3)), [_lesion()])
    assert result["lesions"] == [_lesion()]


def test_detect_chest_custom_selection_and_failure_metadata(tmp_path, monkeypatch):
    """Integration: /gpu/detect's worker entrypoint selects the custom provider.

    With a valid custom manifest entry but no installed adapter, the worker must
    fail explicitly and never run the MONAI fallback.
    """
    manifest_path = tmp_path / "manifest.json"
    manifest_path.write_text(json.dumps(_manifest(_entry(tmp_path))), encoding="utf-8")
    monkeypatch.setenv("LESION_MODEL_MANIFEST", str(manifest_path))
    monkeypatch.setenv("LESION_REMOTE_MODEL_PROVIDER", "custom")
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    unregister_custom_detector()
    monkeypatch.setattr("lesion.models.detect",
                        lambda *args: (_ for _ in ()).throw(AssertionError("must not fall back to MONAI")))
    with pytest.raises(ValueError, match="未注册"):
        detect_chest(np.zeros((4, 4, 3), dtype=np.float32), np.eye(4))


def test_detect_chest_custom_returns_research_metadata(tmp_path, monkeypatch):
    manifest_path = tmp_path / "manifest.json"
    manifest_path.write_text(json.dumps(_manifest(_entry(tmp_path))), encoding="utf-8")
    monkeypatch.setenv("LESION_MODEL_MANIFEST", str(manifest_path))
    monkeypatch.setenv("LESION_REMOTE_MODEL_PROVIDER", "custom")
    monkeypatch.delenv("LESION_CUSTOM_DETECTOR_ADAPTER", raising=False)
    register_custom_detector(lambda entry, volume, affine: {"lesions": [], "warnings": []})
    try:
        result, labels = detect_chest(np.zeros((4, 4, 3), dtype=np.float32), np.eye(4))
    finally:
        unregister_custom_detector()
    assert labels is None
    assert result["executionMode"] == "REMOTE_GPU"
    assert result["researchStatus"] == "RESEARCH_ONLY"
    assert result["clinicalStatus"] == "UNSCORABLE"
    assert result["demoOnly"] is False
    assert result["predictionMode"] == "REAL_MODEL"
    assert result["modelProvider"] == "custom"
    assert result["modelVersion"] == "custom-detector-v1"
