"""Run one real cross-patient query against an isolated learned-fusion snapshot."""
import argparse
import json
from pathlib import Path

import numpy as np

from lesion.corpus import Corpus
from train_encoder_adapter import load_records
from evaluate_encoder_adapter import normalize, transform


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--embeddings", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--adapter", required=True)
    parser.add_argument("--corpus", required=True)
    parser.add_argument("--fusion-model", required=True)
    args = parser.parse_args()
    records = load_records(args.metadata)
    raw = np.load(args.embeddings, allow_pickle=False)
    baseline = normalize(raw)
    adapted = transform(raw, args.adapter)
    query_index = next(i for i, row in enumerate(records) if row.get("partition") == "development")
    query = dict(records[query_index])
    query.update(lesionId="learned-fusion-smoke", origin="DOCTOR")
    version = None
    with np.load(args.adapter, allow_pickle=False) as payload:
        version = f"{str(np.asarray(payload['baseRevision']).reshape(()))}+adapter-{str(np.asarray(payload['adapterRevision']).reshape(()))}"
    import os
    os.environ["LESION_LEARNED_FUSION_MODEL"] = str(Path(args.fusion_model).resolve())
    result = Corpus(args.corpus).search(
        [query], [adapted[query_index].tolist()], version,
        [query.get("subjectId")], baseline_vectors=[baseline[query_index].tolist()])
    match = result["matches"][0]
    print(json.dumps({
        "status": result["status"],
        "rankingMethod": match["rankingMethod"],
        "modelRevision": match["channelContributions"].get("learnedFusion", {}).get("modelRevision"),
        "cases": [{"caseId": row["caseId"], "score": row["score"]} for row in match["cases"]],
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
