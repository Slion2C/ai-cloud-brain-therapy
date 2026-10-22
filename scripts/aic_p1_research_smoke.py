#!/usr/bin/env python3
"""Azure-only bounded smoke using a temporary CUDA service and SSH forward."""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import shlex
import subprocess
import sys
import time

from aic_p0.core import now, read, write
from aic_p1_remote_evidence import HEALTH_SCRIPT, command_json, tunnel_options
from aic_p1_remote import state


GPU_PYTHON = "/root/miniconda3/envs/cloudbrain-lesion/bin/python"
GPU_DATA = "/root/autodl-tmp/cloudbrain-lesion"


def execute(root, batch=False, cache_root=None):
    root = Path(root).resolve()
    run = read(root / "run/run.json")
    if root.parent != Path("/data/aic-p1") or root.name != run["runId"]:
        raise ValueError("PRIVATE_RESEARCH_ROOT_REQUIRED")
    if (root / "research-lifecycle.json").exists():
        raise ValueError("RESEARCH_RUN_ALREADY_DISPATCHED")
    _, _, tunnel_text = state()
    options = tunnel_options(tunnel_text)
    remote_root = "/root/autodl-tmp/aic-p1/" + run["runId"]
    remote_tool = remote_root + "/tools/scripts/aic_p1_research_gpu.py"
    control = "/tmp/" + run["runId"] + ".sock"
    ssh = ["docker", "exec", "cloudbrain-lesion-tunnel", "ssh", *options]

    def remote(command, timeout=120):
        result = subprocess.run([*ssh, shlex.join(command)], capture_output=True, timeout=timeout)
        if result.returncode:
            raise ValueError("RESEARCH_REMOTE_COMMAND_FAILED")
        return result.stdout

    lifecycle = {"runId": run["runId"], "bindingSha256": run["bindingSha256"],
                 "createdAt": now(), "status": "STARTING", "clinicalStatus": "UNSCORABLE",
                 "gpuResearchPort": 8098, "libraryServiceStarted": False}
    write(root / "research-lifecycle.json", lifecycle, immutable=True)
    tunnel = None
    service_attempted = False
    descriptor = root / "input" / ("batch-inputs.json" if batch else "adapter.json")
    try:
        service_attempted = True
        remote([GPU_PYTHON, remote_tool, "start", "--root", remote_root,
                "--service-source", "/root/autodl-tmp/lesion-imaging-chest",
                "--index", GPU_DATA + "/data/lidc-1000-offline-ranking-v1/research-gallery.faiss",
                "--gallery", GPU_DATA + "/data/lidc-1000-offline-ranking-v1/research-gallery.json"])
        tunnel = subprocess.Popen([*ssh, "-M", "-S", control, "-o", "ControlMaster=yes",
                                   "-o", "ExitOnForwardFailure=yes", "-N",
                                   "-L", "127.0.0.1:18199:127.0.0.1:8098"],
                                  stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            if tunnel.poll() is not None:
                raise ValueError("RESEARCH_TUNNEL_EXITED")
            health = command_json(["docker", "exec", "-e", "AIC_P1_SMOKE_GPU_PORT=18199",
                                   "cloudbrain-lesion-gateway", "python", "-c", HEALTH_SCRIPT])
            if health.get("gpu", {}).get("httpStatus") == 200:
                break
            time.sleep(2)
        else:
            raise ValueError("RESEARCH_ENCODER_HEALTH_TIMEOUT")
        tool = root / "tools/scripts/aic_p1_remote.py"
        binding = ["--root", str(root), "--run-root", str(root / "run"),
                   "--adapter", str(descriptor), "--research"]
        subprocess.run([sys.executable, str(tool), "probe", *binding], check=True, stdout=subprocess.DEVNULL)
        if read(root / "gpu-probe.json")["status"] != "READY_FOR_SMOKE":
            raise ValueError("RESEARCH_PROBE_NOT_READY")
        gateway = command_json(["docker", "inspect", "cloudbrain-lesion-gateway"])[0]
        env = dict(v.split("=", 1) for v in gateway["Config"]["Env"] if "=" in v)
        token = env.get("LESION_GPU_TOKEN", "")
        if len(token) < 32:
            raise ValueError("GPU_RUNTIME_TOKEN_MISSING")
        command = ["nsenter", "--target", str(gateway["State"]["Pid"]), "--net", sys.executable,
                   str(root / "tools/scripts/run_aic_p1.py"), "infer-batch" if batch else "infer-smoke",
                   "--root", str(root / "run"), "--inputs" if batch else "--adapter", str(descriptor),
                   "--gpu-probe", str(root / "gpu-probe.json")]
        if batch and cache_root:
            command.extend(["--cache-root", str(cache_root)])
        subprocess.run(command, check=True, timeout=25000 if batch else 520, stdout=subprocess.DEVNULL,
                       env={**os.environ, "LESION_SERVICE_TOKEN": token})
        subprocess.run([sys.executable, str(tool), "verify-production", *binding], check=True, stdout=subprocess.DEVNULL)
        lifecycle["status"] = read(root / "run" / ("batch-inference.json" if batch else "infer-smoke.json"))["status"]
    except BaseException as error:
        lifecycle.update(status="FAILED", errorType=type(error).__name__)
        if isinstance(error, ValueError):
            lifecycle["errorCode"] = str(error)
        raise
    finally:
        cleanup = []
        if tunnel is not None:
            result = subprocess.run(["docker", "exec", "cloudbrain-lesion-tunnel", "ssh", "-S", control,
                                     "-O", "exit", *options], capture_output=True, timeout=15)
            cleanup.append({"resource": "temporaryTunnel", "stopAccepted": result.returncode == 0})
            try:
                tunnel.wait(timeout=15)
            except subprocess.TimeoutExpired:
                tunnel.terminate()
                tunnel.wait(timeout=15)
        if service_attempted:
            try:
                remote([GPU_PYTHON, remote_tool, "stop", "--root", remote_root])
                cleanup.append({"resource": "temporaryEncoder", "stopAccepted": True})
                archive_code = (
                    "import hashlib,json,tarfile;from pathlib import Path;"
                    f"r=Path({remote_root!r});a=r.parent/(r.name+'-private.tar.gz');"
                    "assert not a.exists();"
                    "t=tarfile.open(a,'w:gz');t.add(r,arcname=r.name);t.close();a.chmod(0o600);"
                    "print(json.dumps({'sha256':hashlib.sha256(a.read_bytes()).hexdigest(),'bytes':a.stat().st_size}))")
                archive = json.loads(remote([GPU_PYTHON, "-c", archive_code]))
                write(root / "gpu-archive-receipt.json", archive, immutable=True)
            except (ValueError, OSError, subprocess.TimeoutExpired):
                cleanup.append({"resource": "temporaryEncoder", "stopAccepted": False})
        lifecycle.update(finishedAt=now(), cleanup=cleanup)
        write(root / "research-lifecycle-result.json", lifecycle, immutable=True)
    return {"runId": run["runId"], "status": lifecycle["status"], "clinicalStatus": "UNSCORABLE"}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--batch", action="store_true")
    parser.add_argument("--cache-root", type=Path)
    args = parser.parse_args()
    print(json.dumps(execute(args.root, args.batch, args.cache_root)))
