#!/usr/bin/env python3
"""VM-only setup and file runner. Never starts or replaces a business service."""
from __future__ import annotations

import argparse
import json
import os
import secrets
import signal
import shutil
import subprocess
import time
from pathlib import Path

from aic_p0.core import digest, file_sha, now, read, safe_id, write


def inspect(name):
    return json.loads(subprocess.check_output(["docker", "inspect", name]))[0]


def prepare(base, run_id, reuse=None):
    base = Path(base).resolve()
    if not str(base).startswith("/data/aic-p0/") or base.name != safe_id(run_id):
        raise ValueError("PRIVATE_VM_ROOT_REQUIRED")
    if (base / "isolation.json").exists():
        receipt = read(base / "isolation.json")
        if file_sha(base / "backup" / "database.sql") != receipt["databaseBackupSha256"]:
            raise ValueError("BACKUP_HASH_MISMATCH")
        return finish(base)
    base.mkdir(parents=True, mode=0o700, exist_ok=True)
    os.chmod(base, 0o700)
    if reuse:
        previous = Path(reuse).resolve()
        if not str(previous).startswith("/data/aic-p0/") or previous == base:
            raise ValueError("INVALID_ISOLATION_REUSE")
        receipt = read(previous / "isolation.json")
        if file_sha(previous / "backup" / "database.sql") != receipt["databaseBackupSha256"]:
            raise ValueError("BACKUP_HASH_MISMATCH")
        shutil.copytree(previous / "backup", base / "backup")
        for name in ("runtime.json", "isolation.json", "authorization.json"):
            shutil.copyfile(previous / name, base / name)
            os.chmod(base / name, 0o600)
        return finish(base)
    backup = base / "backup"
    backup.mkdir(mode=0o700)
    app = Path("/home/azureuser/cloudbrain-app")
    for name in ("deploy/docker-compose.yml", "deploy/docker-compose.lesion-vm.yml", "deploy/.env"):
        src = app / name
        if src.exists():
            target = backup / name.replace("/", "_")
            shutil.copyfile(src, target)
            os.chmod(target, 0o600)
    mysql = inspect("cloudbrain-mysql")
    env = dict(s.split("=", 1) for s in mysql["Config"]["Env"] if "=" in s)
    mysql_env = {**os.environ, "MYSQL_PWD": env["MYSQL_ROOT_PASSWORD"]}
    command = ["docker", "exec", "-e", "MYSQL_PWD", "cloudbrain-mysql", "mysql", "-uroot", "-N", "-B"]

    def sql(query, database=None):
        result = subprocess.run(command + ([database] if database else []) + ["-e", query],
                                env=mysql_env, capture_output=True, check=True)
        return result.stdout.decode()

    database = env["MYSQL_DATABASE"]
    snapshot = backup / "database.sql"
    with snapshot.open("xb") as stream:
        subprocess.run(["docker", "exec", "-e", "MYSQL_PWD", "cloudbrain-mysql", "mysqldump", "-uroot",
                        "--single-transaction", "--skip-lock-tables", "--no-tablespaces", "--set-gtid-purged=OFF", database],
                       env=mysql_env, stdout=stream, stderr=subprocess.DEVNULL, check=True)
    os.chmod(snapshot, 0o600)
    clone = "aic_eval_" + secrets.token_hex(6)
    user, password = "aic_eval_" + secrets.token_hex(4), secrets.token_hex(24)
    tables = ("ai_call_log", "ai_prompt_template", "ai_provider_config", "clinical_indicator_rule", "department",
              "disease_rule", "drug_interaction", "drug_knowledge", "rag_chunk", "rag_document", "rag_knowledge")
    sql(f"CREATE DATABASE `{clone}` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci")
    with snapshot.open("rb") as stream:
        subprocess.run(command[:2] + ["-i"] + command[2:] + [clone], env=mysql_env, stdin=stream,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True)
    sql(f"CREATE USER '{user}'@'%' IDENTIFIED BY '{password}'")
    for table in tables:
        sql(f"GRANT SELECT ON `{clone}`.`{table}` TO '{user}'@'%'")
    sql(f"GRANT INSERT ON `{clone}`.ai_call_log TO '{user}'@'%'")
    ai = inspect("cloudbrain-ai")
    ai_env = dict(s.split("=", 1) for s in ai["Config"]["Env"] if "=" in s)
    row = json.loads(sql("SELECT JSON_OBJECT('baseUrl',base_url,'apiKey',api_key,'model',model,'timeoutSeconds',timeout_seconds,'enabled',enabled) FROM ai_provider_config WHERE config_type='LLM'", clone))
    settings = {"baseUrl": row.get("baseUrl") or ai_env["LLM_BASE_URL"],
                "apiKey": row.get("apiKey") or ai_env["LLM_API_KEY"],
                "model": row.get("model") or ai_env["LLM_MODEL"],
                "timeoutSeconds": row.get("timeoutSeconds") or int(ai_env.get("LLM_TIMEOUT_SECONDS", "120"))}
    if not row.get("enabled") or not settings["apiKey"]:
        raise ValueError("REAL_MODEL_CONFIGURATION_UNAVAILABLE")
    settings["timeoutSeconds"] = min(120, settings["timeoutSeconds"])
    network = next(iter(mysql["NetworkSettings"]["Networks"]))
    runtime = {**settings, "jdbcUrl": f"jdbc:mysql://cloudbrain-mysql:3306/{clone}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
               "username": user, "password": password, "isolated": True,
               "network": network, "image": ai["Image"], "versionsSha256": "UNBOUND"}
    write(base / "runtime.json", runtime, immutable=True)
    knowledge = backup / "knowledge.sql"
    with knowledge.open("xb") as stream:
        subprocess.run(["docker", "exec", "-e", "MYSQL_PWD", "cloudbrain-mysql", "mysqldump", "-uroot",
                        "--single-transaction", "--skip-lock-tables", "--no-tablespaces", "--set-gtid-purged=OFF",
                        clone, *[t for t in tables if t not in {"ai_call_log", "ai_provider_config"}]],
                       env=mysql_env, stdout=stream, stderr=subprocess.DEVNULL, check=True)
    os.chmod(knowledge, 0o600)
    receipt = {"schema": "aic-p0-isolation-v1", "createdAt": now(), "cloneDatabase": clone,
               "migrationsDisabled": True, "schedulingDisabled": True, "noHttpListener": True,
               "accessRestricted": True, "backupVerified": snapshot.stat().st_size > 0,
               "databaseBackupSha256": file_sha(snapshot), "knowledgeSha256": file_sha(knowledge),
               "productionImageSha256": ai["Image"], "allowedReadTables": list(tables), "allowedWriteTables": ["ai_call_log"]}
    write(base / "isolation.json", receipt, immutable=True)
    return finish(base)


