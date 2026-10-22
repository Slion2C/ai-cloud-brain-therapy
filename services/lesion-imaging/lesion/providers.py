"""Detector provider contract for the remote GPU 3D lung-nodule path.

The local gateway always forwards ``/detect`` to the GPU worker's ``/gpu/detect``.
On that worker the detector is selected with ``LESION_REMOTE_MODEL_PROVIDER``:

* ``monai`` (default) — the reviewed MONAI bundle already implemented in
  :mod:`lesion.models`.  This preserves the existing remote behaviour exactly.
* ``custom`` — an external, contract-gated 3D detector.  This repository
  implements the adapter boundary and deterministic manifest validation only;
  it never guesses the model runtime.  Without a registered adapter the worker
  fails explicitly instead of silently falling back to MONAI or the CPU demo.

Every remote detector result is research-only and must carry the explicit
``REMOTE_GPU`` / ``RESEARCH_ONLY`` / ``clinicalStatus=UNSCORABLE`` metadata
contract produced by :func:`detector_metadata`.
"""

from __future__ import annotations

import importlib
import math
import numbers
import os
import re
from typing import Callable, Optional

MONAI_PROVIDER = "monai"
CUSTOM_PROVIDER = "custom"
KNOWN_PROVIDERS = (MONAI_PROVIDER, CUSTOM_PROVIDER)
DEFAULT_PROVIDER = MONAI_PROVIDER

# Fixed discriminator so a mispointed manifest cannot turn an unrelated entry
# into the custom detector contract.
CUSTOM_KIND = "custom-lung-nodule-3d"

REMOTE_GPU = "REMOTE_GPU"
RESEARCH_ONLY = "RESEARCH_ONLY"
UNSCORABLE = "UNSCORABLE"
REAL_MODEL = "REAL_MODEL"

_REVISION_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._+-]{0,127}$")
_SHA256_RE = re.compile(r"^[0-9a-fA-F]{64}$")
_FILENAME_RE = re.compile(r"^[A-Za-z0-9._-]{1,200}$")

_default_custom_adapter: Optional[Callable] = None


def active_provider() -> str:
    """Return the validated detector provider name for this worker.

    Unknown values raise instead of silently falling back to MONAI.
    """
    value = os.getenv("LESION_REMOTE_MODEL_PROVIDER", DEFAULT_PROVIDER).strip().lower()
    if value not in KNOWN_PROVIDERS:
        raise ValueError(
            f"LESION_REMOTE_MODEL_PROVIDER 只能是 {' 或 '.join(KNOWN_PROVIDERS)}，收到 {value!r}")
    return value


def validate_revision(value) -> str:
    if not isinstance(value, str) or not _REVISION_RE.match(value):
        raise ValueError("自定义模型 revision 缺失或格式无效")
    return value


def validate_sha256(value) -> dict:
    """Validate and normalize the ``{filename: sha256}`` weight digest map."""
    if not isinstance(value, dict) or not value:
        raise ValueError("自定义模型清单缺少权重摘要（sha256 对象）")
    normalized = {}
    for name, expected in value.items():
        if not isinstance(name, str) or not _FILENAME_RE.match(name):
            raise ValueError("自定义模型权重文件名无效")
        if not isinstance(expected, str) or not _SHA256_RE.match(expected):
            raise ValueError("自定义模型权重摘要必须是 64 位十六进制字符串")
        normalized[name] = expected.lower()
    return normalized


def validate_custom_config(config) -> dict:
    if not isinstance(config, dict) or not config:
        raise ValueError("自定义模型 config 必须是非空 JSON 对象")
    return config


def validate_custom_provider(entry) -> dict:
    """Deterministically validate one ``providers.custom`` manifest entry.

    Only the declarative contract (kind/revision/directory/hash/config) is
    checked here; loading or running the model is resolved later through the
    adapter boundary.
    """
    if not isinstance(entry, dict):
        raise ValueError("自定义模型提供方配置必须是 JSON 对象")
    if entry.get("kind") != CUSTOM_KIND:
        raise ValueError(f"自定义模型 kind 必须是 {CUSTOM_KIND!r}")
    revision = validate_revision(entry.get("revision"))
    directory = entry.get("directory")
    if not isinstance(directory, str) or not directory.strip():
        raise ValueError("自定义模型缺少权重目录（directory）")
    sha256 = validate_sha256(entry.get("sha256"))
    config = validate_custom_config(entry.get("config"))
    return {"kind": CUSTOM_KIND, "revision": revision, "directory": directory,
            "sha256": sha256, "config": config}


def detector_metadata(provider: str) -> dict:
    """Explicit research-only metadata for the remote GPU 3D detection path.

    ``demoOnly`` and ``predictionMode`` are forced here so a custom adapter can
    never masquerade its output as the CPU demo or as anything other than a real
    model inference.
    """
    return {
        "executionMode": REMOTE_GPU,
        "modelProvider": provider,
        "demoOnly": False,
        "predictionMode": REAL_MODEL,
        "researchOnly": True,
        "researchStatus": RESEARCH_ONLY,
        "clinicalStatus": UNSCORABLE,
    }


