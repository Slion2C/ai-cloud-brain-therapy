"""Blind P1 query-candidate relevance review and private label handling."""
from __future__ import annotations

import datetime as dt
import random
import shutil
from collections import defaultdict
from pathlib import Path

from aic_p0.core import digest, file_sha, now, read, safe_id, timestamp, verified, within, write
from aic_p0.workflow import exclusive

PAIR_FIELDS = {"relevance", "reason"}
ROLES = {"A", "B", "C"}


def pairs(cohort):
    return [(q, c) for q in cohort["queries"] for c in q["pool"]]


def _binding(run):
    return run["bindingSha256"]


def _plan(run, cohort):
    expected = [(q["queryId"], c) for q, c in pairs(cohort)]
    return {"schema": "aic-p1-review-plan-v1", "runId": run["runId"],
            "bindingSha256": _binding(run), "scope": "fixed_pool", "pairCount": len(expected),
            "pairSha256": digest(expected), "requiredReviewers": 2, "minimumRepeatDays": 7,
            "delayedRepeatPairs": 30, "clinicalStatus": "UNSCORABLE"}


def _task(run, q, c, task_id, gallery=None, previews=None):
    gallery = gallery or {row["caseId"]: row for row in read(Path(run["root"]) / "cohort.json")["gallery"]}
    candidate = gallery[c]
    source = {"p1BindingSha256": run["bindingSha256"], "querySourceSha256": q["sourceSha256"],
              "candidateSourceSha256": candidate["sourceSha256"], "pairSha256": digest([q["queryId"], c])}
    context = {"queryCaseId": q["caseId"], "candidateCaseId": c,
               "queryEvidenceId": q.get("evidenceId"), "candidateEvidenceId": candidate.get("evidenceId"),
               "partition": q["partition"]}
    if previews and (q["queryId"], c) in previews:
        context["previews"] = previews[(q["queryId"], c)]
    return {"taskId": task_id, "context": context, "source": source,
            "answer": None, "reason": None, "annotatedAt": None, "confirmed": False}


def _preview_map(path, run, expected, source_hashes=None):
    if not path:
        return {}, 0
    path = Path(path).resolve()
    data = read(path)
    if data.get("schema") != "aic-p1-preview-manifest-v1" or not isinstance(data.get("pairs"), list):
        raise ValueError("P1_PREVIEW_MANIFEST_INVALID")
    if data.get("runId") != run["runId"] or data.get("bindingSha256") != run["bindingSha256"]:
        raise ValueError("P1_PREVIEW_BINDING_MISMATCH")
    if data.get("scope") != "fixed_pool" or type(data.get("pairCount")) is not int:
        raise ValueError("P1_PREVIEW_SCOPE_OR_COUNT_INVALID")
    if data["pairCount"] != len(data["pairs"]):
        raise ValueError("P1_PREVIEW_COUNT_MISMATCH")
    result = {}
    checked = {}
    expected = set(expected)
    for pair in data["pairs"]:
        query_id, candidate_id = pair.get("queryId"), pair.get("candidateId")
        if (query_id, candidate_id) not in expected:
            raise ValueError("P1_PREVIEW_PAIR_OUTSIDE_POOL")
        if (query_id, candidate_id) in result:
            raise ValueError("P1_PREVIEW_DUPLICATE_PAIR")
        previews = {}
        for side in ("query", "candidate"):
            item = pair.get(side)
            if not isinstance(item, dict) or not item.get("path") or not item.get("sha256"):
                raise ValueError("P1_PREVIEW_REFERENCE_INVALID")
            source = within(path.parent, item["path"])
            if Path(item["path"]).is_absolute():
                raise ValueError("PATH_OUTSIDE_PRIVATE_ROOT")
            if not source.is_file():
                raise ValueError("P1_PREVIEW_FILE_MISSING")
            if source not in checked:
                checked[source] = file_sha(source)
            if checked[source] != item["sha256"]:
                raise ValueError("P1_PREVIEW_HASH_MISMATCH")
            if source_hashes and item.get("sourceSha256") is not None:
                case_id = query_id if side == "query" else candidate_id
                if item["sourceSha256"] != source_hashes[case_id]:
                    raise ValueError("P1_PREVIEW_SOURCE_MISMATCH")
            previews[side] = {"path": item["path"], "sha256": item["sha256"]}
        result[(query_id, candidate_id)] = previews
    if set(result) != expected:
        raise ValueError("P1_PREVIEW_POOL_INCOMPLETE")
    return result, len(result)