def finish(base):
    runtime = read(base / "runtime.json")
    receipt = read(base / "isolation.json")
    knowledge = base / "backup" / "knowledge.sql"
    frozen = Path("/data/aic-evidence/aic-public-20261010-v1")
    manifest = read(frozen / "manifest.json")
    for name, expected in manifest["sourceFileSha256"].items():
        if file_sha(name) != expected:
            raise ValueError("FROZEN_SOURCE_HASH_MISMATCH")
    provenance_path = Path("/data/aic-datasets/physionet/selected-provenance.json")
    provenance = read(provenance_path)
    for entry in provenance["files"]:
        if entry["path"].endswith("LICENSE.txt"):
            if file_sha(provenance_path.parent / entry["path"]) != entry["sha256"]:
                raise ValueError("LICENSE_HASH_MISMATCH")
    write(base / "authorization.json", {"status": "VERIFIED_PUBLIC_DEMO_LICENSE", "license": "ODbL-1.0",
          "scope": "Private offline educational engineering evaluation; preserve attribution and share-alike obligations",
          "provenanceSha256": file_sha(provenance_path), "sources": provenance["sources"]}, immutable=True)
    build = read(base / "build.json")
    versions = {"code": build["code"], "codeSource": build["sourceSha256"],
                "model": runtime["model"], "weights": "UNKNOWN", "trainingMembership": "UNKNOWN",
                "rules": "production-evidence-gate-v1", "knowledge": file_sha(knowledge),
                "tool": digest({str(p.relative_to(base / "tools")): file_sha(p) for p in sorted((base / "tools").rglob("*.py"))}), "runnerJar": file_sha(base / "runner.jar"),
                "retrievalProfile": "PRODUCTION_KEYWORD_FALLBACK"}
    domains = {d: {"path": str(frozen / "blind-workpackages" / f"{d}.json"),
                   "sha256": file_sha(frozen / "blind-workpackages" / f"{d}.json"),
                   "authorizationStatus": "VERIFIED", "authorizationEvidence": "authorization.json",
                   "authorizationEvidenceSha256": file_sha(base / "authorization.json")}
               for d in ("triage", "lab", "prescription")}
    write(base / "freeze-input.json", {"seed": 42, "versions": versions, "domains": domains,
          "isolationReceipt": "isolation.json", "isolationReceiptSha256": file_sha(base / "isolation.json")}, immutable=True)
    write(base / "runner-argv.json", ["python3", str(Path(__file__).resolve()), "run", "--base", str(base),
                                     "--input", "{input}", "--output", "{output}", "--telemetry", "{telemetry}"], immutable=True)
    return {"status": "ISOLATED_CLONE_READY", "model": runtime["model"], "backupSha256": receipt["databaseBackupSha256"]}


