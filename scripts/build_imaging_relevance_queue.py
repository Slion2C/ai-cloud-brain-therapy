"""Build a project-owned imaging relevance queue without inventing review labels.

The public file stores only pseudonymous pair IDs. Query and candidate subject
IDs stay in a separate key file so the submitted pack has no relevance score,
reviewer, or adjudicator.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import random
from pathlib import Path


SEED = 20261013
PAIR_COUNT = 300
REPEAT_COUNT = 30


def eligible_subjects(catalog: dict) -> list[str]:
    subjects = []
    for record in catalog.get("records", []):
        counts = record.get("annotationSeriesCounts") or {}
        if counts.get("SEG", 0) > 0 and counts.get("SR", 0) > 0:
            subject = record.get("subjectId")
            if isinstance(subject, str) and subject:
                subjects.append(subject)
    return sorted(set(subjects))


def _pair_id(kind: str, left: str, right: str = "") -> str:
    material = f"{kind}|{left}|{right}"
    return hashlib.sha256(material.encode("utf-8")).hexdigest()[:20]


def _allocate(counts: dict[str, int], total: int) -> dict[str, int]:
    names = [name for name, count in counts.items() if count >= 2]
    available = {name: counts[name] * (counts[name] - 1) for name in names}
    weight = sum(counts[name] for name in names)
    raw = {name: total * counts[name] / weight for name in names}
    assigned = {name: min(available[name], int(raw[name])) for name in names}
    leftover = total - sum(assigned.values())
    for name in sorted(names, key=lambda item: (-(raw[item] - assigned[item]), item)):
        room = available[name] - assigned[name]
        take = min(room, leftover)
        assigned[name] += take
        leftover -= take
        if leftover == 0:
            break
    if leftover:
        raise ValueError("not enough same-split subject pairs")
    return assigned


def _sample_split(subjects: list[str], count: int, rng: random.Random) -> list[tuple[str, str]]:
    chosen = []
    seen = set()
    while len(chosen) < count:
        query, candidate = rng.sample(subjects, 2)
        key = (query, candidate)
        if key in seen:
            continue
        seen.add(key)
        chosen.append(key)
    return chosen


def build_queue(subjects: list[str], seed: int = SEED, splits: dict[str, str] | None = None,
                lesions: dict[str, dict] | None = None) -> tuple[dict, dict]:
    if len(subjects) < 2:
        raise ValueError("at least two eligible subjects are required")
    rng = random.Random(seed)
    lesion_mode = splits is not None or lesions is not None
    if lesion_mode and (splits is None or lesions is None):
        raise ValueError("lesion binding requires both splits and lesions")
    chosen = []
    if lesion_mode:
        grouped: dict[str, list[str]] = {}
        for subject in subjects:
            if subject not in splits or subject not in lesions:
                continue
            grouped.setdefault(splits[subject], []).append(subject)
        allocation = _allocate({name: len(group) for name, group in grouped.items()}, PAIR_COUNT)
        for name, count in allocation.items():
            for query, candidate in _sample_split(grouped[name], count, rng):
                chosen.append((query, candidate, name))
    else:
        for query, candidate in _sample_split(subjects, PAIR_COUNT, rng):
            chosen.append((query, candidate, None))
    pairs = []
    private_pairs = {}
    for query, candidate, split_name in chosen:
        pair_id = _pair_id("imaging-relevance-v1", query, candidate)
        public_pair = {
            "pairId": pair_id,
            "relevance": None,
            "labelStatus": "PENDING_CLINICAL_ADJUDICATION",
        }
        private_pair = {"querySubjectId": query, "candidateSubjectId": candidate}
        if split_name is not None:
            query_lesion = lesions[query]
            candidate_lesion = lesions[candidate]
            public_pair["split"] = split_name
            public_pair["queryLesionRef"] = query_lesion["annotationId"]
            public_pair["candidateLesionRef"] = candidate_lesion["annotationId"]
            private_pair.update({
                "split": split_name,
                "queryLesion": query_lesion,
                "candidateLesion": candidate_lesion,
            })
        pairs.append(public_pair)
        private_pairs[pair_id] = private_pair
    pairs.sort(key=lambda item: item["pairId"])
    repeats = []
    private_repeats = {}
    for pair in pairs[:REPEAT_COUNT]:
        repeat_id = _pair_id("imaging-relevance-repeat-v1", pair["pairId"])
        repeats.append({
            "pairId": repeat_id,
            "repeatOf": pair["pairId"],
            "relevance": None,
            "labelStatus": "PENDING_CLINICAL_ADJUDICATION",
            "minimumIntervalDays": 7,
            "annotatedAt": None,
            "reason": "至少间隔 7 天后再做重复标注",
        })
        private_repeats[repeat_id] = {"repeatOf": pair["pairId"]}
    if lesion_mode:
        bound = [subject for subject in subjects if subject in splits and subject in lesions]
        grain = "LESION_TO_LESION"
        note = "同一患者划分内的病灶对。每名患者使用体素数最大的已匹配 SEG 病灶。相关性仍为空，未使用读者恶性评分。"
        split_counts = {}
        for _query, _candidate, split_name in chosen:
            split_counts[split_name] = split_counts.get(split_name, 0) + 1
    else:
        bound = list(subjects)
        grain = "PATIENT_SERIES_PENDING_LESION_ROI"
        note = "患者系列级待审候选。未绑定病灶框，未使用读者恶性评分，不能计算检索或检测指标。"
        split_counts = None
    public = {
        "schema": "lidc-relevance-review-queue-v1",
        "clinicalUse": False,
        "clinicalEvaluation": False,
        "labelStatus": "PENDING_CLINICAL_ADJUDICATION",
        "pairGrain": grain,
        "metrics": "UNSCORABLE",
        "eligiblePatientCount": len(bound),
        "note": note,
        "pairs": pairs,
        "repeatAnnotations": repeats,
    }
    if split_counts is not None:
        public["splitPairCounts"] = split_counts
    private = {
        "schema": "imaging-relevance-pair-key-v1",
        "clinicalUse": False,
        "seed": seed,
        "pairs": private_pairs,
        "repeatAnnotations": private_repeats,
    }
    return public, private


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--private-output", type=Path)
    parser.add_argument("--splits", type=Path)
    parser.add_argument("--lesions", type=Path)
    args = parser.parse_args()
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    split_map = None
    lesion_map = None
    if args.splits or args.lesions:
        loaded_splits = json.loads(args.splits.read_text(encoding="utf-8"))
        split_map = loaded_splits["partitions"]
        loaded_lesions = json.loads(args.lesions.read_text(encoding="utf-8"))
        lesion_map = {item["patientId"]: item for item in loaded_lesions["lesions"]}
    public, private = build_queue(eligible_subjects(catalog), splits=split_map, lesions=lesion_map)
    if args.splits:
        import hashlib
        public["patientSplit"] = {
            "schema": "lidc-patient-splits-v1",
            "sha256": hashlib.sha256(args.splits.read_bytes()).hexdigest(),
            "counts": {"gallery": 210, "development": 45, "test": 45},
        }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(public, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    if args.private_output:
        args.private_output.parent.mkdir(parents=True, exist_ok=True)
        args.private_output.write_text(json.dumps(private, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "pairs": len(public["pairs"]),
        "repeatAnnotations": len(public["repeatAnnotations"]),
        "eligiblePatientCount": public["eligiblePatientCount"],
        "metrics": public["metrics"],
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
