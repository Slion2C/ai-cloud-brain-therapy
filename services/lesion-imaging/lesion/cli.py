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
    revoke = commands.add_parser("revoke")
    revoke.add_argument("--root", required=True)
    revoke.add_argument("--evidence-id", required=True)
    rollback = commands.add_parser("activate")
    rollback.add_argument("--root", required=True)
    rollback.add_argument("--snapshot", required=True)
    smoke = commands.add_parser("smoke")
    smoke.add_argument("--volume", required=True)
    smoke.add_argument("--metadata", required=True)
    smoke.add_argument("--output", required=True)
    args = parser.parse_args()
    if args.command == "smoke":
        import torch
        from .models import detect, ImageEncoder, Reranker
        from .algorithms import crops, fuse
        meta = json.loads(Path(args.metadata).read_text(encoding="utf-8"))
        volume = np.load(args.volume, allow_pickle=False)
        start = time.monotonic()
        torch.cuda.reset_peak_memory_stats()
        result = detect(volume, meta["affineLps"])
        timings = {"detectionSeconds": time.monotonic()-start}
        if result["lesions"]:
            start = time.monotonic()
            images = crops(volume, result["lesions"][0]["box"], meta["spacing"])
            with ImageEncoder() as encoder:
                vector = fuse(encoder.encode([r["tight"] for r in images]), encoder.encode([r["context"] for r in images]))
            timings.update(encodingSeconds=time.monotonic()-start, embeddingDimensions=len(vector))
            start = time.monotonic()
            with Reranker() as reranker:
                score = reranker.score("肺结节", "放射科医师标注的肺结节；非病理确诊")
            timings.update(rerankingSeconds=time.monotonic()-start, rerankingFinite=bool(np.isfinite(score)))
        timings.update(peakGpuBytes=torch.cuda.max_memory_allocated(), gpu=torch.cuda.get_device_name(0))
        Path(args.output).write_text(json.dumps({"technicalSmokeOnly": True,"result":result,"timings":timings},ensure_ascii=False,indent=2),encoding="utf-8")
    else:
        from .corpus import Corpus
        corpus = Corpus(args.root)
        if args.command == "build-index":
            print(corpus.ingest(json.loads(Path(args.manifest).read_text(encoding="utf-8"))))
        elif args.command == "revoke":corpus.revoke(args.evidence_id)
        else:corpus.activate(args.snapshot)


if __name__ == "__main__":main()
