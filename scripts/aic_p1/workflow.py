"""Frozen ranking replay, technical statistics and aggregate-only release."""
from __future__ import annotations

import random
import copy
import math
import os
import shutil
import subprocess
import time
from collections import Counter, defaultdict
from pathlib import Path

from aic_p0.core import digest, file_sha, now, read, safe_id, verified, within, write
from aic_p0.workflow import exclusive
from .assets import diameter, finite, inventory, original_protocol

KS = (1, 5, 10, 50)
SCOPES = ("full_gallery", "fixed_pool")


def _review_plan_binding(cohort):
    return digest({"scope": "fixed_pool", "pairs": [(q["queryId"], c) for q in cohort["queries"] for c in q["pool"]],
                   "requiredReviewers": 2, "minimumRepeatDays": 7, "delayedRepeatPairs": 30})


def methods():
    available = [("image", "image"), ("size", "size"), ("bge_shared", "bge"),
                 ("bge_source", "bge"), ("rrf_shared", "joint"), ("rrf_source", "joint")]
    result = [{"id": name, "algorithm": algorithm, "validControl": True,
               "configuration": {"rrfK": 60}, "sourceProxyCircularity": algorithm in {"bge", "joint"},
               "scopeBlockers": {"full_gallery": [] if name == "size" else ["FULL_GALLERY_QUERY_SCORES_NOT_CACHED"],
                                 "fixed_pool": []}} for name, algorithm in available]
    blocked = {"structured_v4": "FROZEN_QUERY_CHANNEL_RANKS_NOT_EXPORTED",
               "without_size": "STRUCTURED_V4_BASELINE_NOT_EXPORTED",
               "without_text": "STRUCTURED_V4_BASELINE_NOT_EXPORTED",
               "without_structured": "STRUCTURED_V4_BASELINE_NOT_EXPORTED",
               "fixed_physical_fov": "MATCHING_ORIGINAL_100_QUERY_VECTORS_MISSING",
               "strict_image_fusion": "MATCHING_QUERY_FEATURES_AND_MODEL_REVISION_MISSING",
               "full_proxy": "KNOWN_CIRCULAR_PROXY_INVALID_CONTROL"}
    for name, reason in blocked.items():
        result.append({"id": name, "algorithm": "registered_only", "validControl": name != "full_proxy",
                       "sourceProxyCircularity": name == "full_proxy", "configuration": {},
                       "scopeBlockers": {scope: [reason] for scope in SCOPES}})
    return result


def registered_methods(assets):
    registry = methods()
    stages = sorted({Path(a["path"]).parts[0] for a in assets
                     if Path(a["path"]).parts[0].startswith(("ct-rad-dino-", "research-ct-dino-"))
                     and Path(a["path"]).name == "training-report.json"})
    for stage in stages:
        report = next(a for a in assets if a["path"] == stage + "/training-report.json")
        registry.append({"id": safe_id(stage), "algorithm": "registered_only", "validControl": True,
                         "configuration": {"historicalParametersOnly": True, "historyReportSha256": report["sha256"],
                                           "modelRevision": report.get("modelRevision"),
                                           "historicalManifestSha256": report.get("historicalManifestSha256"),
                                           "frozenTrainingConfiguration": report.get("frozenModelConfiguration", {})},
                         "sourceProxyCircularity": False,
                         "scopeBlockers": {s: ["HISTORICAL_PROTOCOL_OR_ROW_MAPPING_MISMATCH",
                                               "MATCHING_ORIGINAL_100_QUERY_VECTORS_MISSING"] for s in SCOPES}})
    v4 = [a for a in assets if a.get("retrievalConfiguration")]
    configurations = {digest(a["retrievalConfiguration"]) for a in v4}
    if len(configurations) == 1:
        next(m for m in registry if m["id"] == "structured_v4")["configuration"] = {
            **v4[0]["retrievalConfiguration"], "configurationEvidenceSha256": sorted(a["sha256"] for a in v4)}
    for method_id, file_name in (("strict_image_fusion", "learned-fusion-strict-image.npz"), ("full_proxy", "learned-fusion.npz")):
        sources = [a for a in assets if Path(a["path"]).name == file_name]
        next(m for m in registry if m["id"] == method_id)["configuration"] = {
            "frozenAssetSha256": sorted({a["sha256"] for a in sources}), "parametersRetuned": False}
    return registry


def public_base(schema, run):
    return {"schema": schema, "runId": run["runId"], "bindingSha256": run["bindingSha256"],
            "technicalOnly": True, "evidenceClass": "HISTORICAL_EXPLORATORY_REEVALUATION",
            "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
            "independentValidation": False, "productionModified": False,
            "containsRawPatientData": False, "containsRawMedia": False,
            "containsVectors": False, "containsModelResponses": False}


def source_allowed(row):
    return (row.get("authorized") is True and row.get("revoked") is False
            and isinstance(row.get("sourceSha256"), str) and len(row["sourceSha256"]) == 64)


