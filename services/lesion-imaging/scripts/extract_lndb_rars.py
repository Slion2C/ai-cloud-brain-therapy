#!/usr/bin/env python3
"""Extract completed LNDb .rar archives using libarchive-c (zero root required)."""
from __future__ import annotations

import argparse
import json
import time
from pathlib import Path

import libarchive


def extract_rar(rar_path: Path, out_dir: Path) -> int:
    out_dir.mkdir(parents=True, exist_ok=True)
    cnt = 0
    with libarchive.file_reader(str(rar_path)) as archive:
        for entry in archive:
            if entry.isdir:
                continue
            target = out_dir / entry.pathname
            target.parent.mkdir(parents=True, exist_ok=True)
            if target.is_file() and entry.size and target.stat().st_size == entry.size:
                cnt += 1
                continue
            with target.open("wb") as f:
                for block in entry.get_blocks():
                    f.write(block)
            cnt += 1
    return cnt


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--lndb-dir",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/lndb",
    )
    parser.add_argument(
        "--state-file",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/download_state.json",
    )
    args = parser.parse_args()

    lndb_dir = Path(args.lndb_dir)
    out_dir = lndb_dir / "extracted"
    state = json.loads(Path(args.state_file).read_text(encoding="utf-8"))
    completed = set(state.get("completed", {}).keys())

    rars = sorted(p for p in lndb_dir.glob("data*.rar")) + sorted(p for p in lndb_dir.glob("testdata*.rar"))
    for rar in rars:
        key = f"lndb/{rar.name}"
        if key not in completed:
            print(f"[SKIP - still downloading] {rar.name}")
            continue
        marker = out_dir / f".done_{rar.stem}"
        if marker.is_file():
            print(f"[SKIP - already extracted] {rar.name}")
            continue
        t0 = time.time()
        print(f"[EXTRACTING] {rar.name} -> {out_dir} ...", flush=True)
        n = extract_rar(rar, out_dir)
        marker.write_text(str(n), encoding="utf-8")
        print(f"[DONE] {rar.name}: {n} files in {time.time()-t0:.1f}s", flush=True)


if __name__ == "__main__":
    main()
