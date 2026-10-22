"""Read-only, authenticated Azure/tunnel/GPU probes. No inference dispatch."""
from __future__ import annotations

import datetime as dt
import hashlib
import json
from pathlib import Path
import shlex
import subprocess

from aic_p1_remote import sha, state


HEALTH_SCRIPT = r'''
import json, os
from urllib.request import build_opener, ProxyHandler, HTTPRedirectHandler, Request
class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args): return None
result = {}
for name, port, key in (("gateway",8096,"LESION_SERVICE_TOKEN"),("gpu",int(os.environ.get("AIC_P1_SMOKE_GPU_PORT", "18097")),"LESION_GPU_TOKEN")):
    try:
        token = os.environ.get(key, "")
        if len(token) < 32: raise ValueError("TOKEN_MISSING")
        opener = build_opener(ProxyHandler({}), NoRedirect())
        req = Request("http://127.0.0.1:%d/health" % port, headers={"Authorization":"Bearer "+token})
        with opener.open(req, timeout=10) as response:
            body = json.load(response)
            fields = ("executionMode","runtimeAvailable","pipeline","runtimeEvidenceContract")
            if port == 18199:
                fields += ("encodeEnabled","weightsVerified","modelRevision","manifestSha256","activeAssets",
                           "modelFiles","runId","bindingSha256","researchIndexBinding","serviceToolSha256")
            result[name] = {"httpStatus":response.status, **{k:body.get(k) for k in fields}}
    except Exception:
        result[name] = {"httpStatus":None,"error":"AUTHENTICATED_HEALTH_UNAVAILABLE"}
print(json.dumps(result))
'''


GPU_SCRIPT = r'''
import datetime, hashlib, json, os
from pathlib import Path
def sha(path):
    value = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda:stream.read(1024*1024),b""): value.update(block)
    return value.hexdigest()
result = {"weightsVerified":False,"encodeEnabled":False,"modelFiles":0,"indexFiles":0,"activeAssets":{}}
services = []
for proc in Path("/proc").iterdir():
    if not proc.name.isdigit(): continue
    try:
        args = (proc/"cmdline").read_bytes().split(b"\0")
        if b"lesion.app:app" in args and b"8097" in args: services.append(proc)
    except OSError: pass
if len(services) == 1:
    env = dict(v.split(b"=",1) for v in (services[0]/"environ").read_bytes().split(b"\0") if b"=" in v)
    env = {k.decode():v.decode() for k,v in env.items()}
    configured = {k:env.get(k, "") for k in ("LESION_ALLOW_REMOTE_RETRIEVAL", "LESION_MODEL_MANIFEST",
                  "LESION_DATA_DIR", "LESION_CORPUS_DIR", "LESION_ENCODER_ADAPTER", "LESION_EXECUTION_MODE")}
    result["configurationSha256"] = hashlib.sha256(json.dumps(configured,sort_keys=True).encode()).hexdigest()
    result["processStartTicks"] = (services[0]/"stat").read_text().split(") ",1)[1].split()[19]
    result["encodeEnabled"] = env.get("LESION_ALLOW_REMOTE_RETRIEVAL", "false").lower() in {"1","true","yes","on"}
    manifest = Path(env.get("LESION_MODEL_MANIFEST","/root/autodl-tmp/cloudbrain-lesion/models/manifest.json"))
    if manifest.is_file():
        cfg = json.loads(manifest.read_text())["encoder"]
        result.update(manifestSha256=sha(manifest), modelRevision=cfg["revision"])
        assets = result["activeAssets"]
        assets[hashlib.sha256(str(manifest).encode()).hexdigest()] = sha(manifest)
        checks = []
        root = Path(cfg["directory"]).resolve()
        for relative, expected in cfg.get("sha256",{}).items():
            path = (root/relative).resolve()
            if not path.is_relative_to(root) or not path.is_file(): checks.append(False); continue
            actual = sha(path)
            checks.append(actual == expected)
            assets[hashlib.sha256(str(path).encode()).hexdigest()] = actual
            if path.suffix in {".pt",".pth",".safetensors"}: result["modelFiles"] += 1
        result["weightsVerified"] = bool(checks) and all(checks) and result["modelFiles"] > 0
    corpus = Path(env.get("LESION_CORPUS_DIR", env.get("LESION_DATA_DIR","/root/autodl-tmp/cloudbrain-lesion/data")+"/corpus"))
    if corpus.is_dir():
        for path in sorted(corpus.rglob("*")):
            if path.is_file() and path.suffix in {".json",".faiss",".npy",".npz"}:
                result["activeAssets"][hashlib.sha256(str(path).encode()).hexdigest()] = sha(path)
                if path.suffix != ".json": result["indexFiles"] += 1
result["createdAt"] = datetime.datetime.now(datetime.timezone.utc).isoformat()
print(json.dumps(result))
'''


def command_json(argv, *, source=None, timeout=90):
    result = subprocess.run(argv, input=source, text=True, capture_output=True, timeout=timeout)
    if result.returncode:
        raise ValueError("REMOTE_READ_ONLY_PROBE_FAILED")
    return json.loads(result.stdout)