def validate_cohort(cohort):
    gallery, queries = cohort["gallery"], cohort["queries"]
    by_id = {r["caseId"]: r for r in gallery}
    if len(by_id) != len(gallery) or len({q["queryId"] for q in queries}) != len(queries):
        raise ValueError("DUPLICATE_CASE_OR_QUERY")
    query_patients = [q["subjectId"] for q in queries]
    if len(set(query_patients)) != len(query_patients):
        raise ValueError("DUPLICATE_QUERY_PATIENT")
    if set(query_patients) & {r["subjectId"] for r in gallery}:
        raise ValueError("GALLERY_PATIENT_LEAKAGE")
    split_subjects = defaultdict(set)
    for q in queries:
        split_subjects[q["partition"]].add(q["subjectId"])
        if q["partition"] not in ("development", "test") or q["historicalTestOrSelectionExposure"] is not True:
            raise ValueError("HISTORY_OR_PARTITION_INVALID")
        pool = q["pool"]
        if len(pool) != len(set(pool)) or not pool or not set(pool) <= set(by_id):
            raise ValueError("FIXED_POOL_INVALID")
        if q["subjectId"] not in q["excludedSubjectIds"]:
            raise ValueError("PATIENT_EXCLUSION_REQUIRED")
        if set(q["imageScores"]) != set(pool) or any(not finite(v) for v in q["imageScores"].values()):
            raise ValueError("IMAGE_SCORE_MAPPING_INVALID")
        if sorted(pool, key=lambda c: (-q["imageScores"][c], c)) != pool:
            raise ValueError("IMAGE_SCORE_ROW_MISALIGNMENT")
        for scenario in q["scenarios"].values():
            if not set(scenario["scores"]) <= set(pool) or any(not finite(v) for v in scenario["scores"].values()):
                raise ValueError("BGE_SCORE_MAPPING_INVALID")
        for row in [q, *[by_id[c] for c in pool]]:
            if not source_allowed(row):
                raise ValueError("UNAUTHORIZED_OR_REVOKED_SOURCE")
    if split_subjects["development"] & split_subjects["test"]:
        raise ValueError("CROSS_PARTITION_PATIENT")


def tool_versions():
    base = Path(__file__).resolve().parents[1]
    files = [*sorted((base / "aic_p1").glob("*.py")), base / "run_aic_p1.py",
             base / "aic_p0/core.py", base / "aic_p0/workflow.py", base / "aic_p1_gpu_adapter.py",
             base / "aic_p1_remote.py",
             base / "aic_p1_remote_evidence.py",
             base / "aic_p1_research_gpu.py", base / "aic_p1_research_smoke.py",
             base.parent / "services/lesion-imaging/lesion/evaluation.py",
             base.parent / "services/lesion-imaging/scripts/audit_lidc_ranking.py"]
    return {p.relative_to(base.parent).as_posix(): file_sha(p) for p in files}


def create_child_run(parent_root, root, assets, run_id, manifest=None, code_version="UNKNOWN"):
    """Create an immutable P1.1 child run from an existing P1 freeze.

    The parent is verified by its stored hashes but is allowed to have an older
    tool manifest.  This is required when a new evaluator is introduced after
    the parent run was frozen.
    """
    from .asset_audit import audit_assets

    parent_root, root, assets = Path(parent_root), Path(root), Path(assets)
    safe_id(run_id)
    if root.exists() and any(root.iterdir()):
        raise ValueError("P1_CHILD_ROOT_MUST_BE_NEW")
    root.mkdir(parents=True, exist_ok=True, mode=0o700)
    parent, cohort = load(parent_root, verify_tools=False)
    with exclusive(root):
        write(root / "cohort.json", cohort, immutable=True)
        inventory(assets, root / "inventory.json")
        inventory_data = read(root / "inventory.json")
        versions = {"models": parent["versions"]["models"],
                    "preprocessing": parent["versions"]["preprocessing"],
                    "codeRevision": code_version,
                    "tools": tool_versions(),
                    "inventorySha256": inventory_data["inventorySha256"],
                    "historicalFreezeSha256": parent["versions"].get("historicalFreezeSha256", "UNKNOWN")}
        provisional = {"schema": "aic-p1-run-v2", "runId": safe_id(run_id), "createdAt": now(),
                       "parentRunId": parent["runId"], "parentBindingSha256": parent["bindingSha256"],
                       "p0Binding": parent["p0Binding"], "cohortSha256": digest(cohort),
                       "gallerySha256": digest(cohort["gallery"]),
                       "candidatePoolSha256": digest([{"queryId": q["queryId"], "pool": q["pool"]}
                                                       for q in cohort["queries"]]),
                       "versions": versions, "methods": methods(), "seed": 42,
                       "bootstrapDraws": 2000, "executionMode": "VECTOR_CACHE_REPLAY",
                       "clinicalStatus": "UNSCORABLE", "modelSelectionAllowed": False,
                       "independentValidation": False}
        audit = audit_assets(assets, root / "asset-audit.json", cohort, run=provisional,
                             manifest=manifest, migrate_to=root / "assets" / "verified")
        migration = read(root / "assets" / "verified" / "asset-migration.json")
        write(root / "migration.json", {"schema": "aic-p1-migration-v2", "assets": migration["assets"],
                                         "sourceInventorySha256": inventory_data["inventorySha256"],
                                         "clinicalUse": False}, immutable=True)
        method_assets = {}
        for item in audit.get("verifiedAssets", []):
            if item.get("kind") == "ranking_export" and item.get("methodId"):
                method_assets[item["methodId"] + ":" + item.get("scope", "fixed_pool")] = {"asset": "verified/" + item["relative"],
                                                    "sha256": item["sha256"]}
        write(root / "method-assets.json", {"schema": "aic-p1-method-assets-v1", "assets": method_assets}, immutable=True)
        registry = copy.deepcopy(parent["methods"])
        for method in registry:
            inherited = method["configuration"].pop("rankingExportAssets", {})
            if method["configuration"].pop("rankingExportAsset", None):
                inherited["fixed_pool"] = True
            for scope in inherited:
                method["scopeBlockers"][scope] = ["PARENT_RANKING_EXPORT_REAUDIT_REQUIRED"]
            for scope in SCOPES:
                key = method["id"] + ":" + scope
                if key in method_assets and method["id"] != "full_proxy":
                    method["scopeBlockers"][scope] = []
                    method["configuration"].setdefault("rankingExportAssets", {})[scope] = method_assets[key]
        provisional["methods"] = registry
        provisional["methodAssetsSha256"] = file_sha(root / "method-assets.json")
        provisional["cohortFileSha256"] = file_sha(root / "cohort.json")
        provisional["migrationSha256"] = file_sha(root / "migration.json")
        provisional["assetAuditSha256"] = file_sha(root / "asset-audit.json")
        provisional["reviewBindingSha256"] = _review_plan_binding(cohort)
        provisional["bindingSha256"] = digest(provisional)
        write(root / "run.json", provisional, immutable=True)
    return public_base("aic-p1-child-freeze-receipt-v2", provisional)


