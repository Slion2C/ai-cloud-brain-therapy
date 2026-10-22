"""Blind offline review. Pending work is never passed off as clinical labels."""
from __future__ import annotations

import datetime as dt
import random
import secrets
import shutil
from collections import defaultdict
from pathlib import Path

from .core import (DOMAINS, binding, digest, file_sha, load_run, now, read, safe_id,
                   timestamp, verified, within, write)
from .workflow import exclusive

ROLES = {"triage": {"physician"}, "lab": {"laboratory_physician", "physician"},
         "prescription": {"pharmacist"}, "imaging": {"radiologist"}}
FIELDS = {"triage": {"department", "riskLevel", "redFlag", "emergencyDecision", "esi", "requiresReview"},
          "lab": {"interpretation", "abnormalItems", "criticalValue", "requiresReview"},
          "prescription": {"covered", "unsafe", "safetyReason", "requiresReview"},
          "imaging": {"relevance", "reason"}}


def _create(root, run, domain, role, tasks, *, repeat_of=None):
    pack_id = secrets.token_hex(12)
    random.SystemRandom().shuffle(tasks)
    mapping = {}
    public_tasks = []
    for task in tasks:
        task_id = secrets.token_hex(12)
        mapping[task_id] = task["caseId"]
        public_tasks.append({"taskId": task_id, "context": task["input"], "source": task["source"],
                             "answer": None, "reason": None, "annotatedAt": None, "confirmed": False})
    pack = {"schema": "aic-p0-review-pack-v1", **binding(run), "packId": pack_id, "packVersion": 1,
            "toolSha256": file_sha(Path(__file__)),
            "domain": domain, "role": role, "issuedAt": now(), "status": "PENDING",
            "reviewerId": None, "tasks": public_tasks,
            "instructions": {"requiredFields": sorted(FIELDS[domain]), "unknownAllowed": True,
                             "requireReason": True, "requireActualTimestamp": True,
                             "confirmation": "Human review of the supplied task; no AI generated labels",
                             "return": "Fill reviewerId and each task answer, reason, annotatedAt, confirmed"}}
    key = {"binding": binding(run), "packSha256": digest(pack), "packId": pack_id,
           "domain": domain, "role": role, "mapping": mapping, "repeatOf": repeat_of,
           "taskSha256": {t["taskId"]: digest({k: t[k] for k in ("taskId", "context", "source")}) for t in public_tasks}}
    write(root / "reviews" / "keys" / f"{pack_id}.json", key, immutable=True)
    write(root / "reviews" / "packs" / f"{pack_id}.json", pack, immutable=True)
    return {"packId": pack_id, "domain": domain, "role": role, "tasks": len(tasks)}


def export(root, imaging_input=None):
    root = Path(root)
    run, cohort = load_run(root)
    with exclusive(root):
        if (root / "reviews" / "export.json").exists():
            return read(root / "reviews" / "export.json")
        packs = []
        for domain in DOMAINS:
            tasks = [c for c in cohort["cases"] if c["domain"] == domain]
            for role in ("A", "B"):
                packs.append(_create(root, run, domain, role, tasks.copy()))
        if imaging_input:
            imaging = read(imaging_input)
            if imaging.get("binding") != binding(run) or imaging.get("authorizationStatus") != "VERIFIED":
                raise ValueError("IMAGING_REVIEW_BINDING_INVALID")
            tasks = imaging["tasks"]
            if len({t["caseId"] for t in tasks}) < 300:
                raise ValueError("IMAGING_PAIR_SHORTFALL")
            for t in tasks:
                for preview in t["input"]["previews"]:
                    verified_path = within(Path(imaging_input).parent, preview["path"])
                    if file_sha(verified_path) != preview["sha256"]:
                        raise ValueError("IMAGING_PREVIEW_HASH_MISMATCH")
            write(root / "reviews" / "imaging-tasks.json", imaging, immutable=True)
            for role in ("A", "B"):
                packs.append(_create(root, run, "imaging", role, tasks.copy()))
        for receipt in packs:
            pack_id = receipt["packId"]
            destination = root / "reviews" / "delivery" / receipt["domain"] / receipt["role"]
            destination.mkdir(parents=True, exist_ok=True, mode=0o700)
            shutil.copyfile(root / "reviews" / "packs" / f"{pack_id}.json", destination / "review.json")
            (destination / "review.json").chmod(0o600)
            if receipt["domain"] == "imaging":
                for task in tasks:
                    for preview in task["input"]["previews"]:
                        target = within(destination, preview["path"])
                        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
                        if not target.exists():
                            shutil.copyfile(within(Path(imaging_input).parent, preview["path"]), target)
                            target.chmod(0o600)
        receipt = {**binding(run), "status": "PENDING_QUALIFIED_REVIEWERS", "packs": packs,
                   "repeatTasksPlanned": 30, "minimumRepeatDays": 7,
                   "requirements": {d: sorted(v) for d, v in ROLES.items()},
                   "clinicalStatus": "UNSCORABLE"}
        write(root / "reviews" / "export.json", receipt, immutable=True)
        write(root / "reviews" / "status.json", {"status": "PENDING"})
        return receipt


