"""Technical audit and private migration of P1 research assets.

The audit is deliberately manifest driven.  File names alone never establish a
query protocol, model revision, or row mapping.
"""
from __future__ import annotations

import shutil
from collections import Counter
from pathlib import Path

from aic_p0.core import digest, file_sha, now, read, safe_id, verified, within, write
from .assets import numeric_asset

REQUIRED = (
    "original100_query_vectors",
    "structured_v4_query_channels",
    "fixed_physical_fov",
    "strict_image_fusion",
    "ct_dino_protocol",
)


def _manifest(root: Path, path: Path | None):
    path = path or root / "asset-manifest.json"
    if not path.exists():
        return {"schema": "aic-p1-asset-manifest-v1", "assets": []}, path
    value = read(path)
    if value.get("schema") != "aic-p1-asset-manifest-v1" or not isinstance(value.get("assets"), list):
        raise ValueError("ASSET_MANIFEST_INVALID")
    ids = [entry.get("id") for entry in value["assets"] if isinstance(entry, dict)]
    if len(ids) != len(value["assets"]) or len(set(ids)) != len(ids):
        raise ValueError("ASSET_MANIFEST_DUPLICATE_OR_INVALID_ENTRY")
    return value, path


def _rows(value, base: Path):
    mapping_path = value.get("rowMappingPath")
    if not mapping_path:
        raise ValueError("ASSET_ROW_MAPPING_REQUIRED")
    mapping = within(base, mapping_path)
    if file_sha(mapping) != value.get("rowMappingSha256"):
        raise ValueError("ASSET_ROW_MAPPING_HASH_MISMATCH")
    rows = read(mapping)
    if isinstance(rows, dict):
        rows = rows.get("rows")
    if not isinstance(rows, list):
        raise ValueError("ASSET_ROW_MAPPING_INVALID")
    return rows


def _query_row_signature(row):
    return (row.get("queryId") or row.get("caseId"), row.get("caseId"),
            row.get("subjectId") or row.get("patientRef"), row.get("partition"))


def _validate_rows(entry, rows, cohort):
    queries = cohort["queries"]
    expected = [_query_row_signature(q) for q in queries]
    actual = [_query_row_signature(row) for row in rows]
    if entry["kind"] in {"query_vectors", "query_channel", "fusion_query_features"}:
        if len(rows) != len(expected) or actual != expected:
            raise ValueError("ASSET_QUERY_ROW_MAPPING_MISMATCH")
        if any("sourceSha256" in row for row in rows) and any(
                row.get("sourceSha256") != query["sourceSha256"] for row, query in zip(rows, queries)):
            raise ValueError("ASSET_QUERY_SOURCE_MAPPING_MISMATCH")
        if len({row[2] for row in actual}) != len(actual):
            raise ValueError("ASSET_DUPLICATE_QUERY_PATIENT")
        if {row.get("partition") for row in rows} != {"development", "test"}:
            raise ValueError("ASSET_QUERY_PARTITION_MISSING")
    elif entry["kind"] in {"candidate_vectors", "candidate_channel"}:
        gallery = cohort["gallery"]
        expected_gallery = [(r.get("caseId"), r.get("caseId"), r.get("subjectId"), "gallery") for r in gallery]
        actual_gallery = [_query_row_signature(row) for row in rows]
        if len(rows) != len(expected_gallery) or actual_gallery != expected_gallery:
            raise ValueError("ASSET_GALLERY_ROW_MAPPING_MISMATCH")