def freeze(root, directory, manifest, historical_freeze, run_id, p0_root, inventory_path, code_version="UNKNOWN"):
    root = Path(root)
    root.mkdir(parents=True, exist_ok=True, mode=0o700)
    with exclusive(root):
        if (root / "run.json").exists():
            run, _ = load(root)
            if (run["runId"] != run_id or run["versions"]["historicalFreezeSha256"] != file_sha(historical_freeze)
                    or run["versions"]["inventorySha256"] != read(inventory_path)["inventorySha256"]):
                raise ValueError("RUN_ALREADY_EXISTS")
            return public_base("aic-p1-freeze-receipt-v1", run)
        old, diagnostics, gallery, records, paths = original_protocol(directory, manifest, historical_freeze)
        inventory_data = read(inventory_path)
        if digest(inventory_data["assets"]) != inventory_data["inventorySha256"]:
            raise ValueError("INVENTORY_TAMPERED")
        from aic_p0.core import load_run, binding
        p0, _ = load_run(p0_root)
        by_id = {r["caseId"]: r for r in records}

        def source(r):
            allowed = "CC" in str(r.get("license", "")) and "10.7937" in str(r.get("sourceDOI", ""))
            size, ref = diameter(r)
            return {"caseId": r["caseId"], "subjectId": r["subjectId"], "partition": r["partition"],
                    "authorized": allowed, "revoked": r.get("revoked", False),
                    "sourceSha256": digest(r), "evidenceId": r["evidenceId"],
                    "sizeMm": size, "sizeReferenceSha256": ref}

        queries = []
        for q in diagnostics["outcomes"]:
            r = by_id[q["queryCaseId"]]
            queries.append({**source(r), "queryId": q["queryCaseId"], "pool": q["imageOrder"],
                            "excludedSubjectIds": q["excludedSubjectIds"], "imageScores": q["imageScores"],
                            "scenarios": q["scenarios"], "descriptionAvailable": bool(q.get("attributeQuery")),
                            "sharedDescriptionAvailable": bool(q.get("sharedQuery")),
                            "historicalTestOrSelectionExposure": True})
        cohort = {"schema": "aic-p1-cohort-v1", "queries": queries,
                  "gallery": [source(by_id[r["caseId"]]) for r in gallery["records"]]}
        validate_cohort(cohort)
        versions = {"models": old["modelRevisions"], "preprocessing": old["pipeline"], "codeRevision": code_version,
                    "tools": tool_versions(), "inventorySha256": inventory_data["inventorySha256"],
                    "historicalFreezeSha256": file_sha(historical_freeze)}
        registry = registered_methods(inventory_data["assets"])
        run = {"schema": "aic-p1-run-v1", "runId": safe_id(run_id), "createdAt": now(),
               "p0Binding": binding(p0), "cohortSha256": digest(cohort),
               "gallerySha256": digest(cohort["gallery"]), "candidatePoolSha256": digest([
                   {"queryId": q["queryId"], "pool": q["pool"]} for q in queries]),
               "versions": versions, "methods": registry, "seed": 42, "bootstrapDraws": 2000,
               "executionMode": "VECTOR_CACHE_REPLAY", "clinicalStatus": "UNSCORABLE",
               "modelSelectionAllowed": False, "independentValidation": False}
        write(root / "cohort.json", cohort, immutable=True)
        for name, path in paths.items():
            target = root / "assets" / (name + path.suffix)
            target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
            shutil.copyfile(path, target)
            target.chmod(0o600)
            if file_sha(target) != file_sha(path):
                raise ValueError("MIGRATION_COPY_HASH_MISMATCH")
        receipts = [{"asset": p.name, "sha256": file_sha(p), "bytes": p.stat().st_size}
                    for p in sorted((root / "assets").iterdir())]
        write(root / "migration.json", {"schema": "aic-p1-migration-v1", "assets": receipts,
              "sourceInventorySha256": inventory_data["inventorySha256"], "clinicalUse": False}, immutable=True)
        write(root / "inventory.json", inventory_data, immutable=True)
        run["migrationSha256"] = file_sha(root / "migration.json")
        run["bindingSha256"] = digest(run)
        write(root / "run.json", run, immutable=True)
    return public_base("aic-p1-freeze-receipt-v1", run)


def load(root, verify_tools=True):
    root = Path(root)
    run, cohort = read(root / "run.json"), read(root / "cohort.json")
    expected = run["bindingSha256"]
    if digest({k: v for k, v in run.items() if k != "bindingSha256"}) != expected:
        raise ValueError("RUN_TAMPERED")
    if (digest(cohort) != run["cohortSha256"] or digest(cohort["gallery"]) != run["gallerySha256"]
            or digest([{"queryId": q["queryId"], "pool": q["pool"]} for q in cohort["queries"]]) != run["candidatePoolSha256"]):
        raise ValueError("COHORT_OR_POOL_TAMPERED")
    if verify_tools and tool_versions() != run["versions"]["tools"]:
        raise ValueError("TOOL_VERSION_CHANGED_NEW_RUN_REQUIRED")
    migration = verified(root / "migration.json", run["migrationSha256"])
    inventory_data = read(root / "inventory.json")
    if digest(inventory_data["assets"]) != run["versions"]["inventorySha256"]:
        raise ValueError("INVENTORY_TAMPERED")
    for item in migration["assets"]:
        if file_sha(within(root / "assets", item["asset"])) != item["sha256"]:
            raise ValueError("MIGRATED_ASSET_TAMPERED")
    validate_cohort(cohort)
    if run.get("schema") == "aic-p1-run-v2":
        if run.get("parentRunId") is None or run.get("parentBindingSha256") is None:
            raise ValueError("P1_CHILD_PARENT_BINDING_MISSING")
        audit = verified(root / "asset-audit.json", run["assetAuditSha256"])
        if audit.get("clinicalStatus") != "UNSCORABLE":
            raise ValueError("P1_ASSET_AUDIT_STATUS_INVALID")
        if run.get("reviewBindingSha256") != _review_plan_binding(cohort):
            raise ValueError("P1_REVIEW_PLAN_BINDING_MISMATCH")
        if run.get("methodAssetsSha256") != file_sha(root / "method-assets.json"):
            raise ValueError("P1_METHOD_ASSETS_BINDING_MISMATCH")
    return run, cohort