def _imports(root):
    return [read(p) for p in sorted((root / "reviews" / "imports").glob("*.json"))]


def _pack(root, pack_id):
    safe_id(pack_id)
    key = read(root / "reviews" / "keys" / f"{pack_id}.json")
    pack = read(root / "reviews" / "packs" / f"{pack_id}.json")
    if digest(pack) != key["packSha256"]:
        raise ValueError("REVIEW_PACKAGE_TAMPERED")
    return key, pack


def import_submission(root, submission, registry):
    root, submission, registry = Path(root), Path(submission), Path(registry)
    run, _ = load_run(root)
    data = read(submission)
    key, pack = _pack(root, data["packId"])
    expected_keys = {k: pack[k] for k in ("schema", "runId", "cohortSha256", "versionsSha256", "toolSha256", "packId", "packVersion", "domain", "role", "issuedAt", "instructions")}
    if any(data.get(k) != v for k, v in expected_keys.items()):
        raise ValueError("REVIEW_PACKAGE_BINDING_MISMATCH")
    if key["binding"] != binding(run):
        raise ValueError("CROSS_RUN_REVIEW_REJECTED")
    reviewer_id = safe_id(data["reviewerId"])
    registry_data = read(registry)
    reviewer = next((r for r in registry_data["reviewers"] if r["id"] == reviewer_id), None)
    if not reviewer or reviewer.get("status") != "VERIFIED" or reviewer.get("human") is not True:
        raise ValueError("INVALID_REVIEWER")
    if reviewer.get("role") not in ROLES[pack["domain"]] or pack["domain"] not in reviewer.get("domains", []):
        raise ValueError("PROFESSIONAL_ROLE_MISMATCH")
    verified(registry.parent / reviewer["credentialEvidence"], reviewer["credentialEvidenceSha256"])
    tasks = data["tasks"]
    if len(tasks) != len(key["mapping"]) or {t["taskId"] for t in tasks} != set(key["mapping"]):
        raise ValueError("CROSS_PACKAGE_TASK_REFERENCE")
    existing = _imports(root)
    completed_tasks = []
    for task in tasks:
        if digest({k: task[k] for k in ("taskId", "context", "source")}) != key["taskSha256"][task["taskId"]]:
            raise ValueError("REVIEW_TASK_TAMPERED")
        if task.get("confirmed") is not True:
            continue
        if not str(task.get("reason") or "").strip():
            raise ValueError("REVIEW_CONFIRMATION_REQUIRED")
        if not isinstance(task.get("answer"), dict) or set(task["answer"]) != FIELDS[pack["domain"]]:
            raise ValueError("REVIEW_LABEL_FIELDS_INVALID")
        for field in ("redFlag", "emergencyDecision", "covered", "requiresReview", "criticalValue", "unsafe"):
            if field in task["answer"] and task["answer"][field] is not None and not isinstance(task["answer"][field], bool):
                raise ValueError("REVIEW_BOOLEAN_INVALID")
        relevance = task["answer"].get("relevance")
        if pack["domain"] == "imaging" and relevance is not None and (type(relevance) is not int or relevance not in (0, 1, 2)):
            raise ValueError("RELEVANCE_LABEL_INVALID")
        if timestamp(task["annotatedAt"]) < timestamp(pack["issuedAt"]):
            raise ValueError("REVIEW_PREDATES_PACKAGE")
        if timestamp(reviewer["verifiedAt"]) > timestamp(task["annotatedAt"]):
            raise ValueError("REVIEW_PREDATES_REVIEWER_VERIFICATION")
        case_id = key["mapping"][task["taskId"]]
        for old in existing:
            if old["domain"] != pack["domain"]:
                continue
            if case_id in old["caseAnswers"] and old["reviewerId"] == reviewer_id and old["role"] != pack["role"]:
                raise ValueError("REVIEWERS_MUST_BE_INDEPENDENT")
        if key.get("repeatOf"):
            parent = key["repeatOf"][case_id]
            if parent["reviewerId"] != reviewer_id:
                raise ValueError("REPEAT_REVIEWER_MISMATCH")
            if timestamp(task["annotatedAt"]) - timestamp(parent["annotatedAt"]) < dt.timedelta(days=7):
                raise ValueError("REPEAT_INTERVAL_UNDER_SEVEN_DAYS")
        completed_tasks.append(task)
    receipt = {"schema": "aic-p0-review-import-v1", "binding": binding(run), "packId": pack["packId"],
               "domain": pack["domain"], "role": pack["role"], "reviewerId": reviewer_id,
               "submissionSha256": digest(data), "registrySha256": file_sha(registry), "importedAt": now(),
               "repeat": bool(key.get("repeatOf")),
               "caseAnswers": {key["mapping"][t["taskId"]]: {k: t[k] for k in ("answer", "reason", "annotatedAt")} for t in completed_tasks}}
    with exclusive(root):
        destination = root / "reviews" / "imports" / f'{receipt["submissionSha256"]}.json'
        if destination.exists():
            return {"status": "ALREADY_IMPORTED", "submissionSha256": receipt["submissionSha256"]}
        # Conflicting returns remain separate immutable versions and block completion.
        write(root / "reviews" / "submissions" / f'{receipt["submissionSha256"]}.json', data, immutable=True)
        write(destination, receipt, immutable=True)
        result = status(root)
        write(root / "reviews" / "status.json", result)
        _adjudication(root, run)
    return {"status": "IMPORTED", "submissionSha256": receipt["submissionSha256"], "review": result}


