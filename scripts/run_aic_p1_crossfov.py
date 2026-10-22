#!/usr/bin/env python3
"""Prepare and explicitly dispatch a quarantined cross-FOV research candidate."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "services/lesion-imaging/scripts"))
from aic_p1_crossfov import main

if __name__ == "__main__":
    main()