def preflight(root):
    run, cohort = load(root)
    return {**public_base("aic-p1-preflight-v1", run), "queries": len(cohort["queries"]),
            "galleryRows": len(cohort["gallery"]), "methods": len(run["methods"]),
            "status": "HISTORICAL_CACHE_VERIFIED", "newModelCalls": 0,
            "clinicalBlockers": ["HUMAN_RELEVANCE_REVIEW_PENDING", "INDEPENDENT_PATIENTS_UNAVAILABLE",
                                 "TRAINING_MEMBERSHIP_UNKNOWN"]}


def rank_query(query, gallery, method, scope):
    name, algorithm = method["id"], method["algorithm"]
    blockers = method["scopeBlockers"][scope]
    if blockers:
        return [], blockers
    candidates = query["pool"] if scope == "fixed_pool" else list(gallery)
    if not source_allowed(query):
        return [], ["QUERY_SOURCE_WITHDRAWN_OR_UNAUTHORIZED"]
    if any(not source_allowed(gallery[c]) or gallery[c]["subjectId"] in query["excludedSubjectIds"] for c in candidates):
        return [], ["GALLERY_SOURCE_WITHDRAWN_OR_PATIENT_EXCLUDED"]
    if algorithm == "size":
        if query.get("sizeMm") is None or not query.get("sizeReferenceSha256") or any(
                gallery[c].get("sizeMm") is None or not gallery[c].get("sizeReferenceSha256") for c in candidates):
            return [], ["MEASURED_DIAMETER_CHANNEL_UNAVAILABLE"]
        # Shared offline ordering API requires an image field even for the size baseline;
        # sizeDistance below is the only sorting input, and no image score is reported.
        from lesion.evaluation import _ordered
        rows = [{"caseId": c, "similarity": 0.0, "sizeDistance": abs(gallery[c]["sizeMm"] - query["sizeMm"])} for c in candidates]
        return [r["caseId"] for r in _ordered(rows, "size")], []
    scenario = "shared_query" if name.endswith("shared") else "source_attribute_query"
    description = query["sharedDescriptionAvailable"] if scenario == "shared_query" else query["descriptionAvailable"]
    scores = query["scenarios"].get(scenario, {}).get("scores", {})
    if algorithm in {"bge", "joint"} and (not description or set(scores) != set(candidates)):
        return [], ["TEXT_OR_BGE_SCORE_CHANNEL_UNAVAILABLE"]
    from lesion.evaluation import _ordered
    rows = [{"caseId": c, "similarity": query["imageScores"][c],
             **({"rerankScore": scores[c]} if algorithm in {"bge", "joint"} else {})} for c in candidates]
    order = [r["caseId"] for r in _ordered(rows, algorithm, method["configuration"]["rrfK"])]
    if len(order) != len(candidates) or set(order) != set(candidates):
        raise ValueError("METHOD_CHANGED_CANDIDATE_SET")
    return order, []


def _verified_ranking_export(root, method, query, scope="fixed_pool", gallery=None):
    path = Path(root) / "method-assets.json"
    config = method.get("configuration", {})
    meta = config.get("rankingExportAssets", {}).get(scope)
    if meta is None and scope == "fixed_pool":
        meta = config.get("rankingExportAsset")
    if not path.exists() or meta is None:
        return None
    asset = within(Path(root) / "assets", meta["asset"])
    if file_sha(asset) != meta["sha256"]:
        raise ValueError("RANKING_EXPORT_ASSET_TAMPERED")
    data = read(asset)
    if data.get("scope", "fixed_pool") != scope or data.get("methodId") != method["id"]:
        raise ValueError("RANKING_EXPORT_SCOPE_INVALID")
    row = next((r for r in data.get("rows", []) if r.get("queryId") == query["queryId"]), None)
    candidates = query["pool"] if scope == "fixed_pool" else [key for key, r in gallery.items()
                  if r["subjectId"] not in query["excludedSubjectIds"] and source_allowed(r)]
    if not row or set(row.get("ranking", [])) != set(candidates) or len(row.get("ranking", [])) != len(candidates):
        raise ValueError("RANKING_EXPORT_CANDIDATE_SET_MISMATCH")
    return row["ranking"]


