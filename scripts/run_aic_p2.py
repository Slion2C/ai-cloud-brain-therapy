#!/usr/bin/env python3
"""AIC P2 isolated resilience and evidence delivery; parent experiments remain read-only."""
import argparse
import json
import sys
from pathlib import Path

sys.path.append(str(Path(__file__).resolve().parents[1] / "services/lesion-imaging"))
from aic_p2.workflow import freeze, package, report, safety_probes, stress, verify


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    for command in ("freeze", "verify", "safety", "stress", "report", "package"):
        p = sub.add_parser(command)
        p.add_argument("--root", type=Path, required=True)
        if command == "freeze":
            for name in ("p0-root", "p1-root", "p0-public", "p1-public", "jar", "runtime"):
                p.add_argument("--" + name, type=Path, required=True)
            p.add_argument("--run-id", required=True)
        if command == "package":
            p.add_argument("--output", type=Path, required=True)
    args = vars(parser.parse_args())
    command = args.pop("command")
    result = {"freeze": freeze, "verify": verify, "safety": safety_probes,
              "stress": stress, "report": report, "package": package}[command](**args)
    print(json.dumps(result, ensure_ascii=True))


if __name__ == "__main__":
    main()
