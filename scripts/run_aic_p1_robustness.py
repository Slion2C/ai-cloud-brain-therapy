#!/usr/bin/env python3
"""Post-training, label-free robustness audit; never updates the source run."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "services/lesion-imaging/scripts"))
from aic_p1_robustness import main

if __name__ == "__main__":
    main()