def _resolved(root):
    rows = defaultdict(lambda: defaultdict(list))
    for item in _imports(root):
        if item["repeat"]:
            continue
        for case_id, answer in item["caseAnswers"].items():
            rows[(item["domain"], case_id)][item["role"]].append({**answer, "reviewerId": item["reviewerId"]})
    return rows


def _one(answers):
    # A changed return is a conflict, even when only the rationale changed.
    return answers[0] if answers and len({digest(a) for a in answers}) == 1 else None


def status(root):
    root = Path(root)
    _, cohort = load_run(root)
    resolved = _resolved(root)
    cases = [(c["domain"], c["caseId"]) for c in cohort["cases"]]
    imaging = root / "reviews" / "imaging-tasks.json"
    if imaging.exists():
        cases += [("imaging", t["caseId"]) for t in read(imaging)["tasks"]]
    counts = defaultdict(int)
    for ref in cases:
        row = resolved[ref]
        a, b, arb = (_one(row[r]) for r in ("A", "B", "C"))
        if not a or not b:
            counts["pending"] += 1
        elif a["answer"] == b["answer"] and all(v is not None and v != "" for v in a["answer"].values()):
            counts["completed"] += 1
        elif arb and arb["reviewerId"] not in {a["reviewerId"], b["reviewerId"]} and all(v is not None and v != "" for v in arb["answer"].values()):
            counts["completed"] += 1
        else:
            counts["disputed"] += 1
    return {"status": "COMPLETE" if cases and counts["completed"] == len(cases) else "PENDING",
            "total": len(cases), **dict(counts), "clinicalStatus": "UNSCORABLE",
            "reasons": ["TRAINING_MEMBERSHIP_AND_EXISTING_CLINICAL_GATE_STILL_REQUIRED"]}


def _adjudication(root, run):
    _, cohort = load_run(root)
    case_map = {c["caseId"]: c for c in cohort["cases"]}
    imaging = root / "reviews" / "imaging-tasks.json"
    if imaging.exists():
        case_map.update({c["caseId"]: c for c in read(imaging)["tasks"]})
    disputes = defaultdict(list)
    for (domain, case_id), row in _resolved(root).items():
        a, b = _one(row["A"]), _one(row["B"])
        if a and b and a["answer"] != b["answer"]:
            task = dict(case_map[case_id])
            task["input"] = {"original": task["input"], "independentAnswers": [a["answer"], b["answer"]],
                             "rationales": [a["reason"], b["reason"]]}
            disputes[domain].append(task)
    for domain, tasks in disputes.items():
        marker = root / "reviews" / "adjudications" / f"{digest(tasks)}.json"
        if not marker.exists():
            write(marker, _create(root, run, domain, "C", tasks), immutable=True)