def _deliver_previews(previews, manifest, delivery):
    """Copy only referenced previews, retaining neutral names and private permissions."""
    delivered, copied = {}, set()
    for pair, sides in previews.items():
        delivered[pair] = {}
        for side, item in sides.items():
            name = "previews/" + item["sha256"] + ".png"
            target = within(delivery, name)
            if name not in copied:
                source = within(Path(manifest).resolve().parent, item["path"])
                target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
                if not target.exists():
                    shutil.copyfile(source, target)
                    target.chmod(0o600)
                if file_sha(target) != item["sha256"]:
                    raise ValueError("P1_DELIVERY_PREVIEW_TAMPERED")
                copied.add(name)
            delivered[pair][side] = {"path": name, "sha256": item["sha256"]}
    return delivered


def export(root, preview_manifest=None):
    from .workflow import load
    root = Path(root)
    run, cohort = load(root)
    plan = _plan(run, cohort)
    expected_pairs = [(q["queryId"], c) for q, c in pairs(cohort)]
    source_hashes = {r.get("queryId", r["caseId"]): r["sourceSha256"] for r in [*cohort["queries"], *cohort["gallery"]]}
    previews, preview_count = _preview_map(preview_manifest, run, expected_pairs, source_hashes)
    with exclusive(root):
        plan_path = root / "reviews" / "p1-plan.json"
        write(plan_path, plan, immutable=True)
        packs = []
        for role in ("A", "B"):
            pack_id = "p1-" + role.lower() + "-" + digest([run["bindingSha256"], role, plan["pairSha256"]])[:24]
            pack_tasks = []
            delivery = root / "reviews" / "p1-delivery" / role
            delivery.mkdir(parents=True, exist_ok=True, mode=0o700)
            delivered = _deliver_previews(previews, preview_manifest, delivery) if previews else {}
            gallery = {row["caseId"]: row for row in cohort["gallery"]}
            for q, c in pairs(cohort):
                task_id = digest([run["bindingSha256"], role, q["queryId"], c])[:24]
                pack_tasks.append(_task({**run, "root": str(root)}, q, c, task_id, gallery, delivered))
            seed = int(digest([run["bindingSha256"], role])[:16], 16)
            random.Random(seed).shuffle(pack_tasks)
            pack = {"schema": "aic-p1-review-pack-v1", "runId": run["runId"],
                    "bindingSha256": run["bindingSha256"], "planSha256": digest(plan),
                    "packId": pack_id, "packVersion": 1, "domain": "imaging", "role": role,
                    "issuedAt": now(), "status": "PENDING", "reviewerId": None, "tasks": pack_tasks,
                    "instructions": {"requiredFields": sorted(PAIR_FIELDS), "relevanceValues": [0, 1, 2],
                                     "unknownAllowed": True, "requireReason": True,
                                     "hideMethodsAndRanks": True, "return": "Fill reviewerId, answer, reason, annotatedAt, confirmed"}}
            existing_pack = root / "reviews" / "p1-packs" / f"{pack_id}.json"
            if existing_pack.exists():
                pack["issuedAt"] = read(existing_pack)["issuedAt"]
            key = {"schema": "aic-p1-review-key-v1", "bindingSha256": run["bindingSha256"],
                   "packId": pack_id, "packSha256": digest(pack),
                   "mapping": {task["taskId"]: [task["context"]["queryCaseId"], task["context"]["candidateCaseId"]] for task in pack_tasks},
                   "taskSha256": {task["taskId"]: digest({k: task[k] for k in ("taskId", "context", "source")}) for task in pack_tasks}}
            write(root / "reviews" / "p1-packs" / f"{pack_id}.json", pack, immutable=True)
            write(root / "reviews" / "p1-keys" / f"{pack_id}.json", key, immutable=True)
            write(delivery / "review.json", pack, immutable=True)
            packs.append({"packId": pack_id, "role": role, "tasks": len(pack_tasks), "packSha256": key["packSha256"]})
        receipt = {**plan, "status": "PENDING_QUALIFIED_REVIEWERS" if preview_count == len(expected_pairs) else "PENDING_PREVIEW_ASSETS",
                   "packs": packs, "previewPairs": preview_count, "requiredPreviewPairs": len(pairs(cohort)),
                   "previewManifestSha256": file_sha(Path(preview_manifest).resolve()) if preview_manifest else None,
                   "containsMethods": False, "containsRanks": False}
        write(root / "reviews" / "p1-export.json", receipt, immutable=True)
        write(root / "reviews" / "p1-status.json", status(root, write_status=False))
        return receipt


