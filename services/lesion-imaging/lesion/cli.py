"""Local operator commands, not exposed as HTTP upload of arbitrary server paths."""
import argparse
import json
import time
from pathlib import Path

import numpy as np


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    build = commands.add_parser("build-index")
    build.add_argument("--manifest", required=True, help="经审核的病灶级证据JSON数组；构建全量快照")
    build.add_argument("--root", required=True)
    build.add_argument("--research-v2", action="store_true",
                       help="写入 root/research-v2 隔离快照，不触碰线上 current 指针")
    revoke = commands.add_parser("revoke")
    revoke.add_argument("--root", required=True)
    revoke.add_argument("--evidence-id", required=True)
    rollback = commands.add_parser("activate")
    rollback.add_argument("--root", required=True)
    rollback.add_argument("--snapshot", required=True)
    smoke = commands.add_parser("smoke")
    source = smoke.add_mutually_exclusive_group(required=True)
    source.add_argument("--volume", help="volume.npy；需同时提供 --metadata")
    source.add_argument("--dicom-dir", help="单个 CT 序列目录，本地构建体数据，不写出标识")
    smoke.add_argument("--metadata")
    smoke.add_argument("--output", required=True)
    smoke.add_argument("--labels-output", help="可选：保存解剖标签图 npz")
    args = parser.parse_args()
    if args.command == "smoke":
        import torch
        from .models import detect_chest, ImageEncoder, Reranker
        from .algorithms import crops
        start = time.monotonic()
        if args.dicom_dir:
            from .dicom import read_series, build_volume
            groups, _patient = read_series(sorted(Path(args.dicom_dir).glob("*.dcm")))
            if len(groups) != 1:
                raise SystemExit("目录必须只包含一个序列")
            volume, meta = build_volume(next(iter(groups.values())))
        else:
            if not args.metadata:
                raise SystemExit("--volume 需要 --metadata")
            meta = json.loads(Path(args.metadata).read_text(encoding="utf-8"))
            volume = np.load(args.volume, allow_pickle=False)
        timings = {"volumeLoadSeconds": time.monotonic()-start, "shape": list(volume.shape)}
        start = time.monotonic()
        torch.cuda.reset_peak_memory_stats()
        result, labels = detect_chest(volume, meta["affineLps"])
        timings.update(detectionSeconds=time.monotonic()-start, peakGpuBytesDetection=torch.cuda.max_memory_allocated())
        if args.labels_output and labels is not None:
            np.savez_compressed(args.labels_output, labels=labels)
        if result["lesions"]:
            start = time.monotonic()
            images = crops(volume, result["lesions"][0]["box"], meta["spacing"])
            with ImageEncoder() as encoder:
                vector = encoder.encode_lesion(images)
            timings.update(encodingSeconds=time.monotonic()-start, embeddingDimensions=len(vector))
            start = time.monotonic()
            with Reranker() as reranker:
                score = reranker.score("肺结节", "放射科医师标注的肺结节；非病理确诊")
            timings.update(rerankingSeconds=time.monotonic()-start, rerankingFinite=bool(np.isfinite(score)))
        timings.update(peakGpuBytes=torch.cuda.max_memory_allocated(), gpu=torch.cuda.get_device_name(0))
        Path(args.output).write_text(json.dumps({"technicalSmokeOnly": True,"result":result,"timings":timings},ensure_ascii=False,indent=2),encoding="utf-8")
    else:
        from .corpus import Corpus
        root = Path(args.root)
        if args.command == "build-index" and args.research_v2:
            root = root / "research-v2"
        corpus = Corpus(root)
        if args.command == "build-index":
            print(corpus.ingest(json.loads(Path(args.manifest).read_text(encoding="utf-8"))))
        elif args.command == "revoke":corpus.revoke(args.evidence_id)
        else:corpus.activate(args.snapshot)


if __name__ == "__main__":main()
