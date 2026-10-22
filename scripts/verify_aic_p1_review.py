#!/usr/bin/env python3
"""Verify a private P1.1 A/B handoff without printing task contents."""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
sys.path.append(str(ROOT / "services" / "lesion-imaging"))

from aic_p1.review import verify_handoff


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, required=True)
    args = parser.parse_args()
    print(json.dumps(verify_handoff(args.root), ensure_ascii=True))


if __name__ == "__main__":
    main()