def _pack(root, pack_id):
    safe_id(pack_id)
    pack = read(Path(root) / "reviews" / "p1-packs" / f"{pack_id}.json")
    key = read(Path(root) / "reviews" / "p1-keys" / f"{pack_id}.json")
    if key["packSha256"] != digest(pack):
        raise ValueError("P1_REVIEW_PACKAGE_TAMPERED")
    return pack, key


def _reviewer(registry, reviewer_id):
    data = read(registry)
    reviewer = next((r for r in data.get("reviewers", []) if r.get("id") == reviewer_id), None)
    if not reviewer or reviewer.get("status") != "VERIFIED" or reviewer.get("human") is not True:
        raise ValueError("INVALID_REVIEWER")
    if reviewer.get("role") != "radiologist" or "imaging" not in reviewer.get("domains", []):
        raise ValueError("PROFESSIONAL_ROLE_MISMATCH")
    if not reviewer.get("credentialEvidence") or not reviewer.get("credentialEvidenceSha256"):
        raise ValueError("REVIEWER_CREDENTIAL_EVIDENCE_REQUIRED")
    verified(within(Path(registry).parent, reviewer["credentialEvidence"]), reviewer["credentialEvidenceSha256"])
    if not reviewer.get("verifiedAt"):
        raise ValueError("REVIEWER_VERIFICATION_TIME_REQUIRED")
    timestamp(reviewer["verifiedAt"])
    return reviewer


def _existing(root):
    return [read(p) for p in sorted((Path(root) / "reviews" / "p1-imports").glob("*.json"))]


def _answers(root):
    result = defaultdict(lambda: defaultdict(list))
    for item in _existing(root):
        if item.get("repeat") is True:
            continue
        for pair, answer in item["answers"].items():
            result[tuple(pair.split("\t"))][item["role"]].append({**answer, "reviewerId": item["reviewerId"]})
    return result


def _one(values):
    if not values:
        return None
    fingerprints = {digest({k: value[k] for k in ("answer", "reason", "annotatedAt")}) for value in values}
    return values[0] if len(fingerprints) == 1 else None