def _ranking_export(path, entry, cohort):
    data = read(path)
    if data.get("schema") != "aic-p1-ranking-export-v1" or data.get("methodId") != entry.get("methodId"):
        raise ValueError("RANKING_EXPORT_BINDING_INVALID")
    rows = data.get("rows")
    if not isinstance(rows, list):
        raise ValueError("RANKING_EXPORT_ROWS_INVALID")
    expected = {q["queryId"]: q for q in cohort["queries"]}
    actual = {row.get("queryId"): row for row in rows if isinstance(row, dict)}
    if len(rows) != len(expected) or set(actual) != set(expected):
        raise ValueError("RANKING_EXPORT_QUERY_SET_MISMATCH")
    scope = data.get("scope", "fixed_pool")
    if scope not in {"fixed_pool", "full_gallery"} or entry.get("scope", scope) != scope:
        raise ValueError("RANKING_EXPORT_SCOPE_INVALID")
    for query_id, query in expected.items():
        candidates = query["pool"] if scope == "fixed_pool" else [r["caseId"] for r in cohort["gallery"]
                    if r["subjectId"] not in query["excludedSubjectIds"]
                    and r.get("authorized") is True and r.get("revoked") is False]
        ranking = actual[query_id].get("ranking")
        if not isinstance(ranking, list) or len(ranking) != len(candidates):
            raise ValueError("RANKING_EXPORT_LENGTH_MISMATCH")
        if len(set(ranking)) != len(ranking) or set(ranking) != set(candidates):
            raise ValueError("RANKING_EXPORT_CANDIDATE_SET_MISMATCH")
    return data


def _shape(entry, details):
    declared = entry.get("shape")
    if declared is None:
        raise ValueError("ASSET_SHAPE_REQUIRED")
    arrays = details.get("arrays", details)
    found = next(iter(arrays.values())) if isinstance(arrays, dict) and arrays and "shape" not in arrays else details
    actual = found.get("shape") if isinstance(found, dict) else None
    if actual != declared:
        raise ValueError("ASSET_SHAPE_MISMATCH")
    if entry["id"] == "original100_query_vectors" and actual != [100, 1024]:
        raise ValueError("ASSET_ORIGINAL100_DIMENSION_MISMATCH")
    if entry["kind"] in {"query_vectors", "query_channel", "fusion_query_features"} and actual[0] != 100:
        raise ValueError("ASSET_ORIGINAL100_ROW_COUNT_MISMATCH")


def _expected_revision(entry, run):
    model = entry.get("modelRevision")
    expected = run["versions"].get("models", {}).get("encoder")
    if model is None or expected is None:
        return True
    if isinstance(model, dict):
        return model == run["versions"]["models"]
    return model == expected