def replay(root):
    root = Path(root)
    with exclusive(root):
        run, cohort = load(root)
        gallery = {r["caseId"]: r for r in cohort["gallery"]}
        resumed = generated = 0
        for scope in SCOPES:
            for method in run["methods"]:
                for query in cohort["queries"]:
                    key = digest([run["bindingSha256"], scope, method, query])
                    path = root / "rankings" / scope / method["id"] / (safe_id(query["queryId"]) + ".json")
                    if path.exists():
                        old = read(path)
                        if old.get("cacheKey") != key or digest(old["result"]) != old["resultSha256"]:
                            raise ValueError("REPLAY_CACHE_TAMPERED")
                        resumed += 1
                        continue
                    started = time.perf_counter()
                    exported = _verified_ranking_export(root, method, query, scope, gallery)
                    order, reasons = (exported, []) if exported is not None else rank_query(query, gallery, method, scope)
                    result = {"schema": "aic-p1-method-result-v1", "runId": run["runId"],
                              "bindingSha256": run["bindingSha256"], "scope": scope, "method": method["id"],
                              "queryId": query["queryId"], "subjectId": query["subjectId"],
                              "partition": query["partition"], "ranking": order,
                              "candidateSetSha256": digest(sorted(query["pool"] if scope == "fixed_pool" else gallery)),
                              "status": "BLOCKED" if reasons else "REPLAYED", "blockers": reasons,
                              "executionMode": "VECTOR_CACHE_REPLAY", "newModelCalls": 0,
                              "newInferenceSeconds": None, "replaySeconds": time.perf_counter() - started}
                    write(path, {"cacheKey": key, "result": result, "resultSha256": digest(result)}, immutable=True)
                    generated += 1
        return {**public_base("aic-p1-replay-receipt-v1", run), "generated": generated,
                "cacheHits": resumed, "newModelCalls": 0}


def paired_bootstrap(pairs):
    """Patient-level paired resampling; no missing outcomes converted to zeros."""
    if not pairs:
        return None
    grouped = defaultdict(list)
    for subject, difference in pairs:
        if not finite(difference):
            raise ValueError("INVALID_PAIRED_OBSERVATION")
        grouped[subject].append(difference)
    if len(grouped) < 2:
        return None
    values = [sum(v) / len(v) for _, v in sorted(grouped.items())]
    rng = random.Random(42)
    samples = sorted(sum(values[rng.randrange(len(values))] for _ in values) / len(values) for _ in range(2000))
    lower, upper = samples[int(.025 * 1999)], samples[int(.975 * 1999)]
    return {"meanDifference": sum(values) / len(values), "lower": lower, "upper": upper,
            "patients": len(values), "seed": 42, "draws": 2000,
            "positiveRankChangeEstablished": lower > 0,
            "improvementProven": False, "interpretation": "IMPROVEMENT_NOT_PROVEN",
            "meaning": "RANK_CHANGE_IS_DESCRIPTIVE_NOT_RELEVANCE_IMPROVEMENT"}


def _result(root, run, q, method, scope, gallery):
    artifact = read(Path(root) / "rankings" / scope / method["id"] / (safe_id(q["queryId"]) + ".json"))
    row = artifact["result"]
    if (artifact["cacheKey"] != digest([run["bindingSha256"], scope, method, q])
            or digest(row) != artifact["resultSha256"] or row["bindingSha256"] != run["bindingSha256"]):
        raise ValueError("RESULT_TAMPERED_OR_CROSS_RUN")
    expected = q["pool"] if scope == "fixed_pool" else [r["caseId"] for r in gallery]
    if row["candidateSetSha256"] != digest(sorted(expected)):
        raise ValueError("RESULT_CANDIDATE_SET_MISMATCH")
    if row["status"] == "REPLAYED" and (len(row["ranking"]) != len(expected) or set(row["ranking"]) != set(expected)):
        raise ValueError("RESULT_RANKING_INCOMPLETE")
    return row


def _p1_review_state(root, run, cohort):
    """Return aggregate P1 review state without exposing private labels."""
    from . import review as p1_review
    path = Path(root) / "reviews" / "p1-status.json"
    if path.exists():
        state = read(path)
        if state.get("bindingSha256") != run["bindingSha256"]:
            raise ValueError("P1_REVIEW_STATUS_BINDING_MISMATCH")
        return state
    expected = len([(q, c) for q in cohort["queries"] for c in q["pool"]])
    return {"schema": "aic-p1-review-status-v1", "runId": run["runId"],
            "bindingSha256": run["bindingSha256"], "scope": "fixed_pool",
            "requiredPairs": expected, "completedPairs": 0, "pendingPairs": expected,
            "disputedPairs": 0, "adjudicatedPairs": 0, "status": "PENDING",
            "labelsSha256": digest({}), "clinicalStatus": "UNSCORABLE",
            "repeat": {"required": 30, "minimumDays": 7, "status": "PENDING"}}


def _relevance_metrics(ranking, labels):
    relevance = [int(labels.get(candidate, 0)) for candidate in ranking]
    metrics = {}
    for k in KS:
        top = relevance[:k]
        relevant_total = sum(value >= 1 for value in relevance)
        metrics[f"recall@{k}"] = (sum(value >= 1 for value in top) / relevant_total) if relevant_total else 0.0
        dcg = sum((2 ** value - 1) / math.log2(index + 2) for index, value in enumerate(top))
        ideal = sorted(relevance, reverse=True)[:k]
        idcg = sum((2 ** value - 1) / math.log2(index + 2) for index, value in enumerate(ideal))
        metrics[f"nDCG@{k}"] = dcg / idcg if idcg else 0.0
    first = next((index + 1 for index, value in enumerate(relevance) if value >= 1), None)
    metrics["mrr"] = 1.0 / first if first else 0.0
    relevant_total = sum(value >= 1 for value in relevance)
    running = hits = 0
    for index, value in enumerate(relevance, 1):
        if value >= 1:
            hits += 1
            running += hits / index
    metrics["map"] = running / relevant_total if relevant_total else 0.0
    return metrics


def _review_metrics(root, run, cohort, method_rows):
    from . import review as p1_review
    labels = p1_review.labels(root)
    if labels is None:
        return None
    values = []
    by_query = {q["queryId"]: q for q in cohort["queries"]}
    for query_id, row in method_rows.items():
        q = by_query[query_id]
        query_labels = {candidate: labels[f"{query_id}\t{candidate}"] for candidate in q["pool"]}
        values.append(_relevance_metrics(row["ranking"], query_labels))
    if len(values) != len(cohort["queries"]):
        return None
    return {key: sum(value[key] for value in values) / len(values) for key in values[0]}