def import_submission(root, submission, registry):
    from .workflow import load
    root, submission, registry = Path(root), Path(submission), Path(registry)
    run, cohort = load(root)
    data = read(submission)
    if not isinstance(data, dict) or data.get("schema") != "aic-p1-review-pack-v1":
        raise ValueError("P1_REVIEW_SUBMISSION_SCHEMA_INVALID")
    for field in ("runId", "bindingSha256", "planSha256", "packId", "role", "reviewerId", "tasks"):
        if field not in data:
            raise ValueError("P1_REVIEW_SUBMISSION_FIELD_MISSING:" + field)
    if not isinstance(data.get("tasks"), list) or not isinstance(data.get("packId"), str):
        raise ValueError("P1_REVIEW_SUBMISSION_SHAPE_INVALID")
    pack, key = _pack(root, data["packId"])
    if (data.get("runId") != run["runId"] or data.get("bindingSha256") != run["bindingSha256"]
            or data.get("planSha256") != pack["planSha256"]):
        raise ValueError("P1_REVIEW_BINDING_MISMATCH")
    if data.get("role") != pack["role"]:
        raise ValueError("P1_REVIEW_ROLE_MISMATCH")
    reviewer = _reviewer(registry, safe_id(data["reviewerId"]))
    if data["role"] not in ROLES:
        raise ValueError("P1_REVIEW_ROLE_INVALID")
    expected = {(q["queryId"], c) for q, c in pairs(cohort)}
    tasks = data.get("tasks")
    task_ids = [t.get("taskId") if isinstance(t, dict) else None for t in tasks]
    if (len(task_ids) != len(set(task_ids)) or set(task_ids) != set(key["mapping"])
            or any(not isinstance(t, dict) for t in tasks)):
        raise ValueError("CROSS_PACKAGE_TASK_REFERENCE")
    answers = {}
    existing = _existing(root)
    for task in tasks:
        if digest({k: task[k] for k in ("taskId", "context", "source")}) != key["taskSha256"].get(task["taskId"]):
            raise ValueError("P1_REVIEW_TASK_TAMPERED")
        if task.get("confirmed") is not True:
            continue
        answer = task.get("answer")
        if not isinstance(answer, dict) or set(answer) != PAIR_FIELDS:
            raise ValueError("P1_REVIEW_LABEL_FIELDS_INVALID")
        if type(answer["relevance"]) is not int or answer["relevance"] not in (0, 1, 2):
            raise ValueError("RELEVANCE_LABEL_INVALID")
        if not str(answer["reason"]).strip() or not str(task.get("reason") or "").strip():
            raise ValueError("REVIEW_CONFIRMATION_REQUIRED")
        if answer["reason"] != task["reason"]:
            raise ValueError("REVIEW_REASON_MISMATCH")
        annotated = timestamp(task["annotatedAt"])
        if annotated < timestamp(reviewer["verifiedAt"]):
            raise ValueError("REVIEWER_NOT_VERIFIED_AT_ANNOTATION")
        pair = tuple(key["mapping"][task["taskId"]])
        if pair not in expected:
            raise ValueError("CROSS_POOL_REFERENCE")
        for old in existing:
            if old["reviewerId"] == reviewer["id"] and old["role"] != data["role"] and pair in [tuple(k.split("\t")) for k in old["answers"]]:
                raise ValueError("REVIEWERS_MUST_BE_INDEPENDENT")
        if pack.get("repeatOf"):
            parent = pack["repeatOf"].get(task["taskId"])
            if not parent or parent["reviewerId"] != reviewer["id"]:
                raise ValueError("REPEAT_REVIEWER_MISMATCH")
            if annotated - timestamp(parent["annotatedAt"]) < dt.timedelta(days=7):
                raise ValueError("REPEAT_INTERVAL_UNDER_SEVEN_DAYS")
        answers["\t".join(pair)] = {"answer": answer, "reason": task["reason"], "annotatedAt": task["annotatedAt"]}
    receipt = {"schema": "aic-p1-review-import-v1", "bindingSha256": run["bindingSha256"],
               "packId": pack["packId"], "role": data["role"], "reviewerId": reviewer["id"],
               "submissionSha256": digest(data), "registrySha256": file_sha(registry),
               "importedAt": now(), "repeat": bool(pack.get("repeatOf")), "answers": answers}
    with exclusive(root):
        destination = root / "reviews" / "p1-imports" / f'{receipt["submissionSha256"]}.json'
        if destination.exists():
            return {"status": "ALREADY_IMPORTED", "submissionSha256": receipt["submissionSha256"]}
        write(root / "reviews" / "p1-submissions" / f'{receipt["submissionSha256"]}.json', data, immutable=True)
        write(destination, receipt, immutable=True)
        result = status(root)
        write(root / "reviews" / "p1-status.json", result)
    return {"status": "IMPORTED", "submissionSha256": receipt["submissionSha256"], "review": result}


def _submission_quality(root):
    missing_reason = missing_confirmation = 0
    for path in sorted((Path(root) / "reviews" / "p1-submissions").glob("*.json")):
        data = read(path)
        for task in data.get("tasks", []):
            if not isinstance(task, dict):
                missing_confirmation += 1
                missing_reason += 1
                continue
            confirmed = task.get("confirmed") is True
            answer = task.get("answer")
            task_reason = str(task.get("reason") or "").strip()
            answer_reason = str(answer.get("reason") or "").strip() if isinstance(answer, dict) else ""
            if not confirmed:
                missing_confirmation += 1
            if not task_reason or not answer_reason:
                missing_reason += 1
    return {"missingReasonTasks": missing_reason, "missingConfirmationTasks": missing_confirmation}


def _repeat_summary(root, rows):
    eligible = {role: 0 for role in ("A", "B")}
    cutoff = dt.datetime.now(dt.timezone.utc) - dt.timedelta(days=7)
    for pair, role_rows in rows.items():
        for role in eligible:
            answer = _one(role_rows.get(role, []))
            if answer and timestamp(answer["annotatedAt"]) <= cutoff:
                eligible[role] += 1
    completed = defaultdict(set)
    for item in _existing(root):
        if item.get("repeat") is True:
            completed[item["role"]].update(item.get("answers", {}).keys())
    completed_counts = {role: len(completed[role]) for role in ("A", "B")}
    ready = max(eligible.values(), default=0) >= 30
    complete = max(completed_counts.values(), default=0) >= 30
    return {"required": 30, "minimumDays": 7,
            "eligiblePairsByRole": eligible, "completedPairsByRole": completed_counts,
            "status": "COMPLETE" if complete else "READY" if ready else "WAIT_FOR_SEVEN_DAY_INTERVAL"}


