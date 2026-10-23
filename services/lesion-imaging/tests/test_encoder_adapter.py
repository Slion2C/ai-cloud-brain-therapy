import numpy as np
import pytest

from lesion.algorithms import fuse, normalized
from lesion.models import EncoderAdapter, ImageEncoder


def write_adapter(path, *, base="base-v1", dimension=8):
    rank = 2
    np.savez(
        path,
        left=np.ones((dimension, rank), dtype=np.float32),
        right=np.ones((rank, dimension), dtype=np.float32),
        scale=np.float32(.1),
        baseRevision=np.asarray(base),
        adapterRevision=np.asarray("adapter-v1"),
    )


def test_unconfigured_adapter_keeps_baseline():
    assert EncoderAdapter.from_config({"revision": "base-v1"}) is None


def test_adapter_version_and_dimension_are_explicit(tmp_path):
    path = tmp_path / "adapter.npz"
    write_adapter(path)
    adapter = EncoderAdapter.from_config({"revision": "base-v1", "adapterPath": str(path)})
    transformed = adapter.apply(np.ones(8, dtype=np.float32))
    assert adapter.version == "base-v1+adapter-adapter-v1"
    assert transformed.shape == (8,)
    assert np.isfinite(transformed).all()
    with pytest.raises(ValueError, match="维度"):
        adapter.apply(np.ones(7, dtype=np.float32))


def test_adapter_rejects_base_revision_mismatch(tmp_path):
    path = tmp_path / "adapter.npz"
    write_adapter(path, base="other-v1")
    with pytest.raises(ValueError, match="基础模型版本不匹配"):
        EncoderAdapter.from_config({"revision": "base-v1", "adapterPath": str(path)})


def test_adapter_runs_after_lesion_fusion(tmp_path):
    path = tmp_path / "adapter.npz"
    write_adapter(path)
    encoder = ImageEncoder()
    encoder.adapter = EncoderAdapter.from_config({"revision": "base-v1", "adapterPath": str(path)})
    tight = np.asarray([[1., 0., 0., 0., 0., 0., 0., 0.]], dtype=np.float32)
    context = np.asarray([[0., 1., 0., 0., 0., 0., 0., 0.]], dtype=np.float32)
    encoder.encode = lambda urls: tight if urls == ["tight"] else context
    actual = encoder.encode_lesion([{"tight": "tight", "context": "context"}])
    expected = normalized(encoder.adapter.apply(fuse(tight, context)))
    np.testing.assert_allclose(actual, expected)