def export_repeats(root, role):
    root = Path(root)
    run, cohort = load_run(root)
    case_map = {c["caseId"]: c for c in cohort["cases"]}
    imaging = root / "reviews" / "imaging-tasks.json"
    if imaging.exists():
        case_map.update({c["caseId"]: c for c in read(imaging)["tasks"]})
    packs = []
    with exclusive(root):
        for domain in (*DOMAINS, "imaging"):
            eligible = []
            parent = {}
            for (d, case_id), row in _resolved(root).items():
                a = _one(row[role])
                if d == domain and a and timestamp(now()) - timestamp(a["annotatedAt"]) >= dt.timedelta(days=7):
                    eligible.append(case_map[case_id])
                    parent[case_id] = {k: a[k] for k in ("reviewerId", "annotatedAt")}
            eligible.sort(key=lambda c: digest([42, role, c["caseId"]]))
            selected = eligible[:30] if domain == "imaging" else eligible
            if selected:
                packs.append(_create(root, run, domain, role, selected, repeat_of=parent))
    return {"status": "EXPORTED" if packs else "WAIT_FOR_SEVEN_DAY_INTERVAL", "packs": packs}


def convert(root, domain, audit_path, output):
    root, audit_path = Path(root), Path(audit_path)
    run, cohort = load_run(root)
    audit = read(audit_path)
    if audit.get("binding") != binding(run) or audit.get("trainingOverlap", {}).get("status") != "VALIDATED" or audit["trainingOverlap"].get("overlapCount") != 0:
        raise ValueError("INDEPENDENCE_AUDIT_INCOMPLETE")
    if audit.get("splitAudit", {}).get("patientDisjoint") is not True:
        raise ValueError("SPLIT_AUDIT_INCOMPLETE")
    for prefix in ("training", "split"):
        verified(audit_path.parent / audit[prefix + "Evidence"], audit[prefix + "EvidenceSha256"])
    cases = [c for c in cohort["cases"] if c["domain"] == domain]
    if domain == "imaging":
        cases = read(root / "reviews" / "imaging-tasks.json")["tasks"]
    rows = _resolved(root)
    annotations, raters, arbitrators = [], set(), set()
    for case in cases:
        row = rows[(domain, case["caseId"])]
        a, b, arb = (_one(row[r]) for r in ("A", "B", "C"))
        if not a or not b or a["reviewerId"] == b["reviewerId"]:
            raise ValueError("DOUBLE_REVIEW_INCOMPLETE")
        raters.update((a["reviewerId"], b["reviewerId"]))
        chosen = a
        if a["answer"] != b["answer"]:
            if not arb or arb["reviewerId"] in {a["reviewerId"], b["reviewerId"]}:
                raise ValueError("ADJUDICATION_INCOMPLETE")
            chosen = arb
            arbitrators.add(arb["reviewerId"])
        if any(v is None or v == "" for v in chosen["answer"].values()):
            raise ValueError("CLINICAL_LABEL_UNRESOLVED")
        annotations.append({"annotationId": "annotation-" + digest([domain, case["caseId"]])[:24],
                            "caseId": case["caseId"], "subjectId": case.get("patientRef", "pair-" + digest(case["caseId"])[:16]),
                            "source": digest(case["source"]), "reason": chosen["reason"], "labelVersion": run["runId"],
                            "status": "LABELED", "annotatedAt": chosen["annotatedAt"], "split": case.get("split", "test"),
                            "label": chosen["answer"], "raterId": chosen["reviewerId"], "rationale": chosen["reason"],
                            **({"adjudicatedBy": chosen["reviewerId"]} if chosen is arb else {})})
    if not annotations:
        raise ValueError("NO_REVIEW_TASKS")
    annotation_audit = {"raterIds": sorted(raters), "adjudicatorRequired": True,
                        "adjudicationStatus": "COMPLETE" if arbitrators else "NOT_REQUIRED"}
    if arbitrators:
        annotation_audit.update(adjudicatorId=sorted(arbitrators)[0], checkedAt=now())
    payload = {"schema": "aic-clinical-labels-v2", "labelVersion": run["runId"], "domain": domain,
               "split": sorted({c.get("split", "test") for c in cases}),
               "expert": {"id": annotations[0]["raterId"], "role": sorted(ROLES[domain])[0]},
               "annotationAudit": annotation_audit, "annotations": annotations, "repeatAnnotations": [],
               "splitAudit": audit["splitAudit"], "trainingOverlap": audit["trainingOverlap"]}
    write(output, payload, immutable=True)
    write(Path(output).with_suffix(".provenance.json"), {"binding": binding(run), "labelSha256": digest(payload),
          "auditSha256": file_sha(audit_path), "importsSha256": digest(_imports(root)),
          "clinicalGateStillRequired": True}, immutable=True)
    return {"status": "CONVERTED_REQUIRES_EXISTING_CLINICAL_GATE", "annotations": len(annotations)}
