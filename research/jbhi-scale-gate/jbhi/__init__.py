"""SCALE-Gate: Scale-Aware Missing-Neutral Multimodal Retrieval with Calibrated Evidence Gating."""
from .geometry import (
    GEOMETRY_FEATURE_NAMES,
    VOLUME_PHYSICS_FEATURE_NAMES,
    extract_box_geometry,
    extract_volume_physics,
    physical_scale_similarity,
)
from .scale_encoder import (
    ScaleAwareProjectionHead,
    ScaleEncoderConfig,
    encode_scale_aware,
    train_scale_encoder,
)
from .mn_fusion import (
    FusionConfig,
    MissingNeutralGatedFusion,
    masked_channel_zscore,
    predict_mn_fusion,
    train_mn_fusion,
)
from .calibrated_gate import (
    UNCERTAINTY_FEATURE_NAMES,
    CalibratedEvidenceGate,
    evaluate_selective_prediction,
    extract_uncertainty_features,
    rank_biased_overlap,
)

__all__ = [
    "GEOMETRY_FEATURE_NAMES",
    "VOLUME_PHYSICS_FEATURE_NAMES",
    "extract_box_geometry",
    "extract_volume_physics",
    "physical_scale_similarity",
    "ScaleAwareProjectionHead",
    "ScaleEncoderConfig",
    "train_scale_encoder",
    "encode_scale_aware",
    "MissingNeutralGatedFusion",
    "FusionConfig",
    "masked_channel_zscore",
    "train_mn_fusion",
    "predict_mn_fusion",
    "UNCERTAINTY_FEATURE_NAMES",
    "CalibratedEvidenceGate",
    "rank_biased_overlap",
    "extract_uncertainty_features",
    "evaluate_selective_prediction",
]
