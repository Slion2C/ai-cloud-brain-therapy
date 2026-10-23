"""Build fixed image Top-50 pools for the untouched CT-DINO holdout."""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np

from scripts.evaluate_multiview_embedding_ensemble import normalize, sha256_file


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--baseline-embeddings", type=Path, required=True)
    parser.add_argument("--freeze", type=Path, required=True)
    parser.add_argument("--partition", choices=("development", "test", "combined"), required=True)
    parser.add_argument("--pool-size", type=int, default=50)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    freeze = json.loads(args.freeze.read_text(encoding="utf-8"))
    if args.partition == "development":
        queries = freeze["newDevelopmentQueries"]
    elif args.partition == "test":
        queries = freeze["newTestQueries"]
    else:
        queries = freeze["newDevelopmentQueries"] + freeze["newTestQueries"]
    by_id = {row["caseId"]: i for i, row in enumerate(rows)}
    embeddings = normalize(np.load(args.baseline_embeddings, allow_pickle=False))
    if len(embeddings) != len(rows):
        raise ValueError("baseline embeddings do not align with manifest")
    gallery = [i for i, row in enumerate(rows) if row["partition"] == "gallery"]
    gallery_patients = {rows[i]["subjectId"] for i in gallery}
    outcomes = []
    for query in queries:
        qid = query["queryCaseId"]
        expected_partition = query["partition"]
        if qid not in by_id or rows[by_id[qid]]["partition"] != expected_partition:
            raise ValueError("frozen query is missing or in the wrong partition")
        qi = by_id[qid]
        if rows[qi]["subjectId"] in gallery_patients:
            raise ValueError("query patient overlaps gallery")
        scores = embeddings[gallery] @ embeddings[qi]
        order = sorted(range(len(gallery)), key=lambda position: (-float(scores[position]), rows[gallery[position]]["caseId"]))
        pool = [rows[gallery[position]]["caseId"] for position in order[:args.pool_size]]
        outcomes.append({"queryCaseId": qid, "querySubjectId": rows[qi]["subjectId"],
                         "partition": query["partition"], "excludedSubjectIds": [rows[qi]["subjectId"]],
                         "imageOrder": pool})
    report = {
        "schema": "lesion-ct-dino-holdout-diagnostics-v1", "technicalOnly": True,
        "clinicalEvaluation": False, "activeIndexModified": False,
        "patientIsolationVerified": True, "queryPolicy": "frozen previously unqueried patient; lexicographically first case",
        "poolSize": args.pool_size, "partition": args.partition, "queryCount": len(outcomes),
        "freezeSHA256": sha256_file(args.freeze), "manifestSHA256": sha256_file(args.manifest),
        "baselineEmbeddingsSHA256": sha256_file(args.baseline_embeddings),
        "labelStatus": "source SR technical proxy; missing/neutral is unjudged",
        "outcomes": outcomes,
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"partition": args.partition, "queryCount": len(outcomes),
                      "sha256": sha256_file(args.output)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
