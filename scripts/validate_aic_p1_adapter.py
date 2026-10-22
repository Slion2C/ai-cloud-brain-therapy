#!/usr/bin/env python3
"""Validate a private P1 GPU adapter handoff without dispatching inference."""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from aic_p1.adapter import validate


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, required=True, help="private P1 run root")
    parser.add_argument("--adapter", type=Path, required=True, help="private adapter manifest")
    args = parser.parse_args()
    print(json.dumps(validate(args.adapter, args.root), ensure_ascii=True, sort_keys=True))


if __name__ == "__main__":
    main()