def run(base, input_path, output_path, telemetry):
    base = Path(base).resolve()
    runtime = read(base / "runtime.json")
    request = read(input_path)
    if not request.get("preflight"):
        return pooled_run(base, runtime, request, input_path, output_path, telemetry)
    run = read(base / "run" / "run.json")
    runtime["versionsSha256"] = run["versionsSha256"]
    config = Path(input_path).with_suffix(".runtime.json")
    write(config, runtime)
    for p in (input_path, output_path, telemetry):
        if not Path(p).resolve().is_relative_to(base):
            raise ValueError("RUNNER_PATH_OUTSIDE_PRIVATE_ROOT")
    write(telemetry, {"modelCallCount": 0, "unit": "HTTP_REQUEST_ATTEMPT"})
    container = "aic-eval-" + digest([str(input_path), request["cacheKey"]])[:24]
    cmd = ["docker", "run", "--name", container, "--rm", "--user", f"{os.getuid()}:{os.getgid()}",
           "--memory=512m", "--cpus=1", "--cap-drop=ALL", "--security-opt=no-new-privileges",
           "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=128m", "--network", runtime["network"],
           "-v", f"{base}:{base}:rw", "-e", f"AIC_RUNNER_CONFIG={config}", "--entrypoint", "java", runtime["image"],
           "-Xmx256m", "-Dloader.main=com.cloudbrain.evaluation.AicCandidateRunner", "-cp", str(base / "runner.jar"),
           "org.springframework.boot.loader.launch.PropertiesLauncher", input_path, output_path, telemetry]
    def stop(signum, frame):
        subprocess.run(["docker", "rm", "-f", container], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        raise SystemExit(124)
    signal.signal(signal.SIGTERM, stop)
    try:
        return subprocess.run(cmd, check=False).returncode
    finally:
        subprocess.run(["docker", "rm", "-f", container], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        config.unlink(missing_ok=True)


def worker_name(base, slot):
    return "aic-worker-" + digest(str(base))[:16] + "-" + str(slot)


def pooled_run(base, runtime, request, input_path, output_path, telemetry):
    for value in (input_path, output_path, telemetry):
        if not Path(value).resolve().is_relative_to(base):
            raise ValueError("RUNNER_PATH_OUTSIDE_PRIVATE_ROOT")
    selected = None
    for _ in range(300):
        for slot in (0, 1):
            directory = base / "workers" / str(slot)
            directory.mkdir(parents=True, exist_ok=True, mode=0o700)
            lease = directory / "lease"
            try:
                fd = os.open(lease, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
            except FileExistsError:
                continue
            os.write(fd, str(os.getpid()).encode())
            os.close(fd)
            selected = (slot, directory, lease)
            break
        if selected:
            break
        time.sleep(.1)
    if not selected:
        raise ValueError("WORKERS_BUSY")
    slot, directory, lease = selected
    container = worker_name(base, slot)

    def stop(signum, frame):
        subprocess.run(["docker", "rm", "-f", container], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        raise SystemExit(124)

    signal.signal(signal.SIGTERM, stop)
    try:
        write(telemetry, {"modelCallCount": 0, "unit": "HTTP_REQUEST_ATTEMPT"})
        probe = subprocess.run(["docker", "inspect", "--format", "{{.State.Running}}", container], capture_output=True, text=True)
        if probe.returncode != 0 or probe.stdout.strip() != "true":
            subprocess.run(["docker", "rm", "-f", container], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            for abandoned in directory.glob("*.job.json"):
                done_path = Path(str(abandoned) + ".done")
                if not done_path.exists():
                    write(done_path, {"status": "INTERRUPTED_NOT_REPLAYED"}, immutable=True)
            runtime["versionsSha256"] = request["binding"]["versionsSha256"]
            config = directory / "runtime.json"
            write(config, runtime)
            startup = directory / "startup.json"
            write(startup, {"binding": request["binding"], "domain": "triage", "input": {},
                            "maxModelCalls": 1, "worker": True, "cacheKey": "WORKER_STARTUP_NO_MODEL"})
            subprocess.run(["docker", "run", "-d", "--name", container, "--user", f"{os.getuid()}:{os.getgid()}",
                            "--label", "cloudbrain.aic.run=" + read(base / "run" / "run.json")["runId"],
                            "--memory=512m", "--cpus=1", "--cap-drop=ALL", "--security-opt=no-new-privileges",
                            "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=128m", "--network", runtime["network"],
                            "-v", f"{base}:{base}:rw", "-e", f"AIC_RUNNER_CONFIG={config}", "-e", f"AIC_PRIVATE_ROOT={base}",
                            "--entrypoint", "java", runtime["image"], "-Xmx256m", "-XX:TieredStopAtLevel=1",
                            "-Dloader.main=com.cloudbrain.evaluation.AicCandidateRunner", "-cp", str(base / "runner.jar"),
                            "org.springframework.boot.loader.launch.PropertiesLauncher", str(startup),
                            str(directory / "startup-output.json"), str(directory / "startup-transport.json")],
                           stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True)
        job = directory / (digest(str(input_path)) + ".job.json")
        write(job, {"input": str(input_path), "output": str(output_path), "telemetry": str(telemetry)}, immutable=True)
        done = Path(str(job) + ".done")
        deadline = time.monotonic() + 580
        while time.monotonic() < deadline:
            if done.exists():
                return 0 if read(done)["status"] == "COMPLETE" else 2
            time.sleep(.2)
        stop(None, None)
    finally:
        lease.unlink(missing_ok=True)


def stop_workers(base):
    base = Path(base).resolve()
    run_id = read(base / "run" / "run.json")["runId"]
    for slot in (0, 1):
        name = worker_name(base, slot)
        probe = subprocess.run(["docker", "inspect", name], capture_output=True)
        if probe.returncode == 0:
            info = json.loads(probe.stdout)[0]
            if info["Config"]["Labels"].get("cloudbrain.aic.run") != run_id:
                raise ValueError("WORKER_OWNERSHIP_MISMATCH")
            subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True)
    return {"status": "EVALUATION_WORKERS_STOPPED"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("prepare", "run", "stop-workers"))
    parser.add_argument("--base", required=True)
    parser.add_argument("--run-id")
    parser.add_argument("--reuse-base")
    parser.add_argument("--input")
    parser.add_argument("--output")
    parser.add_argument("--telemetry")
    a = parser.parse_args()
    try:
        if a.command == "prepare":
            print(json.dumps(prepare(a.base, a.run_id, a.reuse_base)))
        elif a.command == "run":
            return run(a.base, a.input, a.output, a.telemetry)
        else:
            print(json.dumps(stop_workers(a.base)))
    except Exception:
        print('{"status":"VM_OPERATION_FAILED_CHECK_PRIVATE_LOG"}')
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
