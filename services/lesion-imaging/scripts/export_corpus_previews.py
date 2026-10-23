"""Export the three representative ROI views already defined by a corpus manifest.

This is a read-only presentation helper. It uses the same ``crops`` function as
index construction and writes PNG files outside the manifest; it never changes
the active FAISS snapshot or evidence records.
"""

import argparse
import base64
import json
from pathlib import Path

import numpy as np

from lesion.algorithms import crops


def export(rows, output):
    output = Path(output)
    output.mkdir(parents=True, exist_ok=True)
    written = []
    for row in rows:
        volume = np.load(row["volumePath"], allow_pickle=False)
        metadata = json.loads(Path(row["metadataPath"]).read_text(encoding="utf-8"))
        views = crops(volume, row["box"], metadata["spacing"])
        case_dir = output / row["caseId"]
        case_dir.mkdir(exist_ok=True)
        for view in views:
            for kind in ("full", "tight", "context"):
                prefix, payload = view[kind].split(",", 1)
                if prefix != "data:image/png;base64":
                    raise ValueError("代表图不是 PNG data URL")
                path = case_dir / f"slice-{view['slice']:03d}-{kind}.png"
                path.write_bytes(base64.b64decode(payload, validate=True))
                written.append(str(path))
    return written


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    rows = json.loads(Path(args.manifest).read_text(encoding="utf-8"))
    written = export(rows, args.output)
    print(f"导出 {len(written)} 张 PNG 预览")


if __name__ == "__main__":
    main()