def tunnel_options(text):
    parts = shlex.split(text)
    endpoint = "root@connect.bjb2.seetacloud.com"
    flags = [parts[i + 1] for i, p in enumerate(parts[:-1]) if p == "-o"]
    forwards = [parts[i + 1] for i, p in enumerate(parts[:-1]) if p == "-L"]
    ports = [parts[i + 1] for i, p in enumerate(parts[:-1]) if p == "-p"]
    if (endpoint not in parts or ports != ["44277"]
            or "StrictHostKeyChecking=yes" not in flags
            or any(v.lower() in {"stricthostkeychecking=no", "stricthostkeychecking=accept-new"} for v in flags)
            or "UserKnownHostsFile=/run/lesion-ssh/known_hosts" not in flags
            or "127.0.0.1:18097:127.0.0.1:8097" not in forwards):
        raise ValueError("GPU_SSH_ENDPOINT_OR_HOST_KEY_POLICY_MISMATCH")
    return ["-o", "BatchMode=yes", "-o", "StrictHostKeyChecking=yes", "-o",
            "UserKnownHostsFile=/run/lesion-ssh/known_hosts", "-o", "ConnectTimeout=10",
            "-i", "/tmp/lesion-key", "-p", "44277", endpoint]


def probe(root, run_root, adapter, research=False):
    run = json.loads((Path(run_root) / "run.json").read_text())
    current, _, text = state()
    before_path = Path(root) / "production-before.json"
    if not before_path.is_file():
        raise ValueError("PRODUCTION_BACKUP_REQUIRED")
    before = json.loads(before_path.read_text())
    for snapshot in (before, current):
        snapshot["services"]["cloudbrain-lesion-tunnel"].pop("status", None)
    if before != current:
        raise ValueError("PRODUCTION_STATE_CHANGED")
    # Inspect status separately after comparing configuration and assets.
    tunnel = command_json(["docker", "inspect", "cloudbrain-lesion-tunnel"])[0]
    options = tunnel_options(text)
    receipt = {"schema": "aic-p1-gpu-probe-v2", "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
               "runId": run["runId"], "bindingSha256": run["bindingSha256"], "adapterSha256": sha(adapter),
               "endpointSha256": hashlib.sha256(b"connect.bjb2.seetacloud.com:44277").hexdigest(),
               "endpointMatches": True, "hostIdentityVerified": False, "hostIdentityVerificationRelaxed": False,
               "tunnelStatus": tunnel["State"]["Status"],
               "status": "BLOCKED", "newModelCalls": 0, "clinicalStatus": "UNSCORABLE", "blockers": []}
    health_args = ["docker", "exec"]
    if research:
        health_args += ["-e", "AIC_P1_SMOKE_GPU_PORT=18199"]
    health = command_json([*health_args, "cloudbrain-lesion-gateway", "python", "-c", HEALTH_SCRIPT])
    receipt.update(health)
    try:
        runtime = command_json(["docker", "exec", "-i", "cloudbrain-lesion-tunnel", "ssh", *options,
                                "/root/miniconda3/envs/cloudbrain-lesion/bin/python -"], source=GPU_SCRIPT)
        receipt["hostIdentityVerified"] = True
        if research:
            receipt["productionGpu"] = runtime
            control = "/tmp/" + run["runId"] + ".sock"
            check = subprocess.run(["docker", "exec", "cloudbrain-lesion-tunnel", "ssh", "-S", control,
                                    "-O", "check", *options], capture_output=True, timeout=15)
            receipt["researchTunnelVerified"] = check.returncode == 0
        else:
            receipt["gpu"].update(runtime)
        receipt["gpu"]["preprocessing"] = health["gpu"].get("pipeline")
        if receipt["gpu"].get("encodeEnabled") is not True:
            receipt["blockers"].append("GPU_ENCODING_DISABLED")
        if health["gpu"].get("runtimeEvidenceContract") != "aic-p1-cuda-runtime-v1":
            receipt["blockers"].append("CUDA_SERVICE_ATTESTATION_NOT_AVAILABLE")
        # The private snapshot contains only hashed source paths and asset hashes.
        receipt["productionAssetCoverage"] = {
            "complete": runtime.get("weightsVerified") is True and runtime.get("modelFiles", 0) > 0
                        and runtime.get("indexFiles", 0) > 0 and bool(current["activeAssets"]),
            "modelFiles": runtime.get("modelFiles", 0), "indexFiles": runtime.get("indexFiles", 0)}
        if research:
            receipt["productionAssetCoverage"] = {
                "scope": "ENCODING_SMOKE", "complete": runtime.get("weightsVerified") is True
                          and receipt["gpu"].get("weightsVerified") is True,
                "modelFiles": runtime.get("modelFiles", 0), "indexFiles": 0}
    except (ValueError, OSError, subprocess.TimeoutExpired):
        receipt["blockers"].append("GPU_RUNTIME_OR_STRICT_SSH_UNAVAILABLE")
    data = command_json(["docker", "inspect", "cloudbrain-lesion-gateway"])[0]
    namespace = Path(f"/proc/{data['State']['Pid']}/ns/net")
    receipt["dispatchNetworkNamespaceSha256"] = hashlib.sha256(str(namespace.readlink()).encode()).hexdigest()
    from aic_p1.smoke_probe import validate_probe
    # Validate fields in the deployment network context; the dispatcher rechecks its own namespace.
    try:
        receipt["status"] = "READY_FOR_SMOKE"
        validate_probe(receipt, run, sha(adapter), check_dispatch=False)
        if receipt["blockers"]:
            receipt["status"] = "BLOCKED"
    except ValueError as error:
        receipt["status"] = "BLOCKED"
        receipt["blockers"].append(str(error))
    return receipt
