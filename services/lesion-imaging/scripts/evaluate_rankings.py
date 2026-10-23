"""Compare image-only, size-only, BGE-only, joint RRF and structured v4.

Optional ``ablationRanks`` in each query are scored as fixed-FOV, no-size,
no-text-rerank and no-source-gate ablations.  Rankings must be exported by a
versioned run; this script never reconstructs a model pipeline implicitly.
"""

import argparse
import json
from pathlib import Path

from lesion.evaluation import evaluate_run


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dataset", required=True)
    parser.add_argument("--run", required=True, help="GPU/API 导出的候选、基线分数及可选 v4Channels/v4Score")
    parser.add_argument("--output", required=True)
    parser.add_argument("--rrf-k", type=int, default=60)
    parser.add_argument("--bootstrap-samples", type=int, default=0)
    parser.add_argument("--bootstrap-seed", type=int, default=20260926)
    args = parser.parse_args()
    dataset = json.loads(Path(args.dataset).read_text(encoding="utf-8"))
    run = json.loads(Path(args.run).read_text(encoding="utf-8"))
    report = evaluate_run(dataset, run, rrf_k=args.rrf_k,
                          bootstrap_samples=args.bootstrap_samples,
                          bootstrap_seed=args.bootstrap_seed)
    Path(args.output).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report["summary"], ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