def register_custom_detector(factory: Callable) -> None:
    """Register the in-process custom detector adapter for this worker.

    ``factory(entry, volume, affine_lps) -> dict`` must return a MONAI-compatible
    detection result (at least ``lesions``).  This is the boundary a real custom
    model runtime plugs into; the repository ships no guessed implementation.
    """
    if not callable(factory):
        raise ValueError("自定义检测适配器必须是可调用对象")
    global _default_custom_adapter
    _default_custom_adapter = factory


def unregister_custom_detector() -> None:
    global _default_custom_adapter
    _default_custom_adapter = None


def _import_factory(spec: str) -> Callable:
    if ":" not in spec:
        raise ValueError("LESION_CUSTOM_DETECTOR_ADAPTER 必须是 module:factory 形式")
    module_name, attr = spec.split(":", 1)
    if not module_name or not attr:
        raise ValueError("LESION_CUSTOM_DETECTOR_ADAPTER 必须是 module:factory 形式")
    try:
        module = importlib.import_module(module_name)
    except ImportError as exc:
        raise ValueError(f"无法导入自定义检测适配器模块 {module_name!r}") from exc
    factory = getattr(module, attr, None)
    if not callable(factory):
        raise ValueError(f"自定义检测适配器 {spec!r} 不可调用")
    return factory


def _resolve_custom_adapter() -> Optional[Callable]:
    spec = os.getenv("LESION_CUSTOM_DETECTOR_ADAPTER", "").strip()
    if spec:
        return _import_factory(spec)
    return _default_custom_adapter


def _is_real_number(value) -> bool:
    """Accept Python/numpy real scalars, reject bool/NaN/inf and everything else."""
    return (isinstance(value, numbers.Real) and not isinstance(value, bool)
            and math.isfinite(float(value)))


def _validate_custom_lesions(lesions, shape) -> None:
    """Reject malformed adapter rows before ``filter_candidates`` touches them.

    The anatomy filter reads ``box`` and ``confidence`` without re-checking them,
    so an untrusted adapter must never hand over rows that would crash or
    fabricate a finding outside the volume.
    """
    from .algorithms import validate_box
    if not isinstance(lesions, list):
        raise ValueError("自定义检测适配器 lesions 必须是列表")
    for row in lesions:
        if not isinstance(row, dict):
            raise ValueError("自定义检测适配器病灶行必须是 JSON 对象")
        box = row.get("box")
        if (not isinstance(box, (list, tuple)) or len(box) != 6
                or not all(_is_real_number(value) for value in box)):
            raise ValueError("自定义检测适配器病灶 box 必须是六个有限数值坐标")
        try:
            validate_box([float(value) for value in box], shape)
        except ValueError as exc:
            raise ValueError(f"自定义检测适配器病灶 box 无效：{exc}") from exc
        if not _is_real_number(row.get("confidence")):
            raise ValueError("自定义检测适配器病灶 confidence 必须是有限数值")
        lesion_id = row.get("lesionId")
        if not isinstance(lesion_id, str) or not lesion_id:
            raise ValueError("自定义检测适配器病灶缺少 lesionId")


class DetectorProvider:
    name: str = ""

    def detect(self, volume, affine_lps) -> dict:
        raise NotImplementedError


class MonaiDetectorProvider(DetectorProvider):
    """Thin wrapper that preserves the existing MONAI detector unchanged."""

    name = MONAI_PROVIDER

    def detect(self, volume, affine_lps):
        from .models import detect as monai_detect
        return monai_detect(volume, affine_lps)


class CustomDetectorProvider(DetectorProvider):
    """Contract-gated provider that only runs through an installed adapter."""

    name = CUSTOM_PROVIDER

    def __init__(self, entry):
        self.entry = validate_custom_provider(entry)
        self.revision = self.entry["revision"]

    def detect(self, volume, affine_lps):
        factory = _resolve_custom_adapter()
        if factory is None:
            raise ValueError(
                "自定义模型适配器未注册；拒绝回退到 MONAI 或演示模型。"
                "请安装适配器并设置 LESION_CUSTOM_DETECTOR_ADAPTER")
        from .models import verify_weights
        # Reuse the existing deterministic digest check so a missing or changed
        # weight file fails before any inference runs.
        verify_weights(self.entry)
        result = factory(self.entry, volume, affine_lps)
        if not isinstance(result, dict):
            raise ValueError("自定义检测适配器必须返回字典结果")
        _validate_custom_lesions(result.get("lesions"), volume.shape)
        warnings = result.get("warnings")
        result["warnings"] = warnings if isinstance(warnings, list) else []
        # The manifest revision is authoritative: never let the adapter report a
        # different model version, demo flag or prediction provenance.
        result["modelVersion"] = self.revision
        result.update(detector_metadata(self.name))
        return result


def resolve_detector(provider: str, manifest_data=None) -> DetectorProvider:
    """Resolve the active detector provider from the validated provider name."""
    if provider not in KNOWN_PROVIDERS:
        raise ValueError(f"未知模型提供方 {provider!r}")
    if provider == CUSTOM_PROVIDER:
        providers = manifest_data.get("providers", {}) if isinstance(manifest_data, dict) else {}
        entry = providers.get(CUSTOM_PROVIDER) if isinstance(providers, dict) else None
        if entry is None:
            raise ValueError(
                "LESION_REMOTE_MODEL_PROVIDER=custom 但模型清单缺少 providers.custom；"
                "拒绝回退到其他模型")
        return CustomDetectorProvider(entry)
    return MonaiDetectorProvider()
