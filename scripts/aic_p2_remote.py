#!/usr/bin/env python3
"""Back up runtime configuration and archive a new P2 research directory."""
import argparse
import hashlib
import json
import os
import re
import shutil
import tarfile
from pathlib import Path

from aic_p1_remote import save, sha, state


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("command", choices=("backup", "verify-production", "archive"))
    p.add_argument("--root", type=Path, required=True)
    args = p.parse_args()
    root = args.root.resolve()
    if root.parent != Path("/data/aic-p2") or not re.fullmatch(r"aic-p2-[A-Za-z0-9_.-]+", root.name):
        raise ValueError("P2_REMOTE_PRIVATE_ROOT_REQUIRED")
    if args.command == "backup":
        if root.exists():
            raise ValueError("NEW_P2_PRIVATE_DIRECTORY_REQUIRED")
        before, files, _ = state()
        root.mkdir(mode=0o700, parents=True)
        if os.environ.get("SUDO_UID"):
            os.chown(root, int(os.environ["SUDO_UID"]), int(os.environ["SUDO_GID"]))
        for path in sorted(files):
            target = root / "backup" / (hashlib.sha256(str(path).encode()).hexdigest() + path.suffix)
            target.parent.mkdir(mode=0o700, exist_ok=True)
            shutil.copyfile(path, target)
            target.chmod(0o600)
            if sha(target) != sha(path):
                raise ValueError("P2_BACKUP_HASH_MISMATCH")
        save(root / "production-before.json", before)
        print(json.dumps({"status": "BACKED_UP", "configurationFiles": len(files), "databaseTouched": False}))
    elif args.command == "verify-production":
        current, _, _ = state()
        before = json.loads((root / "production-before.json").read_text())
        for value in (before, current):
            value["services"]["cloudbrain-lesion-tunnel"].pop("status", None)
        if current != before:
            raise ValueError("P2_PRODUCTION_STATE_CHANGED")
        receipt = {"schema": "aic-p2-production-verification-v1", "status": "UNCHANGED", "databaseTouched": False,
                   "configurationFilesVerified": len(current["configuration"]),
                   "gatewayImage": current["services"]["cloudbrain-lesion-gateway"]["image"]}
        save(root / "production-verification.json", receipt)
        print(json.dumps(receipt))
    else:
        archive = root.parent / (root.name + "-private.tar.gz")
        if archive.exists():
            raise ValueError("P2_ARCHIVE_ALREADY_EXISTS")
        with tarfile.open(archive, "w:gz") as stream:
            stream.add(root, arcname=root.name)
        archive.chmod(0o600)
        receipt = {"schema": "aic-p2-private-archive-v1", "sha256": sha(archive), "bytes": archive.stat().st_size,
                   "mode": "0600", "publicContents": False}
        save(root.parent / (root.name + "-archive-receipt.json"), receipt)
        print(json.dumps(receipt))


if __name__ == "__main__":
    main()
