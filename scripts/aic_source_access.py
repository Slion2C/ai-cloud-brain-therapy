#!/usr/bin/env python3
"""Fail-closed authorization and official-file checksum checks for AIC sources.

Registry declarations are checked entirely in memory. ``authorize_source``
does not inspect the filesystem. ``verify_source_files`` accesses source paths
only after authorization and a VERIFIED official-checksum declaration.

The attestation and manifest digests identify externally reviewed evidence;
this helper does not authenticate their provenance or parse an official raw
manifest. File verification compares only the declared official file hashes.
Reports contain aggregate counts and fixed reason codes, never caller paths,
source identifiers, hashes, file contents or exception messages. Passing these
checks does not establish clinical scoring eligibility.
"""
from __future__ import annotations

import hashlib
import os
import re
import stat
from datetime import datetime
from pathlib import Path

SCHEMA = "aic-source-access-v1"
_SHA256 = re.compile(r"[a-f0-9]{64}")
_TIMESTAMP = re.compile(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-](?:[01]\d|2[0-3]):[0-5]\d)")
_VERIFICATION_FIELDS = {
    "credentialingVerified": "CREDENTIALING_NOT_VERIFIED",
    "trainingVerified": "TRAINING_NOT_VERIFIED",
    "duaVerified": "DUA_NOT_VERIFIED",
}
_WINDOWS_RESERVED = {"CON", "PRN", "AUX", "NUL", *(f"COM{i}" for i in range(1, 10)), *(f"LPT{i}" for i in range(1, 10))}


def _is_sha256(value) -> bool:
    return isinstance(value, str) and _SHA256.fullmatch(value) is not None


def _is_timestamp(value) -> bool:
    if not isinstance(value, str) or _TIMESTAMP.fullmatch(value) is None:
        return False
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
        return parsed.tzinfo is not None and parsed.utcoffset() is not None
    except ValueError:
        return False


def _nonblank(value) -> bool:
    return isinstance(value, str) and bool(value.strip())


def _relative_parts(value) -> tuple[tuple[str, ...] | None, str | None]:
    """Lexical checks only; never resolve, stat or open a source path here."""
    if not isinstance(value, str) or not value.strip():
        return None, "INVALID_RELATIVE_PATH"
    path = value.replace("\\", "/")
    if path.startswith("/") or ":" in path:
        return None, "ABSOLUTE_PATH_REJECTED"
    parts = tuple(path.split("/"))
    if ".." in parts:
        return None, "PATH_ESCAPE_REJECTED"
    if any(not part or part == "." or part != part.strip() or part.endswith(".") for part in parts):
        return None, "INVALID_RELATIVE_PATH"
    if any(ord(char) < 32 or ord(char) == 127 or char in '<>"|?*' for char in path):
        return None, "INVALID_RELATIVE_PATH"
    if any(part.split(".")[0].upper() in _WINDOWS_RESERVED for part in parts):
        return None, "INVALID_RELATIVE_PATH"
    return parts, None


def _add(reasons: list[str], code: str) -> None:
    if code not in reasons:
        reasons.append(code)