def review_coverage(root, run, cohort, p0_root=None):
    linked = 0
    reasons = ["HUMAN_RELEVANCE_REVIEW_PENDING"]
    expected = {(q["queryId"], c) for q in cohort["queries"] for c in q["pool"]}
    if p0_root:
        from aic_p0.core import load_run, binding
        p0, _ = load_run(p0_root)
        if binding(p0) != run["p0Binding"]:
            raise ValueError("P0_PARENT_BINDING_MISMATCH")
        path = Path(p0_root) / "reviews/imaging-tasks.json"
        if path.exists():
            data = read(path)
            if data["binding"] != run["p0Binding"]:
                raise ValueError("P0_REVIEW_VERSION_MISMATCH")
            # P0 pairs are patient-patient preview pairs, not original query/gallery lesion references.
            # Only explicit version-bound case references can establish ranking coverage.
            for task in data["tasks"]:
                source = task.get("source", {})
                ref = (source.get("queryCaseId"), source.get("candidateCaseId"))
                if ref in expected and source.get("p1BindingSha256") == run["bindingSha256"]:
                    linked += 1
            reasons.append("P0_PAIR_REFERENCES_DO_NOT_ESTABLISH_RANKING_COVERAGE")
    p1_state = _p1_review_state(root, run, cohort)
    private = {"schema": "aic-p1-review-gap-v1", "runId": run["runId"], "bindingSha256": run["bindingSha256"],
               "pendingPairs": [{"queryCaseId": q, "candidateCaseId": c, "relevance": None,
                                  "status": "PENDING_HUMAN_REVIEW"} for q, c in sorted(expected)],
               "referenceBindingRequired": True}
    write(Path(root) / "review-coverage-private.json", private)
    return {"poolPairsRequired": len(expected), "linkedP0Pairs": linked,
            "adjudicatedPairs": p1_state.get("adjudicatedPairs", 0),
            "completedPairs": p1_state.get("completedPairs", 0),
            "pendingPairs": p1_state.get("pendingPairs", len(expected)),
            "disputedPairs": p1_state.get("disputedPairs", 0),
            "status": p1_state.get("status", "PENDING"),
            "fullGalleryPairsRequired": len(cohort["queries"]) * len(cohort["gallery"]),
            "poolCoverageComplete": p1_state.get("status") == "COMPLETE", "galleryCoverageComplete": False,
            "methodCoverage": [{"method": method["id"], "scope": scope,
                                "requiredPairs": len(expected) if scope == "fixed_pool" else len(cohort["queries"]) * len(cohort["gallery"]),
                                "adjudicatedPairs": p1_state.get("adjudicatedPairs", 0) if scope == "fixed_pool" else 0,
                                "coverageComplete": p1_state.get("status") == "COMPLETE" if scope == "fixed_pool" else False,
                                "status": "RANKING_BLOCKED" if method["scopeBlockers"][scope] else
                                         ("REVIEW_COMPLETE" if scope == "fixed_pool" and p1_state.get("status") == "COMPLETE" else "REVIEW_COVERAGE_PENDING")}
                               for method in run["methods"] for scope in SCOPES],
            "p0PairPlan": 300, "p0DelayedRepeatPlan": 30, "minimumRepeatDays": 7,
            "reasons": reasons, "clinicalMetrics": None}


