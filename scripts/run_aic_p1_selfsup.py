#!/usr/bin/env python3
"""Isolated, unlabeled P1 CT self-supervision experiment."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "services/lesion-imaging/scripts"))

from aic_p1_selfsup import main


if __name__ == "__main__":
    main()
