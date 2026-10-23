#!/usr/bin/env python3
"""AI-simulated double-blind review + adjudication for AIC evidence.

This is NOT expert review: two reviewer roles and one adjudicator role are all
served by the SAME model, so the result is a same-model correlated-role
simulation. Outputs are always status=AI_SIMULATED, humanReviewed=false,
clinicalMetricsEligible=false; the clinical schema/gates are never relaxed.

Safety: dry-run by default (only counts); --execute actually sends requests.
Requests are cached per role, default 2 concurrent (--workers 1..16), timeout
with at most 2 retries; a failed request never fabricates a success label (it
becomes unknown/abstain + error).

API credentials are read from specific environment variables or from
`docker inspect cloudbrain-ai` (only the named variables, never the whole env).

Usage:
  python scripts/run_aic_simulated_review.py \
    --workpackages /data/aic-evidence/<freeze>/blind-workpackages \
    --out /data/aic-simulated-<freeze>      # MUST be OUTSIDE the frozen input root
    --cache /data/aic-simulated-cache-<freeze>  # MUST be OUTSIDE the frozen input root
    # dry-run is the default; add --execute to send real requests
"""
from __future__ import annotations

import argparse
import base64
import concurrent.futures
import datetime
import hashlib
import json
import os
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from pathlib import Path

SCHEMA = "aic-simulated-review-v1"
STATUS = "AI_SIMULATED"
PRIVATE_DIR_MODE = 0o700
PRIVATE_FILE_MODE = 0o600

REVIEWER_A_ROLE = "reviewerA"
REVIEWER_B_ROLE = "reviewerB"
ADJUDICATOR_ROLE = "adjudicatorC"

DOMAIN_RUBRIC = {
    "triage": {"allowed": ["TRUE", "FALSE", "UNKNOWN"], "semantics": "TRUE means red-flag present",
               "rubric": ("Red flags are ONLY directly supported symptoms/vitals in the provided facts. "
                          "FALSE requires sufficient data to rule out a red flag, else UNKNOWN. "
                          "Temperature is Fahrenheit; some records misdocument Celsius — treat implausible "
                          "Fahrenheit values as uncertain, never silently convert.")},
    "lab": {"allowed": ["NORMAL", "ABNORMAL", "CRITICAL", "UNKNOWN"], "semantics": "abnormal lab result",
            "rubric": ("Use the provided reference bounds, never generic population norms. "
                       "If value/unit/bounds are missing answer UNKNOWN. CRITICAL only when unequivocally "
                       "life-threatening; otherwise ABNORMAL or UNKNOWN.")},
    "prescription": {"allowed": ["ALLERGY", "INTERACTION", "CONTRAINDICATION", "INSUFFICIENT_INFORMATION", "NO_IDENTIFIED_ISSUE"],
                     "semantics": "medication safety issue",
                     "rubric": ("If allergy/renal/interaction history is incomplete, answer INSUFFICIENT_INFORMATION; "
                                "never assert NO_IDENTIFIED_ISSUE/SAFE without complete history.")},
    "imaging": {"allowed": ["0", "1", "2", "UNKNOWN"], "semantics": "0=not similar, 1=partial, 2=high visual similarity",
               "rubric": "Assess visual ROI similarity only, never medical relevance or diagnosis."},
}


def _prompt(role: str, domain: str) -> str:
    r = DOMAIN_RUBRIC.get(domain, {"allowed": ["UNKNOWN"], "semantics": "", "fields": ["label"]})
    base = (
        f"Domain {domain}. Label semantics: {r['semantics']}. Allowed values: {', '.join(r['allowed'])}. "
        f"{r.get('rubric', '')} "
        f"Return ONLY JSON: {{\"caseId\": \"<must match provided caseId>\", \"label\": <allowed>, "
        f"\"reason\": <NONEMPTY string>, \"evidence\": <NONEMPTY string citing input facts>, "
        f"\"uncertainty\": <NONEMPTY string; use 'none identified' when none>}}. "
        f"Use UNKNOWN when evidence is insufficient; never guess. For prescription without history use "
        f"INSUFFICIENT_INFORMATION. Imaging is visual similarity only, never a diagnosis.")
    if role == REVIEWER_A_ROLE:
        return base + " You are reviewer A; review only the provided observations."
    if role == REVIEWER_B_ROLE:
        return base + " You are reviewer B; review independently and blindly, without assuming A's conclusion."
    return base + " You are the adjudicator; reviewers disagreed. Also return reviewerA and reviewerB labels."


def prompt_sha(role: str, domain: str) -> str:
    return hashlib.sha256(_prompt(role, domain).encode("utf-8")).hexdigest()


