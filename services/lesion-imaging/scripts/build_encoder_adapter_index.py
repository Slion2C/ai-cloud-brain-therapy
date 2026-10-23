"""Build an isolated research FAISS snapshot from adapted lesion vectors.

The input matrix is expected to use the frozen base encoder space. Only rows in
the fixed ``gallery`` partition are written to the index. The output directory
is a complete Corpus root and is intended to be ``.../research-v2``; it never
touches an existing production Corpus root.
"""
import argparse
import json
from pathlib import Path

import numpy as np
import faiss

from lesion.algorithms import normalized
from lesion.corpus import Corpus, RETRIEVAL_VERSION


REQUIRED_PARTITIONS = {"gallery", "development", "test"}
REQUIRED_FIELDS = ("evidenceId", "caseId", "subjectId", "partition")


def _scalar(payload, name):
    if name not in payload:
        raise ValueError(f"适配器缺少 {name}")
    value = str(np.asarray(payload[name]).reshape(()))
    if not value:
        raise ValueError(f"适配器 {name} 为空")
    return value


def load_adapter(path):
    with np.load(path, allow_pickle=False) as payload:
        left = np.asarray(payload["left"], dtype=np.float32)
        right = np.asarray(payload["right"], dtype=np.float32)
        scale = float(np.asarray(payload["scale"]).reshape(()))
        base_revision = _scalar(payload, "baseRevision")
        adapter_revision = _scalar(payload, "adapterRevision")
    if left.ndim != 2 or right.ndim != 2 or left.shape[1] != right.shape[0]:
        raise ValueError("适配器矩阵形状无效")
    if left.shape[0] != right.shape[1] or not np.isfinite(left).all() or not np.isfinite(right).all():
        raise ValueError("适配器维度或数值无效")
    if not np.isfinite(scale) or abs(scale) > 2:
        raise ValueError("适配器缩放无效")
    return left, right, scale, base_revision, adapter_revision


def adapt(matrix, adapter_path):
    left, right, scale, base_revision, adapter_revision = load_adapter(adapter_path)
    matrix = np.asarray(matrix, dtype=np.float32)
    if matrix.ndim != 2 or matrix.shape[1] != left.shape[0]:
        raise ValueError("输入向量维度与适配器不匹配")
    adapted = matrix + scale * ((matrix @ right.T) @ left.T)
    return normalized(adapted).astype(np.float32), base_revision, adapter_revision


def validate_records(records, embeddings):
    if not isinstance(records, list) or not records:
        raise ValueError("元数据必须是非空数组")
    if len(records) != len(embeddings):
        raise ValueError("向量数量与元数据记录数不一致")
    if not np.isfinite(embeddings).all():
        raise ValueError("输入向量包含非有限值")
    partitions = {row.get("partition") for row in records}
    if not REQUIRED_PARTITIONS.issubset(partitions):
        raise ValueError("缺少固定 gallery/development/test 患者分区")
    for key in REQUIRED_FIELDS:
        if any(not row.get(key) for row in records):
            raise ValueError(f"记录缺少 {key}")
    for field in ("evidenceId", "caseId"):
        values = [row[field] for row in records]
        if len(values) != len(set(values)):
            raise ValueError(f"{field} 必须唯一")
    by_subject = {}
    for row in records:
        subject = row["subjectId"]
        partition = row["partition"]
        previous = by_subject.setdefault(subject, partition)
        if previous != partition:
            raise ValueError("患者跨 partition 泄漏")
    gallery = [i for i, row in enumerate(records) if row["partition"] == "gallery"]
    if not gallery:
        raise ValueError("gallery 为空")
    return gallery


def build(embeddings_path, metadata_path, adapter_path, output_root):
    records = json.loads(Path(metadata_path).read_text(encoding="utf-8"))
    embeddings = np.load(embeddings_path, mmap_mode="r", allow_pickle=False)
    gallery = validate_records(records, embeddings)
    adapted, base_revision, adapter_revision = adapt(embeddings, adapter_path)
    effective_version = f"{base_revision}+adapter-{adapter_revision}"
    gallery_records = []
    for index in gallery:
        row = dict(records[index])
        row.pop("partition", None)
        row["split"] = "retrieval"
        row["association"] = "LESION"
        row["imageSource"] = "REMOTE_LIBRARY"
        gallery_records.append(row)
    corpus = Corpus(Path(output_root))
    snapshot = corpus.publish(gallery_records, adapted[gallery], effective_version)
    base_matrix = normalized(np.asarray(embeddings, dtype=np.float32))[gallery].astype(np.float32)
    baseline_index = faiss.IndexFlatIP(base_matrix.shape[1])
    baseline_index.add(base_matrix)
    faiss.write_index(baseline_index, str(Path(output_root) / snapshot / "baseline.index.faiss"))
    report = {
        "schema": "lesion-encoder-adapter-index-v1",
        "technicalOnly": True,
        "activeIndexModified": False,
        "outputRoot": str(Path(output_root).resolve()),
        "snapshot": snapshot,
        "encoderVersion": effective_version,
        "baseEncoderRevision": base_revision,
        "adapterRevision": adapter_revision,
        "pipeline": corpus._load_snapshot(snapshot)["data"]["pipeline"],
        "retrievalVersion": RETRIEVAL_VERSION,
        "galleryLesions": len(gallery_records),
        "galleryPatients": len({row["subjectId"] for row in gallery_records}),
        "heldOutPartitionsExcluded": ["development", "test"],
        "clinicalRelevanceLabelsUsed": False,
    }
    Path(output_root, "build-report.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--embeddings", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--adapter", required=True)
    parser.add_argument("--output-root", required=True,
                        help="独立 research-v2 Corpus 根目录，不要指向线上 corpus")
    args = parser.parse_args()
    print(json.dumps(build(args.embeddings, args.metadata, args.adapter, args.output_root),
                     ensure_ascii=False))


if __name__ == "__main__":
    main()