def status(root, write_status=True):
    from .workflow import load
    root = Path(root)
    run, cohort = load(root)
    expected = {(q["queryId"], c) for q, c in pairs(cohort)}
    rows = _answers(root)
    completed = disputed = pending = adjudicated = 0
    completed_by_role = {role: 0 for role in ("A", "B")}
    pending_by_role = {role: 0 for role in ("A", "B")}
    conflicted_by_role = {role: 0 for role in ("A", "B")}
    labels = {}
    for pair in expected:
        row = rows[pair]
        a = row.get("A", [])
        b = row.get("B", [])
        c = row.get("C", [])
        for role, values in (("A", a), ("B", b)):
            if _one(values):
                completed_by_role[role] += 1
            elif len(values) > 1:
                conflicted_by_role[role] += 1
            else:
                pending_by_role[role] += 1
        aa = _one(a)
        bb = _one(b)
        cc = _one(c)
        if not aa or not bb:
            if len(a) > 1 or len(b) > 1 or len(c) > 1:
                disputed += 1
            else:
                pending += 1
        elif aa["answer"] != bb["answer"] and not cc:
            disputed += 1
        else:
            chosen = cc if aa["answer"] != bb["answer"] else aa
            labels["\t".join(pair)] = chosen["answer"]["relevance"]
            completed += 1
            if cc:
                adjudicated += 1
    if disputed:
        _create_arbitration_pack(root, run, cohort, rows, expected)
    quality = _submission_quality(root)
    arbitration_status = "DISPUTED" if disputed else "ADJUDICATED" if adjudicated else "PENDING"
    result = {"schema": "aic-p1-review-status-v1", "runId": run["runId"],
              "bindingSha256": run["bindingSha256"], "scope": "fixed_pool", "requiredPairs": len(expected),
              "completedPairs": completed, "pendingPairs": pending, "disputedPairs": disputed,
              "adjudicatedPairs": adjudicated, "status": "COMPLETE" if completed == len(expected) else "PENDING",
              "arbitrationStatus": arbitration_status,
              "completedByRole": completed_by_role, "pendingByRole": pending_by_role,
              "conflictedByRole": conflicted_by_role,
              "labelsSha256": digest(labels), "clinicalStatus": "UNSCORABLE",
              **quality, "repeat": _repeat_summary(root, rows)}
    if write_status:
        write(root / "reviews" / "p1-labels.json", {"schema": "aic-p1-labels-private-v1", **result, "labels": labels})
    return result


def _create_arbitration_pack(root, run, cohort, rows, expected):
    disputes = [pair for pair in sorted(expected)
                if _one(rows[pair].get("A", [])) and _one(rows[pair].get("B", []))
                and _one(rows[pair]["A"])["answer"] != _one(rows[pair]["B"])["answer"]
                and not rows[pair].get("C")]
    if not disputes:
        return None
    pack_id = "p1-arbitration-" + digest([run["bindingSha256"], disputes])[:24]
    pack_path = Path(root) / "reviews" / "p1-packs" / f"{pack_id}.json"
    if pack_path.exists():
        return pack_id
    by_query = {q["queryId"]: q for q in cohort["queries"]}
    gallery = {r["caseId"]: r for r in cohort["gallery"]}
    tasks = []
    for pair in disputes:
        q, c = by_query[pair[0]], pair[1]
        task_id = digest([pack_id, pair])[:24]
        task = _task({**run, "root": str(root)}, q, c, task_id, gallery)
        task["context"]["independentAnswers"] = [_one(rows[pair]["A"])["answer"], _one(rows[pair]["B"])["answer"]]
        task["context"]["independentReasons"] = [_one(rows[pair]["A"])["reason"], _one(rows[pair]["B"])["reason"]]
        tasks.append(task)
    pack = {"schema": "aic-p1-review-pack-v1", "runId": run["runId"],
            "bindingSha256": run["bindingSha256"], "planSha256": file_sha(Path(root) / "reviews" / "p1-plan.json"),
            "packId": pack_id, "packVersion": 1, "domain": "imaging", "role": "C", "issuedAt": now(),
            "status": "DISPUTED", "reviewerId": None, "tasks": tasks,
            "instructions": {"requiredFields": sorted(PAIR_FIELDS), "arbitration": True,
                              "requireReason": True, "relevanceValues": [0, 1, 2]}}
    key = {"schema": "aic-p1-review-key-v1", "bindingSha256": run["bindingSha256"], "packId": pack_id,
           "packSha256": digest(pack), "mapping": {t["taskId"]: [t["context"]["queryCaseId"], t["context"]["candidateCaseId"]] for t in tasks},
           "taskSha256": {t["taskId"]: digest({k: t[k] for k in ("taskId", "context", "source")}) for t in tasks}}
    write(pack_path, pack, immutable=True)
    write(Path(root) / "reviews" / "p1-keys" / f"{pack_id}.json", key, immutable=True)
    delivery = Path(root) / "reviews" / "p1-delivery" / "C"
    delivery.mkdir(parents=True, exist_ok=True, mode=0o700)
    write(delivery / "review.json", pack, immutable=True)
    return pack_id


