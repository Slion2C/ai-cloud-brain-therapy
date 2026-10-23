"""Patient-isolated, relevance-labelled retrieval evaluation.

The evaluator intentionally works on exported retrieval rows.  It never loads a
patient archive or quietly changes the active FAISS snapshot.  A run contains
the image similarity and (when available) BGE score for every candidate.  The
same rows can therefore be compared with image-only, BGE-only and rank-fused
ordering without recalculating model outputs.

The labels are data-set facts, not a clinical threshold.  A data set may carry
technical identity labels while clinical adjudication is still pending; the
report keeps that status visible and does not turn it into a SOTA claim.
"""

from __future__ import annotations

import math
import random
from collections import defaultdict
from collections.abc import Iterable, Mapping
from typing import Any


METHODS = ("image", "size", "bge", "joint", "v4")
SCHEMA = "lesion-rag-evaluation-v1"
RUN_SCHEMA = "lesion-rag-ranking-run-v1"


def _text(value: Any, field: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{field} 必须是非空字符串")
    return value


def _number(value: Any, field: str) -> float:
    try:
        number = float(value)
    except (TypeError, ValueError) as exc:
        raise ValueError(f"{field} 必须是有限数字") from exc
    if not math.isfinite(number):
        raise ValueError(f"{field} 必须是有限数字")
    return number


def _case_subjects(dataset: Mapping[str, Any]) -> dict[str, str]:
    cases = dataset.get("candidateCases")
    if not isinstance(cases, list) or not cases:
        raise ValueError("评价集必须包含非空 candidateCases")
    result: dict[str, str] = {}
    for index, case in enumerate(cases):
        if not isinstance(case, Mapping):
            raise ValueError(f"candidateCases[{index}] 格式无效")
        case_id = _text(case.get("caseId"), f"candidateCases[{index}].caseId")
        subject_id = _text(case.get("subjectId"), f"candidateCases[{index}].subjectId")
        old_subject = result.get(case_id)
        if old_subject is not None and old_subject != subject_id:
            raise ValueError(f"病例 {case_id} 关联了多个 subjectId")
        if case_id in result:
            raise ValueError(f"candidateCases 存在重复 caseId: {case_id}")
        result[case_id] = subject_id
    return result


def validate_dataset(dataset: Mapping[str, Any]) -> dict[str, str]:
    """Validate a patient-isolated evaluation set and return case subjects."""

    if dataset.get("schema") != SCHEMA:
        raise ValueError(f"评价集 schema 必须为 {SCHEMA}")
    subjects = _case_subjects(dataset)
    queries = dataset.get("queries")
    if not isinstance(queries, list) or not queries:
        raise ValueError("评价集必须包含非空 queries")
    query_ids: set[str] = set()
    for index, query in enumerate(queries):
        if not isinstance(query, Mapping):
            raise ValueError(f"queries[{index}] 格式无效")
        query_id = _text(query.get("queryId"), f"queries[{index}].queryId")
        if query_id in query_ids:
            raise ValueError(f"queryId 重复: {query_id}")
        query_ids.add(query_id)
        query_case = _text(query.get("queryCaseId"), f"queries[{index}].queryCaseId")
        query_subject = _text(query.get("querySubjectId"), f"queries[{index}].querySubjectId")
        if query_case not in subjects:
            raise ValueError(f"查询引用未知病例: {query_case}")
        if subjects[query_case] != query_subject:
            raise ValueError(f"查询病例与患者不一致: {query_id}")
        excluded = query.get("excludedSubjectIds")
        if not isinstance(excluded, list) or any(not isinstance(v, str) or not v for v in excluded):
            raise ValueError(f"queries[{index}].excludedSubjectIds 格式无效")
        if query_subject not in excluded:
            raise ValueError(f"查询患者必须在 excludedSubjectIds 中: {query_id}")
        labels = query.get("labels")
        if not isinstance(labels, list) or not labels:
            raise ValueError(f"queries[{index}] 必须包含 labels")
        labelled: set[str] = set()
        for label_index, label in enumerate(labels):
            if not isinstance(label, Mapping):
                raise ValueError(f"queries[{index}].labels[{label_index}] 格式无效")
            case_id = _text(label.get("caseId"), "label.caseId")
            if case_id not in subjects:
                raise ValueError(f"label 引用了未知病例: {case_id}")
            if case_id in labelled:
                raise ValueError(f"同一查询重复标注病例: {case_id}")
            labelled.add(case_id)
            relevance = _number(label.get("relevance"), "label.relevance")
            if relevance < 0 or relevance != int(relevance):
                raise ValueError("label.relevance 必须是非负整数")
            _text(label.get("labelSource"), "label.labelSource")
            _text(label.get("labelStatus"), "label.labelStatus")
        missing = set(subjects) - labelled
        if missing:
            raise ValueError(f"查询 {query_id} 缺少病例标注: {sorted(missing)}")
    return subjects


def _ordered(rows: Iterable[Mapping[str, Any]], method: str, rrf_k: int = 60,
             v4_channels: Mapping[str, Iterable[str]] | None = None,
             v4_weights: Mapping[str, float] | None = None,
             query_size_mm: float | None = None) -> list[dict[str, Any]]:
    if method not in METHODS:
        raise ValueError(f"未知排序方法: {method}")
    copied = [dict(row) for row in rows]
    seen: set[str] = set()
    for row in copied:
        case_id = _text(row.get("caseId"), "candidate.caseId")
        if case_id in seen:
            raise ValueError(f"一次查询中重复候选病例: {case_id}")
        seen.add(case_id)
        _number(row.get("similarity"), f"{case_id}.similarity")
        if method in ("bge", "joint"):
            _number(row.get("rerankScore"), f"{case_id}.rerankScore")
    image = sorted(copied, key=lambda row: (-float(row["similarity"]), str(row["caseId"])))
    if method == "image":
        return image
    if method == "size":
        # Size-only is a real baseline only when the run exports a measured
        # query/candidate diameter (or an explicit sizeDistance). Missing
        # measurements stay unscorable instead of being guessed from a box.
        ranked = []
        for row in copied:
            distance = row.get("sizeDistance")
            if distance is None:
                candidate_size = row.get("sizeMm")
                if query_size_mm is None or candidate_size is None:
                    raise ValueError("SIZE_SCORE_NOT_EXPORTED")
                distance = abs(_number(candidate_size, f"{row['caseId']}.sizeMm") - query_size_mm)
            row["sizeDistance"] = _number(distance, f"{row['caseId']}.sizeDistance")
            ranked.append(row)
        return sorted(ranked, key=lambda row: (float(row["sizeDistance"]), str(row["caseId"])))
    bge = sorted(copied, key=lambda row: (-float(row["rerankScore"]), str(row["caseId"])))
    if method == "bge":
        return bge
    if method == "v4":
        # The online service exports channel rank lists so this evaluator does
        # not reconstruct attributes from free text or silently score missing data.
        if all(row.get("v4Score") is not None for row in copied):
            return sorted(copied, key=lambda row: (-float(row["v4Score"]), str(row["caseId"])))
        if not isinstance(v4_channels, Mapping) or not v4_channels:
            raise ValueError("v4 评价需要运行结果提供 v4Channels 或 v4Score")
        by_id = {row["caseId"]: row for row in copied}
        score = defaultdict(float)
        for channel, order in v4_channels.items():
            if isinstance(order, (str, bytes)) or not isinstance(order, Iterable):
                raise ValueError(f"v4Channels.{channel} 格式无效")
            try:
                weight = float((v4_weights or {}).get(channel, 1.0))
            except (TypeError, ValueError) as exc:
                raise ValueError(f"v4Weights.{channel} 格式无效") from exc
            if not math.isfinite(weight) or weight <= 0:
                continue
            seen = set()
            for rank, case_id in enumerate(order, 1):
                if case_id in by_id and case_id not in seen:
                    score[case_id] += weight/(rrf_k+rank)
                    seen.add(case_id)
        if not score:
            raise ValueError("v4Channels 不包含当前候选池中的病例")
        return sorted((dict(by_id[case_id], v4Score=value) for case_id, value in score.items()),
                      key=lambda row: (-float(row["v4Score"]), str(row["caseId"])))
    if not isinstance(rrf_k, int) or rrf_k <= 0:
        raise ValueError("rrf_k 必须是正整数")
    image_rank = {row["caseId"]: rank for rank, row in enumerate(image, 1)}
    bge_rank = {row["caseId"]: rank for rank, row in enumerate(bge, 1)}
    for row in copied:
        row["jointScore"] = 1.0 / (rrf_k + image_rank[row["caseId"]]) + 1.0 / (rrf_k + bge_rank[row["caseId"]])
    return sorted(copied, key=lambda row: (-float(row["jointScore"]), str(row["caseId"])))


def _dcg(values: list[float]) -> float:
    return sum((2**value - 1) / math.log2(index + 2) for index, value in enumerate(values))


def _query_metrics(ranked: list[Mapping[str, Any]], labels: Mapping[str, float], k: int) -> dict[str, Any]:
    values = [max(0.0, float(labels.get(row["caseId"], 0))) for row in ranked]
    # The denominator is the eligible labelled gallery, including missed positives.
    relevant = sum(value > 0 for value in labels.values())
    if not relevant:
        return {f"recall@{k}": None, f"ndcg@{k}": None, "mrr": None, "scorable": False}
    top = values[:k]
    hits = sum(value > 0 for value in top)
    ideal = sorted(labels.values(), reverse=True)[:k]
    idcg = _dcg(ideal)
    first = next((index + 1 for index, value in enumerate(values) if value > 0), None)
    average_precision = 0.0
    hits_so_far = 0
    for index, value in enumerate(values, 1):
        if value > 0:
            hits_so_far += 1
            average_precision += hits_so_far / index
    average_precision /= relevant
    return {
        f"recall@{k}": hits / relevant,
        f"precision@{k}": hits / k,
        f"hitRate@{k}": float(hits > 0),
        f"ndcg@{k}": _dcg(top) / idcg if idcg else None,
        "mrr": 1 / first if first else 0.0,
        "averagePrecision": average_precision,
        "scorable": True,
    }


def _aggregate(metrics: list[Mapping[str, Any]], ks: tuple[int, ...]) -> dict[str, Any]:
    result: dict[str, Any] = {"scorableQueryCount": len(metrics)}
    for metric in ("recall", "precision", "hitRate", "ndcg"):
        for k in ks:
            key = f"{metric}@{k}"
            values = [float(item[key]) for item in metrics if item.get(key) is not None]
            result[key] = sum(values) / len(values) if values else None
    for key in ("mrr", "averagePrecision"):
        values = [float(item[key]) for item in metrics if item.get(key) is not None]
        result[key] = sum(values) / len(values) if values else None
    return result


def _bootstrap_ci(clustered: Mapping[str, list[Mapping[str, Any]]], ks: tuple[int, ...], *, samples: int, seed: int) -> dict[str, Any]:
    if not clustered or samples <= 0:
        return {}
    rng = random.Random(seed)
    patients = sorted(clustered)
    keys = [f"{metric}@{k}" for metric in ("recall", "precision", "hitRate", "ndcg") for k in ks]
    keys.extend(("mrr", "averagePrecision"))
    distributions = {key: [] for key in keys}
    for _ in range(samples):
        sample = [metric for _ in patients for metric in clustered[patients[rng.randrange(len(patients))]]]
        aggregate = _aggregate(sample, ks)
        for key in keys:
            if aggregate[key] is not None:
                distributions[key].append(float(aggregate[key]))
    interval: dict[str, Any] = {}
    for key, values in distributions.items():
        if not values:
            interval[key] = None
            continue
        values.sort()
        interval[key] = {
            "lower": values[max(0, int(0.025 * (len(values) - 1)))],
            "upper": values[min(len(values) - 1, int(0.975 * (len(values) - 1)))],
            "method": "patient-cluster bootstrap percentile",
            "samples": samples,
            "seed": seed,
        }
    return interval


def evaluate_run(dataset: Mapping[str, Any], run: Mapping[str, Any], *, ks: tuple[int, ...] = (1, 3, 5), rrf_k: int = 60, bootstrap_samples: int = 0, bootstrap_seed: int = 20260926) -> dict[str, Any]:
    """Evaluate one exported run after enforcing patient exclusion.

    Queries with no labelled positive left after patient exclusion are reported
    as unscorable.  They are retained in the output so a technical identity
    data set cannot accidentally look like a clinical benchmark.
    """

    if not ks or any(not isinstance(k, int) or k <= 0 for k in ks):
        raise ValueError("ks 必须包含正整数")
    if bootstrap_samples < 0:
        raise ValueError("bootstrap_samples 不能为负数")
    subjects = validate_dataset(dataset)
    if run.get("schema") != RUN_SCHEMA:
        raise ValueError(f"运行 schema 必须为 {RUN_SCHEMA}")
    run_queries = run.get("queries")
    if not isinstance(run_queries, list):
        raise ValueError("运行结果必须包含 queries")
    by_id = {q.get("queryId"): q for q in run_queries if isinstance(q, Mapping)}
    if len(by_id) != len(run_queries):
        raise ValueError("运行结果 queryId 缺失或重复")
    outputs = []
    for query in dataset["queries"]:
        query_id = query["queryId"]
        entry = by_id.get(query_id)
        if entry is None:
            raise ValueError(f"运行结果缺少查询: {query_id}")
        candidates = entry.get("candidates")
        if not isinstance(candidates, list):
            raise ValueError(f"运行结果 candidates 格式无效: {query_id}")
        excluded = set(query["excludedSubjectIds"])
        eligible = []
        excluded_count = 0
        for row in candidates:
            if not isinstance(row, Mapping):
                raise ValueError(f"候选格式无效: {query_id}")
            case_id = _text(row.get("caseId"), "candidate.caseId")
            if case_id not in subjects:
                raise ValueError(f"运行结果引用未知病例: {case_id}")
            subject_id = row.get("subjectId", subjects[case_id])
            if subject_id != subjects[case_id]:
                raise ValueError(f"病例 {case_id} 的 subjectId 与评价集不一致")
            if subject_id in excluded:
                excluded_count += 1
            else:
                eligible.append(row)
        eligible_labels = [label for label in query["labels"] if subjects[label["caseId"]] not in excluded]
        accepted_statuses = {"ADJUDICATED", "TECHNICAL", "TECHNICAL_IDENTITY_ONLY"}
        pending_labels = any(label["labelStatus"] not in accepted_statuses for label in eligible_labels)
        labels = {label["caseId"]: float(label["relevance"]) for label in eligible_labels}
        methods = {}
        query_size = query.get("querySizeMm", query.get("sizeMm"))
        if query_size is not None:
            query_size = _number(query_size, f"{query_id}.querySizeMm")
        for method in METHODS:
            method_metrics: dict[str, Any] = {}
            if method == "v4" and not entry.get("v4Channels") and not all(row.get("v4Score") is not None for row in eligible):
                method_metrics = {f"{metric}@{k}": None for metric in ("recall", "precision", "hitRate", "ndcg") for k in ks}
                method_metrics.update({"mrr": None, "averagePrecision": None, "scorable": False,
                                       "unscorableReason": "V4_RANKING_NOT_EXPORTED"})
                methods[method] = {"ranked": [], "metrics": method_metrics}
                continue
            try:
                ranked = _ordered(eligible, method, rrf_k, entry.get("v4Channels"), entry.get("v4Weights"), query_size)
            except ValueError as error:
                if str(error) != "SIZE_SCORE_NOT_EXPORTED":
                    raise
                method_metrics = {f"{metric}@{k}": None for metric in ("recall", "precision", "hitRate", "ndcg") for k in ks}
                method_metrics.update({"mrr": None, "scorable": False, "averagePrecision": None,
                                       "unscorableReason": "SIZE_SCORE_NOT_EXPORTED"})
                methods[method] = {"ranked": [], "metrics": method_metrics}
                continue
            for k in ks:
                if pending_labels:
                    method_metrics.update({f"recall@{k}": None, f"precision@{k}": None,
                                           f"hitRate@{k}": None, f"ndcg@{k}": None,
                                           "mrr": None, "scorable": False,
                                           "averagePrecision": None,
                                           "unscorableReason": "PENDING_RELEVANCE_LABELS"})
                else:
                    method_metrics.update(_query_metrics(ranked, labels, k))
            methods[method] = {"ranked": ranked, "metrics": method_metrics}
        # Optional exported rank lists make ablations reproducible without
        # silently rebuilding a model pipeline from unversioned local state.
        ablations = {}
        exported_ablations = entry.get("ablationRanks", {})
        if exported_ablations is not None:
            if not isinstance(exported_ablations, Mapping):
                raise ValueError(f"ablationRanks 格式无效: {query_id}")
            eligible_by_id = {row["caseId"]: row for row in eligible}
            for name, order in exported_ablations.items():
                if not isinstance(name, str) or not name.strip() or not isinstance(order, list):
                    raise ValueError(f"ablationRanks.{name} 格式无效")
                if set(order) != set(eligible_by_id) or len(order) != len(eligible_by_id) or len(set(order)) != len(order):
                    raise ValueError(f"ablationRanks.{name} 必须覆盖当前患者隔离后的全部候选且不得重复")
                ranked = [dict(eligible_by_id[case_id]) for case_id in order]
                ablation_metrics = {}
                for k in ks:
                    if pending_labels:
                        ablation_metrics.update({f"recall@{k}": None, f"precision@{k}": None,
                                                 f"hitRate@{k}": None, f"ndcg@{k}": None,
                                                 "mrr": None, "scorable": False,
                                                 "averagePrecision": None,
                                                 "unscorableReason": "PENDING_RELEVANCE_LABELS"})
                    else:
                        ablation_metrics.update(_query_metrics(ranked, labels, k))
                ablations[name] = {"ranked": ranked, "metrics": ablation_metrics}
        outputs.append({"queryId": query_id, "querySubjectId": query["querySubjectId"],
                        "excludedCandidateCount": excluded_count, "methods": methods, "ablations": ablations})

    summary: dict[str, Any] = {"queryCount": len(outputs), "patientIsolation": True, "rrfK": rrf_k,
                               "trainingOverlap": run.get("trainingOverlap", "UNKNOWN"),
                               "pipeline": run.get("pipeline", "UNSPECIFIED"), "methods": {}, "ablations": {}}
    for method in METHODS:
        scorable = [item["methods"][method]["metrics"] for item in outputs if item["methods"][method]["metrics"].get("scorable")]
        metrics = _aggregate(scorable, ks)
        if bootstrap_samples:
            clustered: dict[str, list[Mapping[str, Any]]] = {}
            for item in outputs:
                query_metrics = item["methods"][method]["metrics"]
                if query_metrics.get("scorable"):
                    clustered.setdefault(item["querySubjectId"], []).append(query_metrics)
            metrics["bootstrap95"] = _bootstrap_ci(clustered, ks, samples=bootstrap_samples, seed=bootstrap_seed)
        summary["methods"][method] = metrics
    ablation_names = sorted({name for item in outputs for name in item["ablations"]})
    for name in ablation_names:
        scorable = [item["ablations"][name]["metrics"] for item in outputs
                    if name in item["ablations"] and item["ablations"][name]["metrics"].get("scorable")]
        summary["ablations"][name] = _aggregate(scorable, ks)
        if bootstrap_samples:
            clustered = {}
            for item in outputs:
                if name not in item["ablations"]:
                    continue
                metrics = item["ablations"][name]["metrics"]
                if metrics.get("scorable"):
                    clustered.setdefault(item["querySubjectId"], []).append(metrics)
            summary["ablations"][name]["bootstrap95"] = _bootstrap_ci(clustered, ks, samples=bootstrap_samples, seed=bootstrap_seed)
    return {"schema": "lesion-rag-ranking-report-v1", "summary": summary, "queries": outputs}
