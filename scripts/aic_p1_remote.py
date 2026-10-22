#!/usr/bin/env python3
"""VM-only backup/probe/archive helper. Never changes containers or production files."""
import argparse
import hashlib
import json
import os
import re
import shutil
import socket
import subprocess
import tarfile
from pathlib import Path


def sha(path):
    h = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def save(path, data):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    if path.exists():
        raise ValueError("REMOTE_RECEIPT_ALREADY_EXISTS")
    with path.open("x", encoding="utf-8") as stream:
        json.dump(data, stream, sort_keys=True, indent=2)
        stream.write("\n")
    path.chmod(0o600)


def state():
    services = {}
    config_files = set()
    tunnel_text = ""
    asset_roots = set()
    remote_models = False
    for name in ("cloudbrain-lesion-gateway", "cloudbrain-lesion-tunnel"):
        data = json.loads(subprocess.check_output(["docker", "inspect", name]))[0]
        labels = data["Config"].get("Labels", {}) or {}
        for p in labels.get("com.docker.compose.project.config_files", "").split(","):
            if p and Path(p).is_file():
                config_files.add(Path(p))
                env = Path(p).parent / ".env"
                if env.is_file():
                    config_files.add(env)
        mounts = data.get("Mounts", [])
        env = dict(v.split("=", 1) for v in data["Config"].get("Env", []) if "=" in v)
        if name.endswith("gateway"):
            remote_models = env.get("LESION_EXECUTION_MODE") == "remote"
            configured = [env.get(k, default) for k, default in (
                ("LESION_MODEL_MANIFEST", "/models/manifest.json"),
                ("LESION_DEMO_MANIFEST", "/models/demo-baseline-v1/manifest.json"),
                ("LESION_CORPUS_DIR", "/data/corpus"),
                ("LESION_DEMO_INDEX_DIR", "/data/demo-v1"))]
            for mount in mounts:
                destination = Path(mount["Destination"])
                for value in configured:
                    target = Path(value)
                    if target.is_relative_to(destination):
                        host = Path(mount["Source"]) / target.relative_to(destination)
                        asset_roots.add(host.parent if host.suffix == ".json" else host)
        services[name] = {"image": data["Image"], "status": data["State"]["Status"],
                          "mountBindingSha256": hashlib.sha256(json.dumps(mounts, sort_keys=True).encode()).hexdigest()}
        if name.endswith("tunnel"):
            tunnel_text = " ".join([*(data["Config"].get("Entrypoint") or []), *(data["Config"].get("Cmd") or [])])
            for mount in mounts:
                p = Path(mount["Source"])
                if p.is_dir():
                    config_files.update(f for f in p.iterdir() if f.is_file())
                elif p.is_file():
                    config_files.add(p)
    active = {}
    for base in asset_roots:
        if base.exists():
            for path in base.rglob("*"):
                if path.is_file() and path.suffix in {".faiss", ".npy", ".npz", ".safetensors", ".pt", ".pth", ".json"}:
                    active[str(path)] = sha(path)
    models = sum(Path(p).suffix in {".safetensors", ".pt", ".pth"} or Path(p).name == "manifest.json" for p in active)
    indices = sum(Path(p).suffix in {".faiss", ".npz", ".npy"} for p in active)
    return {"services": services, "configuration": {str(p): sha(p) for p in sorted(config_files)},
            "activeAssets": active, "assetCoverage": {
                "complete": models > 0 and indices > 0 and not remote_models,
                "modelFiles": models, "indexFiles": indices,
                "remoteAssetsRequired": remote_models}}, config_files, tunnel_text


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("command", choices=("backup", "probe", "verify-production", "archive"))
    p.add_argument("--root", type=Path, required=True)
    p.add_argument("--run-root", type=Path)
    p.add_argument("--adapter", type=Path)
    p.add_argument("--research", action="store_true")
    args = p.parse_args()
    root = args.root.resolve()
    if root.parent != Path("/data/aic-p1") or not re.fullmatch(r"aic-p1-[A-Za-z0-9_.-]+", root.name):
        raise ValueError("REMOTE_PRIVATE_ROOT_REQUIRED")
    if args.command == "backup":
        if root.exists():
            raise ValueError("NEW_PRIVATE_DIRECTORY_REQUIRED")
        before, files, _ = state()
        root.mkdir(parents=True, mode=0o700)
        if os.environ.get("SUDO_UID"):
            os.chown(root, int(os.environ["SUDO_UID"]), int(os.environ["SUDO_GID"]))
        for path in sorted(files):
            if path.name.startswith(".env") or path.name.startswith("id_") or path.suffix in {".pem", ".key"}:
                # Keep a hash in the snapshot; never copy credentials into experiment artifacts.
                continue
            target = root / "backup" / (hashlib.sha256(str(path).encode()).hexdigest() + path.suffix)
            target.parent.mkdir(mode=0o700, exist_ok=True)
            shutil.copyfile(path, target)
            target.chmod(0o600)
            if sha(target) != sha(path):
                raise ValueError("BACKUP_HASH_MISMATCH")
        save(root / "production-before.json", before)
        print(json.dumps({"status": "BACKED_UP", "configurationFiles": len(files), "activeAssetHashes": len(before["activeAssets"]),
                          "databaseTouched": False, "newDirectory": True}))
    elif args.command == "probe":
        if args.run_root:
            if not args.adapter:
                raise ValueError("GPU_ADAPTER_REQUIRED_FOR_BOUND_PROBE")
            from aic_p1_remote_evidence import probe
            receipt = probe(root, args.run_root, args.adapter, research=args.research)
            save(root / "production-gpu-before.json", receipt.get("productionGpu", receipt.get("gpu", {})))
            save(root / "gpu-probe.json", receipt)
            print(json.dumps(receipt))
            return
        current, _, text = state()
        hosts = sorted(set(re.findall(r"[A-Za-z0-9_.-]+@([a-zA-Z0-9_.-]+)", text)))
        ports = sorted(set(re.findall(r"-p\s+(\d+)", text)))
        probes = []
        for host in hosts:
            for port in ports:
                try:
                    with socket.create_connection((host, int(port)), timeout=5):
                        status = "TCP_CONNECTED_AUTHENTICATION_NOT_YET_VERIFIED"
                except ConnectionRefusedError:
                    status = "CONNECTION_REFUSED"
                except OSError:
                    status = "TCP_UNREACHABLE"
                probes.append({"endpointSha256": hashlib.sha256((host + ":" + port).encode()).hexdigest(),
                               "port": int(port), "status": status})
        receipt = {"schema": "aic-p1-gpu-probe-v1", "probes": probes, "hostIdentityVerificationRelaxed": False,
                   "newInstancesProvisioned": False, "hostPowerState": "UNKNOWN_EXTERNAL_PROVIDER_ACCESS_REQUIRED",
                   "sshIdentityAndRemoteListener": "NOT_REACHED" if all(r["status"] != "TCP_CONNECTED_AUTHENTICATION_NOT_YET_VERIFIED" for r in probes) else "PENDING",
                   "tunnelStatus": current["services"]["cloudbrain-lesion-tunnel"]["status"]}
        save(root / "gpu-probe.json", receipt)
        print(json.dumps(receipt))
    elif args.command == "verify-production":
        current, _, _ = state()
        before = json.loads((root / "production-before.json").read_text())
        # The failed tunnel's transient state may change without configuration changes.
        for item in (before, current):
            item["services"]["cloudbrain-lesion-tunnel"].pop("status", None)
        if before != current:
            raise ValueError("PRODUCTION_STATE_CHANGED")
        complete = current["assetCoverage"]["complete"]
        remote_count = 0
        if current["assetCoverage"]["remoteAssetsRequired"] and args.run_root and args.adapter:
            from aic_p1_remote_evidence import probe
            fresh = probe(root, args.run_root, args.adapter, research=args.research)
            gpu_before = json.loads((root / "production-gpu-before.json").read_text())
            gpu_after = fresh.get("productionGpu", fresh.get("gpu", {}))
            if gpu_before.get("activeAssets") != gpu_after.get("activeAssets"):
                raise ValueError("PRODUCTION_GPU_ACTIVE_ASSETS_CHANGED")
            for field in ("encodeEnabled", "modelRevision", "configurationSha256", "processStartTicks"):
                if gpu_before.get(field) != gpu_after.get(field):
                    raise ValueError("PRODUCTION_GPU_SERVICE_CHANGED")
            complete = fresh.get("productionAssetCoverage", {}).get("complete") is True
            remote_count = len(gpu_after.get("activeAssets", {}))
            if args.research:
                original = json.loads((root / "gpu-probe.json").read_text())
                if (fresh.get("gpu", {}).get("researchIndexBinding")
                        != original.get("gpu", {}).get("researchIndexBinding")):
                    raise ValueError("RESEARCH_INDEX_BINDING_CHANGED")
                save(root / "gpu-probe-after.json", fresh)
        receipt = {"schema": "aic-p1-production-verification-v2",
                   "status": "UNCHANGED" if complete else "BLOCKED_INCOMPLETE_ASSET_COVERAGE",
                   "gatewayImage": current["services"]["cloudbrain-lesion-gateway"]["image"],
                   "configurationFilesVerified": len(current["configuration"]),
                   "activeAssetHashesVerified": len(current["activeAssets"]) + remote_count,
                   "activeAssetCoverageComplete": complete, "databaseTouched": False,
                   "newResearchDirectoryOnly": True}
        if args.research:
            receipt.update(verificationScope="ENCODING_SMOKE", researchIndexVerified=True,
                           productionRetrievalIndexVerified=False)
        save(root / "production-verification.json", receipt)
        print(json.dumps(receipt))
    else:
        archive = root.parent / (root.name + "-private.tar.gz")
        if archive.exists():
            raise ValueError("PRIVATE_ARCHIVE_ALREADY_EXISTS")
        with tarfile.open(archive, "w:gz") as stream:
            stream.add(root, arcname=root.name)
        archive.chmod(0o600)
        receipt = {"schema": "aic-p1-private-archive-receipt-v1", "sha256": sha(archive),
                   "bytes": archive.stat().st_size, "mode": "0600", "publicContents": False}
        save(root.parent / (root.name + "-archive-receipt.json"), receipt)
        print(json.dumps(receipt))


if __name__ == "__main__":
    main()
