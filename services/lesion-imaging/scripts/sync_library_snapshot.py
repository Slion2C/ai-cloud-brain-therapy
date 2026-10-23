"""Synchronize a remote Corpus snapshot to the local retrieval index.

Only metadata, FAISS vectors and the revocation catalog are copied. ROI images
are deliberately removed from the local records; the application hydrates
returned matches from the remote evidence-library endpoint by evidence ID.
"""
import argparse
import json
import re
import shutil
import sqlite3
import subprocess
import tempfile
from pathlib import Path


SAFE_REMOTE_ROOT = re.compile(r"^/[A-Za-z0-9_./-]+$")
SAFE_SNAPSHOT = re.compile(r"^[A-Za-z0-9]+$")


def run(args, *, check=True):
    return subprocess.run(args, check=check, capture_output=True, text=True)


def remote_spec(source, remote_path):
    return f"{source}:{remote_path}"


def seed_catalog(path, records):
    with sqlite3.connect(path) as db:
        db.execute("CREATE TABLE IF NOT EXISTS evidence(id TEXT PRIMARY KEY, enabled INTEGER NOT NULL, payload TEXT NOT NULL)")
        for row in records:
            db.execute("INSERT OR IGNORE INTO evidence VALUES (?, 1, ?)",
                       (row["evidenceId"], json.dumps(row, sort_keys=True, ensure_ascii=False)))


def strip_catalog_images(path):
    with sqlite3.connect(path) as db:
        db.execute("CREATE TABLE IF NOT EXISTS evidence(id TEXT PRIMARY KEY, enabled INTEGER NOT NULL, payload TEXT NOT NULL)")
        rows = db.execute("SELECT id, payload FROM evidence").fetchall()
        for evidence_id, payload in rows:
            try:
                row = json.loads(payload)
            except json.JSONDecodeError:
                continue
            row.pop("roiImage", None)
            row["imageSource"] = "REMOTE_LIBRARY"
            db.execute("UPDATE evidence SET payload=? WHERE id=?",
                       (json.dumps(row, sort_keys=True, ensure_ascii=False), evidence_id))


def main():
    parser = argparse.ArgumentParser(description="同步远程影像库的本地检索快照")
    parser.add_argument("--source", required=True, help="SSH 主机，格式 user@host；不写密码")
    parser.add_argument("--port", type=int, default=22)
    parser.add_argument("--identity-file")
    parser.add_argument("--known-hosts")
    parser.add_argument("--remote-root", required=True, help="远程 Corpus 根目录，例如 /root/.../data/corpus")
    parser.add_argument("--local-root", required=True, help="本地 LESION_CORPUS_DIR")
    parser.add_argument("--copy-catalog", action="store_true", help="首次同步时复制远程撤销目录")
    args = parser.parse_args()
    if not SAFE_REMOTE_ROOT.fullmatch(args.remote_root.rstrip("/")):
        raise SystemExit("--remote-root 只能包含绝对 Linux 路径字符")
    if not re.fullmatch(r"[A-Za-z0-9_.@:-]+", args.source):
        raise SystemExit("--source 含有不安全字符")
    if not 1 <= args.port <= 65535:
        raise SystemExit("--port 无效")

    ssh_options = ["-p", str(args.port), "-o", "BatchMode=yes", "-o", "StrictHostKeyChecking=yes"]
    if args.identity_file:
        ssh_options += ["-i", str(Path(args.identity_file).resolve())]
    if args.known_hosts:
        known_hosts = str(Path(args.known_hosts).resolve())
        ssh_options += ["-o", f"UserKnownHostsFile={known_hosts}"]
    ssh_base = ["ssh", *ssh_options, args.source]
    scp_base = ["scp", "-P", str(args.port), "-o", "BatchMode=yes", "-o", "StrictHostKeyChecking=yes"]
    if args.identity_file:
        scp_base += ["-i", str(Path(args.identity_file).resolve())]
    if args.known_hosts:
        scp_base += ["-o", f"UserKnownHostsFile={str(Path(args.known_hosts).resolve())}"]

    remote_root = args.remote_root.rstrip("/")
    current = run([*ssh_base, "cat", f"{remote_root}/current"]).stdout.strip()
    if not SAFE_SNAPSHOT.fullmatch(current):
        raise SystemExit("远程 current 指针无效")

    local_root = Path(args.local_root).resolve()
    local_root.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="lesion-sync-", dir=str(local_root.parent)) as staging_name:
        staging = Path(staging_name)
        staged_snapshot = staging / current
        staged_snapshot.mkdir()
        run([*scp_base, remote_spec(args.source, f"{remote_root}/{current}/records.json"), str(staged_snapshot / "records.json")])
        run([*scp_base, remote_spec(args.source, f"{remote_root}/{current}/index.faiss"), str(staged_snapshot / "index.faiss")])
        baseline_source = run([*ssh_base, "test", "-f", f"{remote_root}/{current}/baseline.index.faiss"], check=False)
        if baseline_source.returncode == 0:
            run([*scp_base, remote_spec(args.source, f"{remote_root}/{current}/baseline.index.faiss"),
                 str(staged_snapshot / "baseline.index.faiss")])

        records_path = staged_snapshot / "records.json"
        payload = json.loads(records_path.read_text(encoding="utf-8"))
        records = payload.get("records")
        if not isinstance(records, list) or not records:
            raise SystemExit("远程 records.json 没有有效证据记录")
        for row in records:
            row.pop("roiImage", None)
            row["imageSource"] = "REMOTE_LIBRARY"
        payload["records"] = records
        payload["imageStorage"] = "REMOTE_LIBRARY"
        records_path.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

        destination = local_root / current
        if destination.exists():
            old_records = destination / "records.json"
            old_index = destination / "index.faiss"
            shutil.copy2(records_path, old_records)
            shutil.copy2(staged_snapshot / "index.faiss", old_index)
        else:
            shutil.copytree(staged_snapshot, destination)
        (local_root / "current.tmp").write_text(current, encoding="utf-8")
        os.replace(local_root / "current.tmp", local_root / "current")

    catalog = local_root / "catalog.sqlite"
    if args.copy_catalog and not catalog.exists():
        result = run([*scp_base, remote_spec(args.source, f"{remote_root}/catalog.sqlite"), str(catalog)], check=False)
        if result.returncode != 0:
            print("warning: 远程未提供 catalog.sqlite；将由本地 Corpus 初始化", flush=True)
    if catalog.exists():
        strip_catalog_images(catalog)
    seed_catalog(catalog, records)
    print(json.dumps({"snapshot": current, "localRoot": str(local_root),
                      "roiImages": "REMOTE_LIBRARY", "copiedCatalog": bool(args.copy_catalog)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