def audit_assets(assets, output, cohort, run=None, manifest=None, migrate_to=None):
    """Audit a private asset directory and optionally copy only verified files.

    ``output`` is an immutable audit receipt.  ``migrate_to`` is a new private
    run asset directory; no source file is ever modified.
    """
    assets = Path(assets).resolve()
    output = Path(output)
    cohort = read(cohort) if isinstance(cohort, (str, Path)) else cohort
    manifest_data, manifest_path = _manifest(assets, Path(manifest) if manifest else None)
    required = {str(x) for x in manifest_data.get("required", REQUIRED)}
    entries = {safe_id(str(e.get("id"))): e for e in manifest_data["assets"] if isinstance(e, dict) and e.get("id")}
    rows = []
    verified_assets = []
    blockers = []
    for asset_id in sorted(required | set(entries)):
        entry = entries.get(asset_id)
        if not entry:
            blockers.append({"assetId": asset_id, "reason": "ASSET_NOT_REGISTERED"})
            continue
        status = "BLOCKED"
        reason = None
        path = None
        try:
            path = within(assets, entry["path"])
            if not path.is_file():
                raise ValueError("ASSET_FILE_MISSING")
            actual_sha = file_sha(path)
            if actual_sha != entry.get("sha256"):
                raise ValueError("ASSET_HASH_MISMATCH")
            if not _expected_revision(entry, run) or entry.get("preprocessing") not in (None, run["versions"].get("preprocessing")):
                raise ValueError("ASSET_MODEL_OR_PREPROCESSING_MISMATCH")
            rows_for_asset = []
            if entry.get("kind") == "ranking_export":
                ranking_data = _ranking_export(path, entry, cohort)
            else:
                rows_for_asset = _rows(entry, assets)
                _validate_rows(entry, rows_for_asset, cohort)
            numeric_required = entry.get("kind") in {"query_vectors", "candidate_vectors", "query_channel", "candidate_channel", "fusion_query_features"}
            if numeric_required and entry.get("numeric") is not True:
                raise ValueError("ASSET_NUMERIC_ARRAY_REQUIRED")
            details = numeric_asset(path) if entry.get("numeric", True) else {}
            if entry.get("numeric", True):
                _shape(entry, details)
            protocol = entry.get("protocol", "original100")
            if asset_id == "ct_dino_protocol" and protocol == "original100":
                raise ValueError("CT_DINO_PROTOCOL_MUST_REMAIN_SEPARATE")
            if asset_id == "ct_dino_protocol":
                if not entry.get("historicalManifestSha256") or not entry.get("historicalUse"):
                    raise ValueError("CT_DINO_HISTORICAL_BINDING_REQUIRED")
                if len({row.get("caseId") for row in rows_for_asset}) != len(rows_for_asset):
                    raise ValueError("CT_DINO_DUPLICATE_CASE")
            status = "VERIFIED_TECHNICAL"
            verified_assets.append({"id": asset_id, "source": str(path), "relative": entry["path"],
                                    "sha256": actual_sha, "bytes": path.stat().st_size,
                                    "rowMappingSha256": entry.get("rowMappingSha256"),
                                    "protocol": protocol, "kind": entry["kind"],
                                    **({"scope": ranking_data.get("scope", "fixed_pool")} if entry["kind"] == "ranking_export" else {}),
                                    **({"rowMappingPath": entry["rowMappingPath"]} if entry.get("rowMappingPath") else {}),
                                    **({"methodId": entry["methodId"]} if entry.get("methodId") else {})})
        except (KeyError, OSError, ValueError, TypeError) as error:
            reason = str(error) or type(error).__name__
            blockers.append({"assetId": asset_id, "reason": reason})
        row = {"assetId": asset_id, "status": status, "path": entry.get("path") if entry else None,
               "reason": reason}
        rows.append(row)
    migration = {"schema": "aic-p1-asset-migration-v2", "assets": [],
                 "sourceManifestSha256": file_sha(manifest_path) if manifest_path.exists() else None,
                 "clinicalUse": False}
    if migrate_to:
        target_root = Path(migrate_to).resolve()
        target_root.mkdir(parents=True, exist_ok=True, mode=0o700)
        for item in verified_assets:
            source = Path(item["source"])
            target = within(target_root, item["relative"])
            target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
            if target.exists():
                if file_sha(target) != item["sha256"]:
                    raise ValueError("MIGRATED_ASSET_CONFLICT")
            else:
                shutil.copyfile(source, target)
                target.chmod(0o600)
            if file_sha(target) != item["sha256"]:
                raise ValueError("MIGRATION_COPY_HASH_MISMATCH")
            migration["assets"].append({**item, "asset": "verified/" + item["relative"]})
            if item.get("rowMappingPath"):
                mapping = within(assets, item["rowMappingPath"])
                copied = within(target_root, item["rowMappingPath"])
                copied.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
                if copied.exists() and file_sha(copied) != item["rowMappingSha256"]:
                    raise ValueError("MIGRATED_ROW_MAPPING_CONFLICT")
                shutil.copyfile(mapping, copied)
                copied.chmod(0o600)
                if file_sha(copied) != item["rowMappingSha256"]:
                    raise ValueError("MIGRATED_ROW_MAPPING_MISMATCH")
                migration["assets"].append({"asset": "verified/" + item["rowMappingPath"],
                                             "sha256": item["rowMappingSha256"], "kind": "row_mapping"})
        migration["assets"].sort(key=lambda x: x["asset"])
        write(target_root / "asset-migration.json", migration, immutable=True)
    receipt = {"schema": "aic-p1-asset-audit-v2", "createdAt": now(),
               "assetCount": len(rows), "verifiedCount": len(verified_assets),
               "blockedCount": len(blockers), "required": sorted(required), "assets": rows,
               "verifiedAssets": verified_assets, "blockers": blockers,
               "clinicalStatus": "UNSCORABLE", "independentValidation": False}
    write(output, receipt, immutable=True)
    return receipt

