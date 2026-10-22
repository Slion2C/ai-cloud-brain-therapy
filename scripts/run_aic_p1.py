#!/usr/bin/env python3
"""AIC P1 private historical retrieval reevaluation; no production API or index writes."""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

IMAGING = Path(__file__).resolve().parents[1] / "services/lesion-imaging"
sys.path.append(str(IMAGING))

from aic_p1.assets import inventory
from aic_p1.asset_audit import audit_assets
from aic_p1.adapter import validate as validate_adapter
from aic_p1.smoke_inputs import prepare as prepare_smoke_inputs
from aic_p1.smoke_probe import validate_probe
from aic_p0.core import file_sha, read
from aic_p1 import review as p1_review
from aic_p1 import batch, previews
from aic_p1.workflow import (create_child_run, evaluate, freeze, package, preflight,
                             replay, smoke)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    p = sub.add_parser("inventory")
    p.add_argument("--assets", type=Path, required=True)
    p.add_argument("--output", type=Path, required=True)
    for command in ("preflight", "freeze", "asset-audit", "review-export", "review-import",
                    "review-status", "review-repeat", "verify-handoff", "validate-adapter", "prepare-smoke-inputs",
                    "prepare-batch-inputs", "infer-batch", "export-batch-assets", "prepare-previews",
                    "replay", "infer-smoke", "evaluate", "package"):
        p = sub.add_parser(command)
        p.add_argument("--root", type=Path, required=True)
        if command == "asset-audit":
            p.add_argument("--parent-root", type=Path)
            p.add_argument("--assets", type=Path, required=True)
            p.add_argument("--run-id", required=True)
            p.add_argument("--manifest", type=Path)
            p.add_argument("--code-version", default="UNKNOWN")
            p.add_argument("--output", type=Path)
        if command == "freeze":
            for key in ("directory", "manifest", "historical-freeze", "p0-root", "inventory"):
                p.add_argument("--" + key, type=Path, required=True)
            p.add_argument("--run-id", required=True)
            p.add_argument("--code-version", default="UNKNOWN")
        elif command == "infer-batch":
            p.add_argument("--inputs", type=Path, required=True)
            p.add_argument("--gpu-probe", type=Path, required=True)
            p.add_argument("--cache-root", type=Path)
        elif command == "export-batch-assets":
            p.add_argument("--index", type=Path, required=True)
            p.add_argument("--gallery", type=Path, required=True)
            p.add_argument("--output", type=Path, required=True)
        elif command in {"prepare-batch-inputs", "prepare-previews"}:
            p.add_argument("--source-manifest", type=Path, required=True)
            p.add_argument("--source-root", type=Path, required=True)
            p.add_argument("--output", type=Path, required=True)
        elif command == "infer-smoke":
            p.add_argument("--adapter", type=Path)
            p.add_argument("--gpu-probe", type=Path)
        elif command == "validate-adapter":
            p.add_argument("--adapter", type=Path, required=True)
            p.add_argument("--gpu-probe", type=Path)
        elif command == "prepare-smoke-inputs":
            p.add_argument("--source-manifest", type=Path, required=True)
            p.add_argument("--source-root", type=Path, required=True)
            p.add_argument("--case-id", action="append", required=True)
            p.add_argument("--output", type=Path, required=True)
            p.add_argument("--endpoint", choices=("http://127.0.0.1:18097/gpu/encode", "http://127.0.0.1:18199/gpu/encode"),
                           default="http://127.0.0.1:18097/gpu/encode")
        elif command == "evaluate":
            p.add_argument("--p0-root", type=Path)
        elif command == "package":
            p.add_argument("--output", type=Path, required=True)
        elif command == "review-import":
            p.add_argument("--submission", type=Path, required=True)
            p.add_argument("--registry", type=Path, required=True)
        elif command == "review-export":
            p.add_argument("--preview-manifest", type=Path)
        elif command == "review-repeat":
            p.add_argument("--role", choices=("A", "B"), default="A")
    args = vars(parser.parse_args())
    command = args.pop("command")
    if command == "inventory":
        result = inventory(args["assets"], args["output"])
    elif command == "asset-audit":
        if args.get("parent_root"):
            result = create_child_run(args["parent_root"], args["root"], args["assets"], args["run_id"],
                                      args.get("manifest"), args["code_version"])
        else:
            run, cohort = __import__("aic_p1.workflow", fromlist=["load"]).load(args["root"])
            result = audit_assets(args["assets"], args["output"] or args["root"] / "asset-audit.json",
                                  cohort, run=run, manifest=args.get("manifest"), migrate_to=args["root"] / "assets" / "verified")
    elif command == "review-export":
        result = p1_review.export(args["root"], args.get("preview_manifest"))
    elif command == "review-import":
        result = p1_review.import_submission(args["root"], args["submission"], args["registry"])
    elif command == "review-status":
        result = p1_review.status(args["root"])
    elif command == "review-repeat":
        result = p1_review.repeat(args["root"], args["role"])
    elif command == "verify-handoff":
        result = p1_review.verify_handoff(args["root"])
    elif command == "validate-adapter":
        result = validate_adapter(args["adapter"], args["root"])
        if args.get("gpu_probe"):
            if result["status"] != "INPUTS_VERIFIED_RUNTIME_PENDING":
                raise ValueError("GPU_ADAPTER_V2_FULL_INPUTS_REQUIRED")
            run, _ = __import__("aic_p1.workflow", fromlist=["load"]).load(args["root"])
            result.update(validate_probe(read(args["gpu_probe"]), run, file_sha(args["adapter"])))
    elif command == "prepare-smoke-inputs":
        result = prepare_smoke_inputs(args["root"], args["source_manifest"], args["source_root"],
                                      args["case_id"], args["output"], args["endpoint"])
    elif command == "prepare-batch-inputs":
        result = batch.prepare(**args)
    elif command == "infer-batch":
        receipt = batch.infer(**args)
        result = {k: v for k, v in receipt.items() if k != "rows"}
    elif command == "export-batch-assets":
        result = batch.export_assets(**args)
    elif command == "prepare-previews":
        result = previews.prepare(**args)
    else:
        aliases = {"inventory": "inventory_path"}
        args = {aliases.get(k, k): v for k, v in args.items()}
        result = {"preflight": preflight, "freeze": freeze, "replay": replay,
                  "infer-smoke": smoke, "evaluate": evaluate, "package": package}[command](**args)
    # The CLI prints only aggregates. Private per-case files are never printed.
    if command == "evaluate":
        result = {k: result[k] for k in ("runId", "queryCount", "galleryRows", "methodCount", "clinicalStatus")}
    print(json.dumps(result, ensure_ascii=True))


if __name__ == "__main__":
    main()
