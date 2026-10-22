#!/usr/bin/env python3
"""Run the existing Node evaluator without a network or business database access."""
import argparse
import json
import os
import subprocess
from pathlib import Path

from aic_p0.core import file_sha, read, write


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--base", type=Path, required=True)
    p.add_argument("--configure", action="store_true")
    p.add_argument("--input", type=Path)
    p.add_argument("--output", type=Path)
    a = p.parse_args()
    base = a.base.resolve()
    if not str(base).startswith("/data/aic-p0/"):
        raise ValueError("PRIVATE_VM_ROOT_REQUIRED")
    if a.configure:
        probe = subprocess.run(["docker", "image", "inspect", "node:22-alpine"], capture_output=True)
        if probe.returncode:
            subprocess.run(["docker", "pull", "node:22-alpine"], stdout=subprocess.DEVNULL, check=True)
            probe = subprocess.run(["docker", "image", "inspect", "node:22-alpine"], capture_output=True, check=True)
        image_id = json.loads(probe.stdout)[0]["Id"]
        write(base / "statistics-runtime.json", {"imageSha256": image_id, "toolSha256": file_sha(Path(__file__))}, immutable=True)
        write(base / "statistics-argv.json", ["python3", str(Path(__file__).resolve()), "--base", str(base),
              "--input", "{input}", "--output", "{output}"], immutable=True)
        print(json.dumps({"status": "STATISTICS_RUNNER_READY", "imageSha256": image_id}))
        return 0
    expected = base / "run" / "compatibility"
    if a.input.resolve() != expected / "statistics-input.json" or a.output.resolve() != expected / "statistics-report.json":
        raise ValueError("STATISTICS_PATH_INVALID")
    runtime = read(base / "statistics-runtime.json")
    command = ["docker", "run", "--rm", "--network=none", "--user", f"{os.getuid()}:{os.getgid()}",
               "--cap-drop=ALL", "--security-opt=no-new-privileges", "--read-only", "--memory=256m",
               "-v", f"{base}:{base}:rw", runtime["imageSha256"], "node",
               str(base / "postprocess-tools" / "evaluate-aic-platform.mjs"), "--input", str(a.input), "--output", str(a.output)]
    return subprocess.run(command, check=False).returncode


if __name__ == "__main__":
    raise SystemExit(main())