def repeat(root, role="A"):
    from .workflow import load
    root = Path(root)
    run, cohort = load(root)
    rows = _answers(root)
    eligible = []
    for pair, role_rows in rows.items():
        answer = _one(role_rows.get(role, []))
        if not answer:
            continue
        annotated = timestamp(answer["annotatedAt"])
        if dt.datetime.now(dt.timezone.utc) - annotated >= dt.timedelta(days=7):
            eligible.append((pair, answer))
    eligible.sort(key=lambda item: digest([42, role, item[0]]))
    selected = eligible[:30]
    if not selected:
        return {"status": "WAIT_FOR_SEVEN_DAY_INTERVAL", "packs": []}
    by_query = {q["queryId"]: q for q in cohort["queries"]}
    gallery = {r["caseId"]: r for r in cohort["gallery"]}
    pack_id = "p1-repeat-" + role.lower() + "-" + digest([run["bindingSha256"], role, [x[0] for x in selected]])[:24]
    tasks = []
    parent = {}
    for pair, answer in selected:
        q, c = by_query[pair[0]], pair[1]
        task_id = digest([pack_id, pair])[:24]
        task = _task({**run, "root": str(root)}, q, c, task_id, gallery)
        tasks.append(task)
        parent[task_id] = {"reviewerId": answer["reviewerId"], "annotatedAt": answer["annotatedAt"]}
    pack = {"schema": "aic-p1-review-pack-v1", "runId": run["runId"], "bindingSha256": run["bindingSha256"],
            "planSha256": file_sha(root / "reviews" / "p1-plan.json"), "packId": pack_id, "packVersion": 1,
            "domain": "imaging", "role": role, "issuedAt": now(), "status": "PENDING", "reviewerId": None,
            "repeatOf": parent, "tasks": tasks, "instructions": {"minimumRepeatDays": 7}}
    key = {"schema": "aic-p1-review-key-v1", "bindingSha256": run["bindingSha256"], "packId": pack_id,
           "packSha256": digest(pack), "mapping": {t["taskId"]: [t["context"]["queryCaseId"], t["context"]["candidateCaseId"]] for t in tasks},
           "taskSha256": {t["taskId"]: digest({k: t[k] for k in ("taskId", "context", "source")}) for t in tasks}}
    with exclusive(root):
        write(root / "reviews" / "p1-packs" / f"{pack_id}.json", pack, immutable=True)
        write(root / "reviews" / "p1-keys" / f"{pack_id}.json", key, immutable=True)
        delivery = root / "reviews" / "p1-delivery" / role
        delivery.mkdir(parents=True, exist_ok=True, mode=0o700)
        write(delivery / f"{pack_id}.json", pack, immutable=True)
    return {"status": "EXPORTED", "packs": [{"packId": pack_id, "tasks": len(tasks)}]}


def labels(root):
    from .workflow import load
    path = Path(root) / "reviews" / "p1-labels.json"
    if not path.exists():
        return None
    run, cohort = load(root)
    data = read(path)
    if data.get("bindingSha256") != run["bindingSha256"] or data.get("status") != "COMPLETE":
        return None
    if digest(data.get("labels", {})) != data.get("labelsSha256"):
        raise ValueError("P1_LABELS_TAMPERED")
    expected = {f"{q['queryId']}\t{candidate}" for q in cohort["queries"] for candidate in q["pool"]}
    if set(data.get("labels", {})) != expected:
        raise ValueError("P1_LABEL_SET_MISMATCH")
    if data.get("completedPairs") != len(expected) or data.get("pendingPairs") or data.get("disputedPairs"):
        return None
    return data.get("labels")


