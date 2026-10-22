#!/usr/bin/env python3
"""CPU-only source identity and image-binding audit; no training or scoring."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "services/lesion-imaging/scripts"))
from aic_p1_source_audit import main

if __name__ == "__main__":
    main()