def _source_problems(source: dict) -> list[str]:
    reasons: list[str] = []
    if not _nonblank(source.get("sourceId")):
        _add(reasons, "INVALID_SOURCE_ID")
    if not _nonblank(source.get("version")):
        _add(reasons, "INVALID_SOURCE_VERSION")
    access_status = source.get("accessStatus")
    if access_status not in ("VERIFIED", "PENDING"):
        _add(reasons, "INVALID_ACCESS_STATUS")
    for field in _VERIFICATION_FIELDS:
        value = source.get(field)
        if value is not None and not isinstance(value, bool):
            _add(reasons, "INVALID_VERIFICATION_FLAG")
        if access_status == "VERIFIED" and value is not True:
            _add(reasons, _VERIFICATION_FIELDS[field])
    timestamp = source.get("verifiedAt")
    if (timestamp is not None or access_status == "VERIFIED") and not _is_timestamp(timestamp):
        _add(reasons, "INVALID_VERIFIED_AT")
    attestation = source.get("attestationSha256")
    if (attestation is not None or access_status == "VERIFIED") and not _is_sha256(attestation):
        _add(reasons, "INVALID_ATTESTATION_SHA256")

    checksum = source.get("officialChecksum")
    if not isinstance(checksum, dict):
        _add(reasons, "INVALID_OFFICIAL_CHECKSUM")
        return reasons
    checksum_status = checksum.get("status")
    if checksum_status not in ("VERIFIED", "PENDING"):
        _add(reasons, "INVALID_OFFICIAL_CHECKSUM_STATUS")
    manifest_hash = checksum.get("manifestSha256")
    if (manifest_hash is not None or checksum_status == "VERIFIED") and not _is_sha256(manifest_hash):
        _add(reasons, "INVALID_MANIFEST_SHA256")
    files = checksum.get("files")
    if not isinstance(files, list):
        _add(reasons, "INVALID_OFFICIAL_FILES")
        return reasons
    if checksum_status == "VERIFIED" and not files:
        _add(reasons, "EMPTY_OFFICIAL_FILES")
    seen: set[tuple[str, ...]] = set()
    for row in files:
        if not isinstance(row, dict):
            _add(reasons, "INVALID_OFFICIAL_FILE_ROW")
            continue
        parts, code = _relative_parts(row.get("relativePath"))
        if code:
            _add(reasons, code)
        else:
            # Case-insensitive comparison also rejects aliases on Windows;
            # backslash and slash forms share the same normalized key.
            key = tuple(part.casefold() for part in parts)
            if key in seen:
                _add(reasons, "DUPLICATE_RELATIVE_PATH")
            seen.add(key)
        if not _is_sha256(row.get("sha256")):
            _add(reasons, "INVALID_FILE_SHA256")
    return reasons


def validate_source_access_registry(registry) -> dict:
    """Validate declarations without touching any dataset or evidence file.

    PENDING rows may carry missing/null unverified attestations. A VERIFIED
    access row requires every verification flag explicitly true, an aware ISO
    timestamp and a lowercase SHA-256 attestation. Official checksum readiness
    is independent of access permission, but VERIFIED checksums require a
    manifest digest and a nonempty, safe, unique file list.
    """
    reasons: list[str] = []
    if not isinstance(registry, dict) or registry.get("schema") != SCHEMA:
        _add(reasons, "INVALID_SOURCE_ACCESS_REGISTRY")
    sources = registry.get("sources") if isinstance(registry, dict) else None
    if not isinstance(sources, list) or not sources:
        _add(reasons, "INVALID_SOURCE_LIST")
        sources = []
    seen: set[tuple[str, str]] = set()
    for source in sources:
        if not isinstance(source, dict):
            _add(reasons, "INVALID_SOURCE_ROW")
            continue
        for code in _source_problems(source):
            _add(reasons, code)
        if _nonblank(source.get("sourceId")) and _nonblank(source.get("version")):
            key = (source["sourceId"].casefold(), source["version"].casefold())
            if key in seen:
                _add(reasons, "DUPLICATE_SOURCE_VERSION")
            seen.add(key)
    return {
        "schema": "aic-source-access-validation-v1",
        "valid": not reasons,
        "status": "VALID" if not reasons else "INVALID",
        "sourcesDeclared": len(sources),
        "reasons": reasons,
        "clinicalScorable": False,
    }


def authorize_source(registry, source_id: str, version: str) -> dict:
    """Authorize one declared source/version without any filesystem access."""
    validation = validate_source_access_registry(registry)
    reasons = list(validation["reasons"])
    source = None
    if not reasons:
        source = next((item for item in registry["sources"]
                       if item["sourceId"] == source_id and item["version"] == version), None)
        if source is None:
            _add(reasons, "SOURCE_VERSION_NOT_DECLARED")
        elif source["accessStatus"] != "VERIFIED":
            _add(reasons, "SOURCE_ACCESS_PENDING")
    return {
        "schema": "aic-source-authorization-v1",
        "authorized": not reasons,
        "status": "AUTHORIZED" if not reasons else "BLOCKED",
        "reasons": reasons,
        "clinicalScorable": False,
    }


def _is_link(info: os.stat_result) -> bool:
    reparse = getattr(stat, "FILE_ATTRIBUTE_REPARSE_POINT", 0x400)
    return stat.S_ISLNK(info.st_mode) or bool(getattr(info, "st_file_attributes", 0) & reparse)