_HANDOFF_FORBIDDEN_KEYS = {
    "method", "methods", "rank", "ranking", "score", "scores", "model", "modeldecision",
    "prompt", "response", "subjectid", "patientid", "credential", "token",
}


def _assert_blind(value):
    if isinstance(value, dict):
        for key, child in value.items():
            normalized = str(key).replace("_", "").replace("-", "").lower()
            if normalized in _HANDOFF_FORBIDDEN_KEYS:
                raise ValueError("P1_HANDOFF_PRIVATE_FIELD_PRESENT")
            _assert_blind(child)
    elif isinstance(value, list):
        for child in value:
            _assert_blind(child)


def verify_handoff(root):
    """Verify the private A/B handoff without printing task or patient identifiers."""
    from .workflow import load
    root = Path(root)
    run, cohort = load(root)
    expected = {(q["queryId"], c) for q, c in pairs(cohort)}
    export_path = root / "reviews" / "p1-export.json"
    plan_path = root / "reviews" / "p1-plan.json"
    if not export_path.exists() or not plan_path.exists():
        raise ValueError("P1_HANDOFF_EXPORT_MISSING")
    plan = read(plan_path)
    receipt = read(export_path)
    if (plan.get("runId") != run["runId"] or plan.get("bindingSha256") != run["bindingSha256"]
            or plan.get("pairCount") != len(expected) or receipt.get("pairCount") != len(expected)):
        raise ValueError("P1_HANDOFF_BINDING_OR_COUNT_MISMATCH")
    if receipt.get("requiredPreviewPairs") != len(expected):
        raise ValueError("P1_HANDOFF_PREVIEW_COUNT_MISMATCH")
    packs = []
    for role in ("A", "B"):
        candidates = sorted((root / "reviews" / "p1-packs").glob(f"p1-{role.lower()}-*.json"))
        if len(candidates) != 1:
            raise ValueError("P1_HANDOFF_PACK_COUNT_MISMATCH")
        pack, key = _pack(root, candidates[0].stem)
        if (pack.get("runId") != run["runId"] or pack.get("bindingSha256") != run["bindingSha256"]
                or pack.get("role") != role or len(pack.get("tasks", [])) != len(expected)):
            raise ValueError("P1_HANDOFF_PACK_BINDING_MISMATCH")
        task_ids = [task.get("taskId") for task in pack["tasks"]]
        if len(task_ids) != len(set(task_ids)) or set(task_ids) != set(key.get("mapping", {})):
            raise ValueError("P1_HANDOFF_TASK_SET_MISMATCH")
        actual = {tuple(key["mapping"][task_id]) for task_id in task_ids}
        if actual != expected:
            raise ValueError("P1_HANDOFF_POOL_MISMATCH")
        _assert_blind(pack)
        delivery = root / "reviews" / "p1-delivery" / role / "review.json"
        if not delivery.exists() or read(delivery) != pack:
            raise ValueError("P1_HANDOFF_DELIVERY_MISMATCH")
        checked = {}
        for task in pack["tasks"]:
            previews = task["context"].get("previews", {})
            if receipt.get("previewPairs") == len(expected) and set(previews) != {"query", "candidate"}:
                raise ValueError("P1_HANDOFF_PREVIEWS_MISSING")
            for item in previews.values():
                target = within(delivery.parent, item["path"])
                if not target.is_file():
                    raise ValueError("P1_HANDOFF_PREVIEW_MISSING")
                if target not in checked:
                    checked[target] = file_sha(target)
                if checked[target] != item["sha256"]:
                    raise ValueError("P1_HANDOFF_PREVIEW_TAMPERED")
        packs.append({"role": role, "tasks": len(task_ids), "packSha256": key["packSha256"]})
    return {"status": "PASS", "runId": run["runId"], "bindingSha256": run["bindingSha256"],
            "requiredPairs": len(expected), "packs": packs,
            "previewPairs": receipt.get("previewPairs", 0),
            "readyToHandoff": receipt.get("previewPairs") == len(expected),
            "containsMethods": False, "containsRanks": False,
            "clinicalStatus": "UNSCORABLE"}