def evaluate(root, p0_root=None):
    root = Path(root)
    run, cohort = load(root)
    summary = []
    gallery_count = len(cohort["gallery"])
    for scope in SCOPES:
        for method in run["methods"]:
            for partition in ("development", "test"):
                queries = [q for q in cohort["queries"] if q["partition"] == partition]
                rows = [_result(root, run, q, method, scope, cohort["gallery"]) for q in queries]
                ok = [(q, r) for q, r in zip(queries, rows) if r["status"] == "REPLAYED"]
                comparisons = []
                shifts = []
                for q, r in ok:
                    if scope != "fixed_pool":
                        continue
                    base = q["pool"]
                    ranks = {c: n for n, c in enumerate(base)}
                    shift = sum(abs(n - ranks[c]) for n, c in enumerate(r["ranking"])) / len(base)
                    shifts.append((q["subjectId"], shift))
                    comparisons.append({"top1Changed": float(base[0] != r["ranking"][0]),
                                        **{f"top{k}Overlap": len(set(base[:k]) & set(r["ranking"][:k])) / min(k, len(base)) for k in KS}})
                failures = Counter(reason for r in rows for reason in r["blockers"])
                technical_metrics = None
                if scope == "fixed_pool" and all(r["status"] == "REPLAYED" for r in rows):
                    from . import review as p1_review
                    labels = p1_review.labels(root)
                    if labels is not None:
                        metric_rows = []
                        for q, r in ok:
                            query_labels = {candidate: labels[f"{q['queryId']}\t{candidate}"] for candidate in q["pool"]}
                            metric_rows.append(_relevance_metrics(r["ranking"], query_labels))
                        if metric_rows:
                            technical_metrics = {key: sum(value[key] for value in metric_rows) / len(metric_rows)
                                                 for key in metric_rows[0]}
                summary.append({"scope": scope, "method": method["id"], "partition": partition,
                                "validControl": method["validControl"], "sourceProxyCircularity": method["sourceProxyCircularity"],
                                "queryDenominator": len(queries), "replayedQueries": len(ok),
                                "blockedQueries": len(rows) - len(ok), "channelAvailability": len(ok) / len(rows),
                                "candidateDenominatorPerQuery": gallery_count if scope == "full_gallery" else len(queries[0]["pool"]),
                                "failures": dict(failures), "newModelCalls": 0, "newInferenceSeconds": None,
                                "replaySeconds": sum(r["replaySeconds"] for r in rows),
                                "rankComparisonToBaseline": {key: sum(v[key] for v in comparisons) / len(comparisons)
                                                             for key in comparisons[0]} if comparisons else None,
                                "meanAbsoluteRankShift": sum(v for _, v in shifts) / len(shifts) if shifts else None,
                                "rankShiftPairedBootstrap": paired_bootstrap(shifts),
                                "clinicalMetrics": None, "technicalMetrics": technical_metrics,
                                "technicalMetricStatus": "HUMAN_REVIEWED_ADJUDICATED" if technical_metrics is not None else "REVIEW_INCOMPLETE_OR_RANKING_BLOCKED"})
    inventory_data = read(root / "inventory.json")
    report = {**public_base("aic-p1-report-v1", run), "queryCount": len(cohort["queries"]),
              "galleryRows": gallery_count, "galleryPatients": len({r["subjectId"] for r in cohort["gallery"]}),
              "methodCount": len(run["methods"]), "results": summary,
              "assets": {"inventoried": inventory_data["assetCount"],
                         "numericAssets": sum(a["kind"] == "NUMERIC" for a in inventory_data["assets"]),
                         "validationBlocked": sum(a.get("status") == "BLOCKED" for a in inventory_data["assets"]),
                         "historicalProtocolsMerged": False,
                         "migrationReceiptSha256": file_sha(root / "migration.json")},
              "validMethodRanking": None, "modelSelectionAllowed": False,
              "reviewCoverage": review_coverage(root, run, cohort, p0_root),
              "sourceProxyMetrics": None, "sourceProxyReason": "NO_COMPLETE_NONCIRCULAR_REFERENCE_BOUND",
              "performance": {"mode": "VECTOR_CACHE_REPLAY", "newModelCalls": 0,
                              "newInferenceSeconds": None, "inferenceCostSavings": None},
              "channelCoverage": {"queryDenominator": len(cohort["queries"]), "galleryDenominator": gallery_count,
                                  "queriesWithMeasuredDiameter": sum(q["sizeMm"] is not None for q in cohort["queries"]),
                                  "galleryWithMeasuredDiameter": sum(r["sizeMm"] is not None for r in cohort["gallery"]),
                                  "queriesWithCompleteBgeSourceScores": sum(set(q["scenarios"].get("source_attribute_query", {}).get("scores", {})) == set(q["pool"]) for q in cohort["queries"]),
                                  "frozenStructuredChannelExports": 0},
              "externalDependencies": ["RADIOLOGIST_DOUBLE_REVIEW_AND_ARBITRATION", "INDEPENDENT_PATIENT_COHORT",
                                       "MODEL_TRAINING_MEMBERSHIP_EVIDENCE",
                                       "OFFICIAL_COMPETITION_RULES"],
              "detection": {"status": "BASELINE_ONLY", "clinicalMetrics": None,
                            "blockers": ["KNOWN_OR_UNKNOWN_TRAINING_OVERLAP", "INDEPENDENT_HUMAN_REFERENCE_REQUIRED"]}}
    write(root / "report.json", report, immutable=True)
    write(root / "evaluation-receipt.json", {"bindingSha256": run["bindingSha256"],
          "reportSha256": file_sha(root / "report.json")}, immutable=True)
    return report


def smoke(root, adapter=None, gpu_probe=None):
    with exclusive(Path(root)):
        return _smoke(root, adapter, gpu_probe)