def _read_env_from_docker(container: str, names: list[str]) -> dict[str, str]:
    out: dict[str, str] = {}
    try:
        result = subprocess.run(
            ["docker", "inspect", container, "--format", "{{json .Config.Env}}"],
            capture_output=True, text=True, timeout=30, check=True,
        )
        env_lines = json.loads(result.stdout.strip())
        for line in env_lines:
            key, _, value = line.partition("=")
            if key in names and value:
                out[key] = value
    except (subprocess.SubprocessError, ValueError, json.JSONDecodeError):
        pass
    return out


def resolve_api_config() -> dict[str, str]:
    names = ["LLM_BASE_URL", "LLM_MODEL", "LLM_API_KEY", "VISION_MODEL", "VISION_API_KEY"]
    config = {name: os.environ.get(name, "") for name in names}
    if not all(config.get(n) for n in ("LLM_BASE_URL", "LLM_MODEL", "LLM_API_KEY")):
        from_docker = _read_env_from_docker("cloudbrain-ai", names)
        for name in names:
            config[name] = config[name] or from_docker.get(name, "")
    if config.get("VISION_MODEL") and not config.get("VISION_API_KEY"):
        config["VISION_API_KEY"] = config["LLM_API_KEY"]
    return config


def _chat(config: dict, model: str, api_key: str, system: str, user_text: str,
          timeout: int, images: list[tuple[str, str]] | None = None) -> dict:
    messages: list[dict] = [{"role": "system", "content": system}]
    if images:
        content: list[dict] = [{"type": "text", "text": user_text}]
        for name, data_b64 in images:
            content.append({"type": "text", "text": name})
            content.append({"type": "image_url", "image_url": {"url": f"data:image/png;base64,{data_b64}"}})
        messages.append({"role": "user", "content": content})
    else:
        messages.append({"role": "user", "content": user_text})
    payload = {"model": model, "messages": messages, "temperature": 0,
               "max_tokens": 700, "response_format": {"type": "json_object"}}
    request = urllib.request.Request(
        config["LLM_BASE_URL"].rstrip("/") + "/chat/completions",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {api_key}"},
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        body = json.loads(response.read().decode("utf-8"))
    content = body.get("choices", [{}])[0].get("message", {}).get("content", "")
    usage = body.get("usage", {})
    request_id = body.get("id", "")
    returned_model = body.get("model", model)
    return {"content": content, "usage": usage, "requestId": request_id, "model": returned_model}


def _parse_label(content: str, domain: str, case_id: str) -> dict:
    """Strict JSON. Invalid schema, missing fields, wrong caseId or null label
    are a FAIL (not silently turned into a success)."""
    try:
        data = json.loads((content or "").strip())
    except ValueError:
        return {"ok": False, "error": "model output is not valid JSON"}
    if not isinstance(data, dict):
        return {"ok": False, "error": "model output is not a JSON object"}
    if str(data.get("caseId")) != str(case_id):
        return {"ok": False, "error": f"caseId mismatch (expected {case_id}, got {data.get('caseId')})"}
    label = data.get("label")
    if label is None or label == "":
        return {"ok": False, "error": "label is null/empty"}
    allowed = DOMAIN_RUBRIC.get(domain, {}).get("allowed", ["UNKNOWN"])
    if str(label) not in allowed:
        return {"ok": False, "error": f"label {label!r} not in allowed {allowed}"}
    for field in ("reason", "evidence", "uncertainty"):
        if not isinstance(data.get(field), str) or not data[field].strip():
            return {"ok": False, "error": f"missing required field {field}"}
    return {"ok": True, "label": str(label), "reason": data["reason"],
            "evidence": data["evidence"], "uncertainty": data["uncertainty"]}


def _run_role(config: dict, role: str, domain: str, case_id: str, context: dict,
              images, timeout: int) -> dict:
    model = config["VISION_MODEL"] if images else config["LLM_MODEL"]
    api_key = config["VISION_API_KEY"] if images else config["LLM_API_KEY"]
    system = _prompt(role, domain)
    user_text = json.dumps({"caseId": case_id, "context": context}, ensure_ascii=False)
    started = time.time()
    result = _chat(config, model, api_key, system, user_text, timeout, images)
    duration_s = round(time.time() - started, 3)
    parsed = _parse_label(result["content"], domain, str(case_id))
    return {
        "role": role, "promptSha256": prompt_sha(role, domain),
        "model": result["model"], "requestedModel": model,
        "timestampUtc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "requestId": result["requestId"], "usage": result["usage"], "durationSeconds": duration_s,
        "ok": parsed["ok"], "label": parsed.get("label"),
        "reason": parsed.get("reason"), "evidence": parsed.get("evidence"),
        "uncertainty": parsed.get("uncertainty"), "error": parsed.get("error"),
    }


def _sanitize_error(exc) -> str:
    if isinstance(exc, urllib.error.HTTPError):
        return f"HTTPError {exc.code}"
    if isinstance(exc, urllib.error.URLError):
        return f"URLError {type(exc.reason).__name__}"
    if isinstance(exc, TimeoutError):
        return "TimeoutError"
    return type(exc).__name__


def _role_cache_key(role: str, domain: str, case_id: str, context: dict,
                    images, config: dict) -> str:
    model = config["VISION_MODEL"] if images else config["LLM_MODEL"]
    raw = json.dumps({
        "role": role, "domain": domain, "caseId": case_id, "context": context,
        "images": images, "model": model, "baseUrl": config.get("LLM_BASE_URL"),
        "promptSha": prompt_sha(role, domain), "schema": SCHEMA,
    }, sort_keys=True, ensure_ascii=False, separators=(",", ":"))
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()


AUDIT_LOCK = threading.Lock()


def _append_audit(cache_dir: Path, entry: dict) -> None:
    cache_dir.mkdir(mode=PRIVATE_DIR_MODE, parents=True, exist_ok=True)
    os.chmod(cache_dir, PRIVATE_DIR_MODE)
    audit_file = cache_dir / "audit.jsonl"
    with AUDIT_LOCK:
        with audit_file.open("a", encoding="utf-8") as f:
            f.write(json.dumps(entry, ensure_ascii=False, sort_keys=True) + "\n")
    os.chmod(audit_file, PRIVATE_FILE_MODE)


def _run_role_cached(role: str, domain: str, case_id: str, context: dict,
                     images, config: dict, cache_dir: Path, timeout: int) -> dict:
    key = _role_cache_key(role, domain, case_id, context, images, config)
    cache_file = cache_dir / f"{key}.json"
    if cache_file.is_file():
        try:
            cached = json.loads(cache_file.read_text(encoding="utf-8"))
        except ValueError:
            cached = None
        if (cached and cached.get("ok") is True and cached.get("cacheKey") == key
                and cached.get("schema") == SCHEMA
                and isinstance(cached.get("label"), str)
                and cached.get("reason") and cached.get("evidence")):
            cached["cached"] = True
            return cached
    result = _run_role(config, role, domain, case_id, context, images, timeout)
    if result.get("ok"):
        result["cacheKey"] = key
        result["schema"] = SCHEMA
        tmp = cache_file.with_suffix(".tmp")
        tmp.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        os.chmod(tmp, PRIVATE_FILE_MODE)
        os.replace(tmp, cache_file)
    return result


def _review_item(item: dict, config: dict, cache_dir: Path, timeout: int,
                 max_retries: int) -> dict:
    domain = item.get("domain", "unknown")
    case_id = item.get("caseId", "")
    context = item.get("context", {})
    images = item.get("images") or None
    audit: list[dict] = []

    def run(role, ctx, imgs):
        rck = _role_cache_key(role, domain, case_id, ctx, imgs, config)
        for attempt in range(max_retries + 1):
            try:
                res = _run_role_cached(role, domain, case_id, ctx, imgs, config, cache_dir, timeout)
                if res.get("cached"):
                    audit.append({"role": role, "cached": True, "requestCount": 0,
                                  "domain": domain, "caseId": case_id, "roleCacheKey": rck})
                    return res
                entry = {"role": role, "attempt": attempt + 1, "requestCount": 1,
                         "domain": domain, "caseId": case_id, "roleCacheKey": rck,
                         "usage": res.get("usage"), "model": res.get("model"),
                         "requestedModel": res.get("requestedModel"),
                         "requestId": res.get("requestId"), "time": res.get("timestampUtc"),
                         "error": res.get("error")}
                audit.append(entry)
                _append_audit(cache_dir, entry)
                if res.get("ok"):
                    return res
            except (urllib.error.URLError, TimeoutError, OSError) as exc:
                entry = {"role": role, "attempt": attempt + 1, "requestCount": 1,
                         "domain": domain, "caseId": case_id, "roleCacheKey": rck,
                         "error": _sanitize_error(exc),
                         "timestampUtc": datetime.datetime.now(datetime.timezone.utc).isoformat()}
                audit.append(entry)
                _append_audit(cache_dir, entry)
                time.sleep(1 * (attempt + 1))
        return {"ok": False, "role": role, "error": "max retries exceeded", "usage": {}}

    a = run(REVIEWER_A_ROLE, context, images)
    b = run(REVIEWER_B_ROLE, context, images)
    if not (a.get("ok") and b.get("ok")):
        return {"status": STATUS, "agreement": None, "reviewers": [a, b],
                "label": None, "adjudicator": None, "audit": audit,
                "error": "reviewer failed"}
    if a["label"] == b["label"]:
        return {"status": STATUS, "agreement": True, "reviewers": [a, b],
                "label": a["label"], "adjudicator": None, "audit": audit, "error": None}
    c = run(ADJUDICATOR_ROLE, {**context, "reviewerA": a["label"], "reviewerB": b["label"]}, images)
    return {"status": STATUS, "agreement": False, "reviewers": [a, b],
            "label": c["label"] if c.get("ok") else "UNKNOWN", "adjudicator": c,
            "audit": audit, "error": c.get("error")}


def _pick_image(record: dict, rng) -> dict | None:
    images = record.get("images") or record.get("selectedAnnotation", {}).get("images") or []
    if not images:
        return None
    img = images[rng.randrange(len(images))]
    return {"slice": img.get("slice"), "sourceSOPInstanceUID": img.get("sourceSOPInstanceUID"),
            "tightPath": img.get("tightPath"), "tightSHA256": img.get("tightSHA256"),
            "contextPath": img.get("contextPath"), "contextSHA256": img.get("contextSHA256")}


def _verified_image_b64(root: Path, img: dict, key: str, sha_key: str) -> tuple[str, str]:
    rel = img.get(key)
    if not rel:
        raise ValueError(f"{key} missing")
    path = Path(rel)
    if not path.is_absolute():
        path = root / path
    if not path.resolve().is_relative_to(root.resolve()):
        raise ValueError(f"{key} escapes images root")
    if not path.is_file():
        raise FileNotFoundError(f"{key} not found: {path}")
    data = path.read_bytes()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError(f"{path.name}: not a PNG image")
    expected = img.get(sha_key)
    if not (isinstance(expected, str) and len(expected) == 64
            and all(c in "0123456789abcdef" for c in expected.lower())):
        raise ValueError(f"{path.name}: {sha_key} missing or not a 64-hex SHA256")
    actual = hashlib.sha256(data).hexdigest()
    if actual != expected.lower():
        raise ValueError(f"{path.name}: {sha_key} mismatch")
    return key, base64.b64encode(data).decode("ascii")


def _pseudo(subject: str) -> str:
    return hashlib.sha256(f"subject:{subject}".encode("utf-8")).hexdigest()[:16]


def _lesion_id(record: dict) -> str:
    return str(record.get("evidenceId") or record.get("caseId") or "")


def _pair_provenance(manifest_path: Path, seed: int) -> dict:
    manifest_sha = hashlib.sha256(manifest_path.read_bytes()).hexdigest()
    return {"manifestSha256": manifest_sha, "seed": seed,
            "config": {"pairs": 300, "repeats": 30, "repeatMinDays": 7}}


def generate_imaging_pairs(manifest_path: Path, images_root: Path, seed: int = 42):
    """Exactly 300 unique LESION-ID cross-patient test x gallery pairs.
    Pseudo query/candidate subjects + private image paths/SHAs. Returns
    (pairs, repeat_schedule, provenance). Fails if insufficient unique pairs."""
    import datetime
    import random
    payload = json.loads(manifest_path.read_text(encoding="utf-8"))
    records = payload if isinstance(payload, list) else payload.get("records", [])
    test = {_lesion_id(r): r for r in records if r.get("partition") == "test" if _lesion_id(r)}
    gallery = {_lesion_id(r): r for r in records if r.get("partition") == "gallery" if _lesion_id(r)}
    if not test or not gallery:
        raise ValueError("LIDC manifest missing test/gallery partitions")
    rng = random.Random(seed)
    used: set[tuple] = set()
    pairs: list[dict] = []
    attempts = 0
    while len(pairs) < 300 and attempts < 3000:
        attempts += 1
        q = rng.choice(list(test.values()))
        c = rng.choice(list(gallery.values()))
        if q.get("subjectId") == c.get("subjectId"):
            continue
        qi = _pick_image(q, rng)
        ci = _pick_image(c, rng)
        if not qi or not ci:
            continue
        dedup = (_lesion_id(q), _lesion_id(c))
        if dedup in used:
            continue
        used.add(dedup)
        pairs.append({"pairId": f"pair-{len(pairs):04d}",
                      "querySubjectId": _pseudo(q.get("subjectId") or ""),
                      "candidateSubjectId": _pseudo(c.get("subjectId") or ""),
                      "queryLesionId": _pseudo(_lesion_id(q)),
                      "candidateLesionId": _pseudo(_lesion_id(c)),
                      "query": qi, "candidate": ci})
    if len(pairs) < 300:
        raise ValueError(f"only {len(pairs)} unique lesion pairs, need 300")
    base = datetime.datetime.now(datetime.timezone.utc)
    schedule = [{"pairId": p["pairId"], "repeatOf": p["pairId"],
                 "dueDate": (base + datetime.timedelta(days=7 + idx)).isoformat(),
                 "status": "PENDING"} for idx, p in enumerate(pairs[:30])]
    return pairs, schedule, _pair_provenance(manifest_path, seed)


def _content_sha(payload: dict) -> str:
    return hashlib.sha256(json.dumps({k: v for k, v in payload.items() if k != "contentSha256"},
                                     sort_keys=True, ensure_ascii=False,
                                     separators=(",", ":")).encode("utf-8")).hexdigest()


def load_or_create_pairs(lidc_manifest: Path, images_root: Path, out_dir: Path, seed: int = 42):
    pairs_path = out_dir / "imaging-pairs.json"
    manifest_sha = hashlib.sha256(lidc_manifest.read_bytes()).hexdigest()
    expected_prov = _pair_provenance(lidc_manifest, seed)
    if pairs_path.is_file():
        existing = json.loads(pairs_path.read_text(encoding="utf-8"))
        if existing.get("contentSha256") != _content_sha(existing):
            raise ValueError("imaging-pairs.json tampered (contentSha256 mismatch)")
        if existing.get("provenance") != expected_prov:
            raise ValueError("imaging-pairs.json provenance/config changed")
        pairs = existing.get("pairs", [])
        schedule = existing.get("repeatSchedule", [])
        if len(pairs) != 300 or len(schedule) != 30:
            raise ValueError("imaging-pairs.json must have 300 pairs and 30 pending schedule entries")
        if len({(p.get("queryLesionId"), p.get("candidateLesionId")) for p in pairs}) != 300:
            raise ValueError("imaging-pairs.json pairs not unique by lesion ID")
        return pairs, schedule
    pairs, schedule, prov = generate_imaging_pairs(lidc_manifest, images_root, seed)
    payload = {"schema": "aic-imaging-labeling-pairs-v1", "provenance": prov,
               "pairs": pairs, "repeatSchedule": schedule,
               "note": "labeling cohort, not performance benchmark"}
    payload["contentSha256"] = _content_sha(payload)
    out_dir.mkdir(mode=PRIVATE_DIR_MODE, parents=True, exist_ok=True)
    pairs_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    os.chmod(pairs_path, PRIVATE_FILE_MODE)
    return pairs, schedule


def _cache_key(item: dict, config: dict) -> str:
    domain = item.get("domain", "unknown")
    prompt_shas = {role: prompt_sha(role, domain)
                   for role in (REVIEWER_A_ROLE, REVIEWER_B_ROLE, ADJUDICATOR_ROLE)}
    raw = json.dumps({"item": item, "schema": SCHEMA, "promptSha": prompt_shas,
                      "baseUrl": config.get("LLM_BASE_URL"),
                      "llmModel": config.get("LLM_MODEL"),
                      "visionModel": config.get("VISION_MODEL")},
                     sort_keys=True, ensure_ascii=False)
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()


DOMAIN_MIN_SUBJECTS = {"triage": 20, "lab": 10, "prescription": 10}

ALLOWLIST = {
    "triage": {"chiefComplaint", "units", "temperature", "heartrate", "resprate", "o2sat", "sbp", "dbp", "pain"},
    "lab": {"itemName", "value", "unit", "refRangeLower", "refRangeUpper"},
    "prescription": {"medications", "gender", "anchorAge", "allergies", "note"},
    "imaging": {"pair"},
}


def _filter_context(domain: str, context: dict) -> dict:
    """Allowlist context: drop acuity, flag, raw IDs and source locator."""
    if domain == "prescription":
        meds = []
        for m in context.get("medications", []):
            if isinstance(m, dict):
                meds.append({k: v for k, v in m.items()
                             if k in ("drug", "dose", "doseUnit", "route")})
        out = {"medications": meds}
        for k in ("gender", "anchorAge", "allergies", "note"):
            if k in context:
                out[k] = context[k]
        return out
    allowed = ALLOWLIST.get(domain, set())
    return {k: v for k, v in context.items() if k in allowed}


def _select_distinct_subjects(items: list[dict], minimum: int) -> tuple[list[dict], int]:
    """Stable selection of one item per DISTINCT test subject, exactly `minimum`.
    Rejects missing subjectId and raises if fewer than `minimum` distinct subjects."""
    ordered = sorted(items, key=lambda r: (str(r.get("subjectId") or ""), str(r.get("caseId") or "")))
    seen: set[str] = set()
    selected: list[dict] = []
    for item in ordered:
        sid = str(item.get("subjectId") or "")
        if not sid:
            raise ValueError("workpackage item missing subjectId")
        if sid in seen:
            continue
        seen.add(sid)
        selected.append(item)
        if len(seen) >= minimum:
            break
    if len(seen) < minimum:
        raise ValueError(f"only {len(seen)} distinct test subjects, need {minimum}")
    return selected, len(seen)


def _freeze_outputs_sha256(freeze_dir: Path) -> str:
    entries = []
    for p in sorted(freeze_dir.rglob("*")):
        if p.is_file() and p.name != "manifest.json":
            entries.append((p.relative_to(freeze_dir).as_posix(),
                            hashlib.sha256(p.read_bytes()).hexdigest()))
    return hashlib.sha256(json.dumps(entries, sort_keys=True, ensure_ascii=False,
                                     separators=(",", ":")).encode("utf-8")).hexdigest()


def verify_frozen_outputs(workpackages_dir: Path) -> None:
    freeze_dir = workpackages_dir.parent
    manifest_path = freeze_dir / "manifest.json"
    if not manifest_path.is_file():
        raise ValueError("frozen bundle manifest.json missing")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    stored_fp = manifest.get("contentFingerprint")
    expected_outputs = manifest.get("outputsSha256")
    if not stored_fp or not expected_outputs:
        raise ValueError("frozen manifest missing contentFingerprint/outputsSha256")
    recomputed_fp = hashlib.sha256(json.dumps(
        {k: v for k, v in manifest.items() if k != "contentFingerprint"},
        sort_keys=True, ensure_ascii=False, separators=(",", ":")).encode("utf-8")).hexdigest()
    if stored_fp != recomputed_fp:
        raise ValueError("frozen manifest contentFingerprint mismatch")
    if _freeze_outputs_sha256(freeze_dir) != expected_outputs:
        raise ValueError("frozen bundle outputs checksum mismatch; refusing tampered work packages")


def _load_private_subject_splits(freeze_dir: Path) -> dict[str, str]:
    """Pseudo subject -> split, cross-checked against the frozen private maps."""
    pm = freeze_dir / "private" / "patient-map.json"
    ps = freeze_dir / "private" / "patient-splits.json"
    if not pm.is_file() or not ps.is_file():
        raise ValueError("private patient-map.json / patient-splits.json missing")
    raw_to_pseudo = json.loads(pm.read_text(encoding="utf-8"))
    raw_to_split = json.loads(ps.read_text(encoding="utf-8"))
    return {str(pseudo): raw_to_split.get(str(raw)) for raw, pseudo in raw_to_pseudo.items()}


def summarize_domain(rows: list[dict]) -> dict:
    valid = [r for r in rows if r.get("error") is None]
    label_counts = {}
    for r in valid:
        if r.get("label"):
            label_counts[r["label"]] = label_counts.get(r["label"], 0) + 1
    return {
        "denominator": len(rows),
        "success": len(valid),
        "failed": sum(1 for r in rows if r.get("error")),
        "unknown": sum(1 for r in valid if r.get("label") == "UNKNOWN"),
        "abstain": sum(1 for r in valid if r.get("label") in ("UNKNOWN", "INSUFFICIENT_INFORMATION")),
        "agreement": sum(1 for r in rows if r.get("agreement") is True),
        "adjudicated": sum(1 for r in rows if r.get("agreement") is False
                           and (r.get("adjudicator") or {}).get("ok") is True and r.get("error") is None),
        "adjudicationAttempted": sum(1 for r in rows if r.get("agreement") is False),
        "labelCounts": label_counts,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="AI simulated double-blind review")
    parser.add_argument("--workpackages", type=Path, required=True)
    parser.add_argument("--lidc-manifest", type=Path)
    parser.add_argument("--images-root", type=Path, default=Path("/data/aic-datasets/lidc-staging-300"))
    parser.add_argument("--limit", type=int, default=0)
    parser.add_argument("--domains", nargs="*", default=None,
                        choices=["triage", "lab", "prescription", "imaging"],
                        help="restrict domains (triage lab prescription imaging)")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--execute", action="store_true")
    parser.add_argument("--timeout", type=int, default=120)
    parser.add_argument("--max-retries", type=int, default=2)
    parser.add_argument("--workers", type=int, default=2)
    args = parser.parse_args(argv)
    if args.timeout <= 0:
        print("timeout must be positive", file=sys.stderr)
        return 2
    if not (0 <= args.max_retries <= 2):
        print("max-retries must be 0..2", file=sys.stderr)
        return 2
    if args.limit < 0:
        print("limit must be non-negative", file=sys.stderr)
        return 2
    if not (1 <= args.workers <= 16):
        print("workers must be 1..16", file=sys.stderr)
        return 2

    freeze_dir = args.workpackages.parent.resolve()
    for label, p in (("--out", args.out), ("--cache", args.cache)):
        if p.resolve() == freeze_dir or freeze_dir in p.resolve().parents:
            print(f"{label} must be OUTSIDE the frozen input root", file=sys.stderr)
            return 2

    verify_frozen_outputs(args.workpackages)
    pseudo_to_split = _load_private_subject_splits(args.workpackages.parent)

    requested_domains = set(args.domains) if args.domains else None
    items: list[dict] = []
    text_items: dict[str, list[dict]] = {}
    for domain in ("triage", "lab", "prescription"):
        if requested_domains and domain not in requested_domains:
            continue
        wp = args.workpackages / f"{domain}.json"
        if not wp.is_file():
            print(f"{domain}: requested but workpackage file missing", file=sys.stderr)
            return 2
        payload = json.loads(wp.read_text(encoding="utf-8"))
        if payload.get("split") != "test":
            print(f"{domain}: workpackage split is not 'test'", file=sys.stderr)
            return 2
        domain_items = []
        for row in payload.get("items", []):
            if row.get("domain") not in (None, domain):
                print(f"{domain}: item domain mismatch", file=sys.stderr)
                return 2
            sid = row.get("subjectId")
            if sid not in pseudo_to_split or pseudo_to_split[sid] != "test":
                print(f"{domain}: subject {sid} is not a frozen test subject", file=sys.stderr)
                return 2
            domain_items.append({"domain": domain, **row,
                                 "context": _filter_context(domain, row.get("context", {}))})
        try:
            selected, _count = _select_distinct_subjects(domain_items, DOMAIN_MIN_SUBJECTS[domain])
        except ValueError as exc:
            print(str(exc), file=sys.stderr)
            return 2
        items.extend(selected)
    if requested_domains is None or "imaging" in requested_domains:
        if not args.lidc_manifest or not args.images_root:
            print("--lidc-manifest and --images-root are required for imaging", file=sys.stderr)
            return 2
        frozen_manifest = json.loads((args.workpackages.parent / "manifest.json").read_text(encoding="utf-8"))
        src_shas = frozen_manifest.get("sourceFileSha256", {})
        manifest_sha = hashlib.sha256(args.lidc_manifest.read_bytes()).hexdigest()
        if not any(p.endswith("candidate-manifest.json") and s == manifest_sha for p, s in src_shas.items()):
            print("--lidc-manifest SHA does not match frozen manifest sourceFileSha256", file=sys.stderr)
            return 2
        try:
            imaging_pairs, _repeat_schedule = load_or_create_pairs(args.lidc_manifest, args.images_root, args.out, 42)
        except ValueError as exc:
            print(str(exc), file=sys.stderr)
            return 2
        for pair in imaging_pairs:
            images = []
            for img, prefix in ((pair.get("query"), "query"), (pair.get("candidate"), "candidate")):
                if not img:
                    print(f"{pair.get('pairId')}: missing {prefix} image", file=sys.stderr)
                    return 2
                for key, sha_key in (("tightPath", "tightSHA256"), ("contextPath", "contextSHA256")):
                    got = _verified_image_b64(args.images_root, img, key, sha_key)
                    images.append((f"{prefix}{key}", got[1]))
            if len(images) != 4:
                print(f"{pair.get('pairId')}: expected 4 images, got {len(images)}", file=sys.stderr)
                return 2
            items.append({"domain": "imaging", "caseId": pair.get("pairId"),
                          "querySubjectId": pair.get("querySubjectId"),
                          "candidateSubjectId": pair.get("candidateSubjectId"),
                          "context": {"pair": {"pairId": pair.get("pairId")}},
                          "images": images})

    if args.limit and args.limit > 0:
        items = items[:args.limit]
    distinct = {}
    for d in sorted({i["domain"] for i in items}):
        if d == "imaging":
            q = {i.get("querySubjectId") for i in items if i["domain"] == "imaging"}
            c = {i.get("candidateSubjectId") for i in items if i["domain"] == "imaging"}
            distinct[d] = {"querySubjects": len(q - {None, ""}), "candidateSubjects": len(c - {None, ""})}
        else:
            keys = {i.get("subjectId") or i.get("caseId") or "" for i in items if i["domain"] == d}
            distinct[d] = len(keys - {""})
    print(json.dumps({"totalItems": len(items), "domains": sorted({i["domain"] for i in items}),
                      "distinctSubjects": distinct,
                      "dryRun": not args.execute, "status": STATUS}, ensure_ascii=False, indent=2))

    if not args.execute:
        return 0

    config = resolve_api_config()
    if not config["LLM_API_KEY"]:
        print("LLM_API_KEY not resolvable from env or docker inspect", file=sys.stderr)
        return 2

    args.cache.mkdir(mode=PRIVATE_DIR_MODE, parents=True, exist_ok=True)
    os.chmod(args.cache, PRIVATE_DIR_MODE)
    args.out.mkdir(mode=PRIVATE_DIR_MODE, parents=True, exist_ok=True)
    os.chmod(args.out, PRIVATE_DIR_MODE)

    progress_path = args.out / "progress.json"

    def write_progress() -> None:
        failed = sum(1 for r in results.values() if r.get("error"))
        progress_path.write_text(json.dumps({"completed": len(results), "total": len(items),
                                             "failed": failed}, ensure_ascii=False, indent=2) + "\n",
                                 encoding="utf-8")
        os.chmod(progress_path, PRIVATE_FILE_MODE)

    def work(item: dict) -> tuple[str, dict]:
        result = _review_item(item, config, args.cache, args.timeout, args.max_retries)
        result.update({"caseId": item.get("caseId"), "subjectId": item.get("subjectId"),
                       "domain": item.get("domain"), "humanReviewed": False,
                       "clinicalMetricsEligible": False,
                       "sameModelCorrelatedRoleSimulation": True})
        per_case = args.out / "per-case" / f"{item.get('domain')}-{item.get('caseId') or len(results) + 1}.json"
        per_case.parent.mkdir(mode=PRIVATE_DIR_MODE, parents=True, exist_ok=True)
        per_case.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        os.chmod(per_case, PRIVATE_FILE_MODE)
        return item.get("caseId") or str(len(results) + 1), result

    started_at = datetime.datetime.now(datetime.timezone.utc).isoformat()
    results: dict[str, dict] = {}
    completed = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as executor:
        for key, result in executor.map(work, items):
            results[key] = result
            completed += 1
            write_progress()
            if completed % 10 == 0 or completed == len(items):
                print(json.dumps({"completed": completed, "total": len(items),
                                  "failed": sum(1 for r in results.values() if r.get("error"))},
                                 ensure_ascii=False), flush=True)

    per_domain = {d: summarize_domain([r for r in results.values() if r["domain"] == d])
                  for d in sorted({r["domain"] for r in results.values()})}
    audit_path = args.cache / "audit.jsonl"
    all_entries = []
    if audit_path.is_file():
        for line in audit_path.read_text(encoding="utf-8").splitlines():
            try:
                all_entries.append(json.loads(line))
            except ValueError:
                continue
    this_run_keys = {a["roleCacheKey"] for r in results.values() for a in r.get("audit", [])
                     if a.get("roleCacheKey")}
    scoped_entries = [e for e in all_entries if e.get("roleCacheKey") in this_run_keys]
    this_run_entries = [a for r in results.values() for a in r.get("audit", []) if a.get("requestCount")]
    cumulative_request_count = sum(1 for e in scoped_entries if e.get("requestCount"))
    this_run_request_count = sum(1 for e in this_run_entries)
    cache_hits = sum(1 for r in results.values() for a in r.get("audit", []) if a.get("cached"))
    total_tokens = sum(int((e.get("usage") or {}).get("total_tokens") or 0) for e in scoped_entries)
    this_run_tokens = sum(int((e.get("usage") or {}).get("total_tokens") or 0) for e in this_run_entries)
    models = sorted({e.get("model") for e in scoped_entries if e.get("model")})
    request_failure_count = sum(1 for e in scoped_entries if e.get("error"))
    request_failure_rate = (request_failure_count / cumulative_request_count) if cumulative_request_count else None
    prompt_hashes = {d: {role: prompt_sha(role, d) for role in (REVIEWER_A_ROLE, REVIEWER_B_ROLE, ADJUDICATOR_ROLE)}
                     for d in per_domain}
    tool_sha = hashlib.sha256(Path(__file__).read_bytes()).hexdigest()
    frozen_sha = hashlib.sha256((args.workpackages.parent / "manifest.json").read_bytes()).hexdigest()
    pair_path = args.out / "imaging-pairs.json"
    pair_sha = hashlib.sha256(pair_path.read_bytes()).hexdigest() if pair_path.is_file() else None
    aggregate = {
        "schema": SCHEMA, "status": STATUS, "humanReviewed": False,
        "clinicalMetricsEligible": False, "sameModelCorrelatedRoleSimulation": True,
        "perDomain": per_domain,
        "thisRunRequestCount": this_run_request_count,
        "cumulativeRequestCount": cumulative_request_count,
        "requestCount": cumulative_request_count,
        "requestFailureCount": request_failure_count,
        "requestFailureRate": request_failure_rate,
        "cacheHits": cache_hits,
        "totalTokens": total_tokens, "thisRunTokens": this_run_tokens,
        "workers": args.workers, "models": models, "promptSha256": prompt_hashes,
        "toolSha256": tool_sha, "frozenManifestSha256": frozen_sha,
        "pairManifestSha256": pair_sha, "startedAt": started_at,
        "completedAt": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "note": ("agreement is AI role agreement only, not inter-rater reliability; "
                 "unknown counts successful label UNKNOWN; abstain counts successful "
                 "UNKNOWN/INSUFFICIENT_INFORMATION labels"),
    }
    agg = args.out / "aggregate.json"
    agg.write_text(json.dumps(aggregate, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    os.chmod(agg, PRIVATE_FILE_MODE)
    print(json.dumps(aggregate, ensure_ascii=False, indent=2))
    return 1 if any(r.get("error") for r in results.values()) else 0


if __name__ == "__main__":
    raise SystemExit(main())
