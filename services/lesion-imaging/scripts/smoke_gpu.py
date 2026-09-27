"""Exercise real weights on synthetic pixels or an explicitly supplied public CT.

This verifies runtime compatibility, not medical performance. Nothing is indexed.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import numpy as np
import torch

from lesion.algorithms import crops, fuse, PIPELINE_VERSION
from lesion.models import detect, ImageEncoder, Reranker


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--volume")
    parser.add_argument("--metadata")
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    if bool(args.volume) != bool(args.metadata):
        parser.error("volume and metadata must be supplied together")
    if args.volume:
        volume = np.load(args.volume, allow_pickle=False)
        meta = json.loads(Path(args.metadata).read_text(encoding="utf-8"))
    else:
        volume = np.full((128, 128, 64), -850, dtype=np.float32)
        volume[55:73, 55:73, 27:37] = 20
        meta = {"spacing": [1, 1, 1.25], "affineLps": np.diag([1, 1, 1.25, 1]).tolist()}
    report = {"technicalSmokeOnly": True, "source": "SUPPLIED_CT" if args.volume else "SYNTHETIC",
              "shape": list(volume.shape), "pipeline": PIPELINE_VERSION,
              "gpu": torch.cuda.get_device_name(0), "torch": torch.__version__, "stages": {}}

    def run(name, operation):
        torch.cuda.synchronize()
        torch.cuda.reset_peak_memory_stats()
        started = time.monotonic()
        value = operation()
        torch.cuda.synchronize()
        report["stages"][name] = {"seconds": time.monotonic() - started,
                                 "peakGpuBytes": torch.cuda.max_memory_allocated()}
        print(name, report["stages"][name], flush=True)
        return value

    result = run("detection", lambda: detect(volume, meta["affineLps"]))
    report["detection"] = result
    # No detections is not a normal diagnosis. A geometric probe still tests the encoder.
    box = result["lesions"][0]["box"] if result["lesions"] else [
        *(int(n * .4) for n in volume.shape), *(int(n * .6) for n in volume.shape)]
    report["encodingProbeSource"] = "DETECTOR_ROI" if result["lesions"] else "TECHNICAL_CENTER_CROP"
    images = crops(volume, box, meta["spacing"])

    def encode():
        with ImageEncoder() as encoder:
            return fuse(encoder.encode([r["tight"] for r in images]),
                        encoder.encode([r["context"] for r in images]))

    vector = run("encoding", encode)
    assert np.isfinite(vector).all() and abs(np.linalg.norm(vector) - 1) < 1e-5
    report["embeddingDimensions"] = len(vector)

    def rerank():
        with Reranker() as model:
            return model.score("肺结节", "放射科医师标注的肺结节；非病理确诊")

    score = run("reranking", rerank)
    assert np.isfinite(score)
    report["rerankingFinite"] = True
    Path(args.output).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print("PASS: runtime compatibility only; no diagnostic performance claim", flush=True)


if __name__ == "__main__":
    main()