def _smoke(root, adapter=None, gpu_probe=None):
    """Bounded process adapter; output is a private versioned receipt, never raw stdout."""
    root = Path(root)
    run, _ = load(root)
    path = root / "infer-smoke.json"
    if path.exists():
        old = read(path)
        if old["bindingSha256"] != run["bindingSha256"]:
            raise ValueError("SMOKE_BINDING_MISMATCH")
        if adapter and old["status"] == "BLOCKED" and not old["attempts"]:
            raise ValueError("FROZEN_BLOCKED_SMOKE_NEW_GPU_RUN_REQUIRED")
        return old
    result = {**public_base("aic-p1-infer-smoke-v1", run), "status": "BLOCKED",
              "executionMode": "REAL_GPU_INFERENCE", "concurrency": 1, "timeoutSeconds": 120,
              "maxAttemptsPerRoi": 2, "newModelCalls": 0, "dispatchAttempts": 0, "attempts": [],
              "blockers": ["GPU_PROBE_NOT_BOUND", "MODEL_PREPROCESSING_AND_TOKEN_NOT_VERIFIED"]}
    if gpu_probe:
        probe = read(gpu_probe)
        if (probe.get("schema") not in {"aic-p1-gpu-probe-v1", "aic-p1-gpu-probe-v2"}
                or (probe["schema"] == "aic-p1-gpu-probe-v1" and not probe.get("probes"))):
            raise ValueError("INVALID_GPU_PROBE")
        result["gpuProbeSha256"] = file_sha(gpu_probe)
        result["blockers"][0] = "GPU_AUTHENTICATION_AND_RUNTIME_NOT_VERIFIED"
        if probe.get("probes") and all(p["status"] == "CONNECTION_REFUSED" for p in probe["probes"]):
            result["blockers"][0] = "GPU_SSH_CONNECTION_REFUSED"
    if adapter:
        from .adapter import validate as validate_adapter
        from .smoke_probe import validate_probe
        validated = validate_adapter(Path(adapter), root)
        if validated["status"] != "INPUTS_VERIFIED_RUNTIME_PENDING":
            raise ValueError("GPU_ADAPTER_V2_FULL_INPUTS_REQUIRED")
        if not gpu_probe:
            raise ValueError("FRESH_BOUND_AUTHENTICATED_PROBE_REQUIRED")
        validate_probe(probe, run, file_sha(adapter))
        config = read(adapter)
        if config.get("bindingSha256") != run["bindingSha256"]:
            raise ValueError("GPU_ADAPTER_NOT_VERIFIED")
        rois = config["rois"]
        if len(rois) != 2 or len({r["caseId"] for r in rois}) != 2:
            raise ValueError("TWO_DISTINCT_AUTHORIZED_ROIS_REQUIRED")
        cohort = read(root / "cohort.json")
        known = {r["caseId"]: r for r in [*cohort["queries"], *cohort["gallery"]]}
        for roi in rois:
            r = known.get(roi["caseId"])
            if not r or not source_allowed(r) or roi["sourceSha256"] != r["sourceSha256"]:
                raise ValueError("SMOKE_ROI_SOURCE_INVALID")
            if file_sha(within(Path(adapter).parent, roi["input"])) != roi["inputSha256"]:
                raise ValueError("SMOKE_INPUT_TAMPERED")
        if (config.get("modelRevision") != run["versions"]["models"]["encoder"]
                or config.get("preprocessing") != run["versions"]["preprocessing"]):
            raise ValueError("SMOKE_MODEL_VERSION_MISMATCH")
        executable = within(Path(adapter).parent, config["executable"])
        if file_sha(executable) != config["executableSha256"]:
            raise ValueError("SMOKE_ADAPTER_TAMPERED")
        result["blockers"] = []
        for index, roi in enumerate(rois):
            for attempt in range(1, 3):
                record = root / "smoke-attempts" / f"{index}-{attempt}.json"
                if record.exists():
                    receipt = read(record)
                    result["attempts"].append(receipt)
                    if receipt["status"] == "SUCCEEDED":
                        break
                    continue
                # Journal intent before dispatch so interrupted calls are never invisibly repeated.
                intent = {"roi": index, "attempt": attempt, "status": "DISPATCHED_OUTCOME_UNKNOWN",
                          "newModelCalls": None, "bindingSha256": run["bindingSha256"]}
                write(record, intent, immutable=True)
                output = root / "smoke-output" / f"{index}-{attempt}.json"
                output.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
                start = time.monotonic()
                try:
                    proc = subprocess.run([str(executable), *config.get("arguments", []),
                                           "--input", str(within(Path(adapter).parent, roi["input"])),
                                           "--output", str(output)], timeout=120, capture_output=True,
                                          env={**os.environ, "AIC_P1_GPU_URL": config["endpoint"]})
                    if proc.returncode:
                        raise ValueError("ADAPTER_FAILED")
                    data = read(output)
                    vector = data["vector"]
                    if (data.get("executionMode") != "REAL_GPU_INFERENCE" or data.get("device") != "cuda"
                            or type(data.get("modelCallCount")) is not int or data["modelCallCount"] != 1
                            or data.get("modelRevision") != config["modelRevision"] or data.get("preprocessing") != config["preprocessing"]
                            or data.get("sourceSha256") != roi["sourceSha256"] or len(vector) != 1024
                            or any(not finite(v) for v in vector) or not any(v != 0 for v in vector)):
                        raise ValueError("INFERENCE_OUTPUT_INVALID")
                    status = "SUCCEEDED"
                except subprocess.TimeoutExpired:
                    status = "TIMEOUT"
                except (ValueError, KeyError, OSError, TypeError):
                    status = "FAILED"
                receipt = {**intent, "status": status, "seconds": time.monotonic() - start,
                           "newModelCalls": 1 if status == "SUCCEEDED" else None}
                write(record, receipt)
                result["attempts"].append(receipt)
                if status == "SUCCEEDED":
                    break
        result["dispatchAttempts"] = len(result["attempts"])
        result["newModelCalls"] = sum(r["newModelCalls"] for r in result["attempts"]) if all(
            r["newModelCalls"] is not None for r in result["attempts"]) else None
        result["status"] = "SUCCEEDED" if sum(r["status"] == "SUCCEEDED" for r in result["attempts"]) == 2 else "BLOCKED"
        if result["status"] == "BLOCKED":
            result["blockers"] = ["GPU_SMOKE_INCOMPLETE"]
    write(path, result, immutable=True)
    return result


def package(root, output):
    root, output = Path(root), Path(output)
    run, _ = load(root)
    evaluation = read(root / "evaluation-receipt.json")
    report = verified(root / "report.json", evaluation["reportSha256"])
    if report["bindingSha256"] != run["bindingSha256"]:
        raise ValueError("PUBLIC_REPORT_BINDING_MISMATCH")
    smoke_result = read(root / "infer-smoke.json")
    # Positive allowlist: no recursive copying of private run files into releases.
    write(output / "report.json", report, immutable=True)
    write(output / "infer-smoke.json", {k: smoke_result[k] for k in (
        "schema", "runId", "bindingSha256", "technicalOnly", "clinicalStatus", "clinicalMetrics",
        "status", "executionMode", "newModelCalls", "dispatchAttempts", "blockers", "concurrency", "timeoutSeconds", "maxAttemptsPerRoi")}, immutable=True)
    versions = {**public_base("aic-p1-versions-v1", run), "p0SourceRun": run["p0Binding"]["runId"],
                "cohortSha256": run["cohortSha256"], "gallerySha256": run["gallerySha256"],
                "candidatePoolSha256": run["candidatePoolSha256"], "versions": run["versions"],
                "methodRegistry": run["methods"]}
    write(output / "versions.json", versions, immutable=True)
    checksums = {p.name: file_sha(p) for p in sorted(output.glob("*.json")) if p.name != "SHA256.json"}
    write(output / "SHA256.json", {"schema": "aic-p1-public-checksums-v1", "files": checksums}, immutable=True)
    return {"runId": run["runId"], "publicFiles": len(checksums), "clinicalStatus": "UNSCORABLE"}