def _path_info(path: Path) -> os.stat_result:
    """Reject symlinks and Windows junction/reparse points at every ancestor."""
    info = None
    for probe in reversed((path, *path.parents)):
        info = probe.lstat()
        if _is_link(info):
            raise _UnsafeSource("SYMLINK_REJECTED")
        if probe != path and not stat.S_ISDIR(info.st_mode):
            raise _UnsafeSource("NONREGULAR_SOURCE_PATH")
    return info


class _UnsafeSource(Exception):
    """Internal exception with a fixed code only, never an untrusted value."""


def _sha256_file(path: Path) -> str:
    before = _path_info(path)
    if not stat.S_ISREG(before.st_mode):
        raise _UnsafeSource("NONREGULAR_SOURCE_FILE")
    flags = os.O_RDONLY | getattr(os, "O_BINARY", 0) | getattr(os, "O_NOFOLLOW", 0) | getattr(os, "O_NONBLOCK", 0)
    descriptor = os.open(path, flags)
    try:
        opened = os.fstat(descriptor)
        after = _path_info(path)
        if not stat.S_ISREG(opened.st_mode) or _is_link(opened):
            raise _UnsafeSource("NONREGULAR_SOURCE_FILE")
        identities = {(info.st_dev, info.st_ino) for info in (before, opened, after)}
        if len(identities) != 1:
            raise _UnsafeSource("SOURCE_FILE_CHANGED")
        digest = hashlib.sha256()
        with os.fdopen(descriptor, "rb", closefd=False) as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(chunk)
        final = os.fstat(descriptor)
        if (opened.st_size, opened.st_mtime_ns, opened.st_ctime_ns) != (final.st_size, final.st_mtime_ns, final.st_ctime_ns):
            raise _UnsafeSource("SOURCE_FILE_CHANGED")
        return digest.hexdigest()
    finally:
        os.close(descriptor)


def verify_source_files(registry, source_id: str, version: str, source_root) -> dict:
    """Verify declared official hashes only after successful source authorization.

    Invalid registry declarations, PENDING authorization or checksums, and
    unknown versions return before constructing or inspecting a source path.
    All declared paths are checked for links/nonregular files before any file
    content is opened. No enumeration or reads outside the declared list occur.
    """
    authorization = authorize_source(registry, source_id, version)
    reasons = list(authorization["reasons"])
    result = {
        "schema": "aic-source-file-verification-v1",
        "authorized": authorization["authorized"],
        "verified": False,
        "status": "BLOCKED",
        "filesDeclared": 0,
        "filesVerified": 0,
        "reasons": reasons,
        "clinicalScorable": False,
    }
    if reasons:
        return result
    source = next(item for item in registry["sources"]
                  if item["sourceId"] == source_id and item["version"] == version)
    checksum = source["officialChecksum"]
    files = checksum["files"]
    result["filesDeclared"] = len(files)
    if checksum["status"] != "VERIFIED":
        _add(reasons, "OFFICIAL_CHECKSUM_PENDING")
        return result

    # First filesystem operation in the entire public call chain is below.
    try:
        root = Path(os.path.abspath(os.fspath(source_root)))
        root_info = _path_info(root)
        if not stat.S_ISDIR(root_info.st_mode):
            raise _UnsafeSource("INVALID_SOURCE_ROOT")
        paths = []
        for row in files:
            parts, _ = _relative_parts(row["relativePath"])
            path = root.joinpath(*parts)
            if not path.is_relative_to(root):
                raise _UnsafeSource("PATH_ESCAPE_REJECTED")
            info = _path_info(path)
            if not stat.S_ISREG(info.st_mode):
                raise _UnsafeSource("NONREGULAR_SOURCE_FILE")
            paths.append((path, row["sha256"]))
        for path, expected in paths:
            if _sha256_file(path) != expected:
                _add(reasons, "FILE_SHA256_MISMATCH")
            else:
                result["filesVerified"] += 1
    except _UnsafeSource as exc:
        _add(reasons, exc.args[0])
    except FileNotFoundError:
        _add(reasons, "SOURCE_FILE_MISSING")
    except (OSError, TypeError, ValueError):
        _add(reasons, "SOURCE_FILE_ACCESS_FAILED")
    result["verified"] = not reasons
    result["status"] = "VERIFIED" if not reasons else "FAILED"
    return result
