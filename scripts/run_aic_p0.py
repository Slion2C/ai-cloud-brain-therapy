#!/usr/bin/env python3
"""Run isolated AIC experiments; no clinical claims are authorized by this tool."""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

from aic_p0 import workflow, review, imaging, compatibility, replay


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    p = sub.add_parser("build-info")
    p.add_argument("--output", type=Path, required=True)
    p.set_defaults(action=lambda a: workflow.build_info(a.output))
    p = sub.add_parser("inventory")
    p.add_argument("--input", type=Path, required=True)
    p.add_argument("--output", type=Path, required=True)
    p.set_defaults(action=lambda a: imaging.inventory(a.input, a.output))
    p = sub.add_parser("freeze")
    p.add_argument("--input", type=Path, required=True)
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--run-id", required=True)
    p.set_defaults(action=lambda a: workflow.freeze(a.input, a.run_root, a.run_id))
    p = sub.add_parser("generate")
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--runner", type=Path, required=True, help="Private JSON argv array; no shell evaluation")
    p.add_argument("--workers", type=int, choices=(1, 2), default=2)
    p.add_argument("--max-calls", type=int, default=80)
    p.add_argument("--timeout", type=int, default=240)
    p.add_argument("--smoke-only", action="store_true")
    p.add_argument("--execute", action="store_true")
    p.set_defaults(action=lambda a: workflow.generate(a.run_root, a.runner, workers=a.workers,
                   max_calls=a.max_calls, timeout=a.timeout, smoke_only=a.smoke_only, execute=a.execute))
    p = sub.add_parser("export-review")
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--imaging-input", type=Path)
    p.set_defaults(action=lambda a: review.export(a.run_root, a.imaging_input))
    p = sub.add_parser("import-review")
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--submission", type=Path, required=True)
    p.add_argument("--registry", type=Path, required=True)
    p.set_defaults(action=lambda a: review.import_submission(a.run_root, a.submission, a.registry))
    p = sub.add_parser("export-repeats")
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--role", choices=("A", "B"), required=True)
    p.set_defaults(action=lambda a: review.export_repeats(a.run_root, a.role))
    p = sub.add_parser("convert-labels")
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--domain", choices=("triage", "lab", "prescription", "imaging"), required=True)
    p.add_argument("--audit", type=Path, required=True)
    p.add_argument("--output", type=Path, required=True)
    p.set_defaults(action=lambda a: review.convert(a.run_root, a.domain, a.audit, a.output))
    p = sub.add_parser("export-compat")
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--statistics-runner", type=Path)
    p.set_defaults(action=lambda a: compatibility.export(a.run_root, a.statistics_runner))
    p = sub.add_parser("replay-gates")
    p.add_argument("--run-root", type=Path, required=True)
    p.add_argument("--jar", type=Path, required=True)
    p.add_argument("--runtime", type=Path, required=True)
    p.set_defaults(action=lambda a: replay.replay(a.run_root, a.jar, a.runtime))
    for name, action in (("evaluate", workflow.evaluate), ("package", workflow.package)):
        p = sub.add_parser(name)
        p.add_argument("--run-root", type=Path, required=True)
        p.add_argument("--output", type=Path, required=True)
        p.set_defaults(action=lambda a, f=action: f(a.run_root, a.output))
    args = parser.parse_args(argv)
    try:
        result = args.action(args)
    except Exception as exc:
        # Parser, provider and filesystem errors can include private input. Emit only fixed codes.
        code = str(exc)
        if not code or any(c not in "ABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789" for c in code):
            code = "PRIVATE_OPERATION_FAILED"
        print(json.dumps({"ok": False, "reasonCode": code}), file=sys.stderr)
        return 2
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
