"""Immutable FAISS snapshots plus immediate evidence revocation. Never index clinical archives implicitly."""
import json
import os
import sqlite3
import threading
import uuid
import time
from contextlib import nullcontext
from pathlib import Path

import faiss
import numpy as np

from .algorithms import (PIPELINE_VERSION, RRF_K, normalized, weighted_rrf, crops,
                         retrieval_weight, retrieval_query, position_prior, has_query_attributes,
                         size_ranking, anatomy_ranking, morphology_ranking,
                         normalize_channel_weights, channel_agreement)
from .learned_fusion import LearnedFusion, feature_matrix
from .models import ImageEncoder, Reranker, manifest

RETRIEVAL_VERSION = "confidence-structured-rrf-textgated-v4"
SEARCH_TARGET = 50
SEARCH_INITIAL_K = max(SEARCH_TARGET, int(os.environ.get("LESION_SEARCH_INITIAL_K", "256")))
# These are relative weights. They are normalized after unavailable channels are removed.
CHANNEL_WEIGHTS = {
    "image": float(os.environ.get("LESION_IMAGE_RRF_WEIGHT", "1.0")),
    "size": float(os.environ.get("LESION_SIZE_RRF_WEIGHT", ".5")),
    "anatomy": float(os.environ.get("LESION_ANATOMY_RRF_WEIGHT", ".4")),
    "morphology": float(os.environ.get("LESION_MORPHOLOGY_RRF_WEIGHT", ".6")),
    "text": float(os.environ.get("LESION_TEXT_RRF_WEIGHT", ".5")),
}
REVIEW_CONFIDENCE_THRESHOLD = float(os.environ.get("LESION_REVIEW_CONFIDENCE_THRESHOLD", ".55"))
REVIEW_MARGIN_THRESHOLD = float(os.environ.get("LESION_REVIEW_MARGIN_THRESHOLD", ".02"))
REVIEW_AGREEMENT_THRESHOLD = float(os.environ.get("LESION_REVIEW_AGREEMENT_THRESHOLD", ".75"))
EVIDENCE_TYPES = {"RADIOLOGIST_RATING", "REPORT_DIAGNOSIS", "FOLLOW_UP", "PATHOLOGY"}


class Corpus:
    def __init__(self, root):
        self.root = Path(root)
        self._snapshot_lock = threading.RLock()
        self._snapshot_cache = None
        self._fusion_cache = None
        self.root.mkdir(parents=True, exist_ok=True)
        with self.db() as db:
            db.execute("CREATE TABLE IF NOT EXISTS evidence(id TEXT PRIMARY KEY, enabled INTEGER NOT NULL, payload TEXT NOT NULL)")

    def db(self):
        return sqlite3.connect(self.root/"catalog.sqlite", timeout=30)

    def _current_snapshot(self):
        pointer = self.root/"current"
        if not pointer.is_file():
            return None
        snapshot = pointer.read_text(encoding="utf-8").strip()
        if not snapshot.isalnum():
            raise ValueError("当前索引指针无效")
        return snapshot

    def _load_snapshot(self, snapshot, *, with_index=False, with_baseline=False):
        directory = self.root/snapshot
        records_path = directory/"records.json"
        index_path = directory/"index.faiss"
        if not records_path.is_file() or not index_path.is_file():
            raise ValueError("当前索引快照不完整")
        baseline_path = directory / "baseline.index.faiss"
        cache_key = (snapshot, records_path.stat().st_mtime_ns, index_path.stat().st_mtime_ns,
                     baseline_path.stat().st_mtime_ns if baseline_path.is_file() else None)
        with self._snapshot_lock:
            cached = self._snapshot_cache
            if cached and cached["key"] == cache_key and (not with_index or cached["index"] is not None) \
                    and (not with_baseline or cached["baselineIndex"] is not None):
                return cached
            data = cached["data"] if cached and cached["key"] == cache_key else json.loads(records_path.read_text(encoding="utf-8"))
            index = cached["index"] if cached and cached["key"] == cache_key else None
            if with_index and index is None:
                index = faiss.read_index(str(index_path))
                if index.ntotal != len(data.get("records", [])):
                    raise ValueError("索引向量数与证据记录数不一致")
            baseline_index = cached["baselineIndex"] if cached and cached["key"] == cache_key else None
            if with_baseline:
                if not baseline_path.is_file():
                    raise ValueError("学习型融合需要 baseline.index.faiss，请重建 research-v2 索引")
                if baseline_index is None:
                    baseline_index = faiss.read_index(str(baseline_path))
                if baseline_index.ntotal != len(data.get("records", [])):
                    raise ValueError("baseline 索引向量数与证据记录数不一致")
            self._snapshot_cache = {"key": cache_key, "data": data, "index": index,
                                    "baselineIndex": baseline_index}
            return self._snapshot_cache

    def _learned_fusion(self, encoder_version):
        path = os.environ.get("LESION_LEARNED_FUSION_MODEL", "").strip()
        if not path:
            return None
        model_path = Path(path).resolve()
        if not model_path.is_file():
            raise ValueError("学习型融合模型文件不存在")
        cache_key = (str(model_path), model_path.stat().st_mtime_ns)
        if self._fusion_cache and self._fusion_cache[0] == cache_key:
            model = self._fusion_cache[1]
        else:
            model = LearnedFusion.load(model_path)
            self._fusion_cache = (cache_key, model)
        expected = f"+adapter-{model.adapter_revision}"
        if not encoder_version.endswith(expected) or model.base_encoder_revision not in encoder_version:
            raise ValueError("学习型融合模型与当前编码器版本不匹配")
        return model

    @staticmethod
    def _ranked_rows(scores, positions, records, eligible, limit):
        rows = []
        for score, position in zip(scores, positions):
            index = int(position)
            if index in eligible:
                rows.append({**records[index], "similarity": float(score)})
                if len(rows) == limit:
                    break
        return rows

    def ingest(self, rows):
        ids = set()
        for row in rows:
            required = ("evidenceId", "caseId", "historicalLesionId", "subjectId", "source", "version", "excerpt", "reviewedBy", "split", "matchedBy")
            if any(not row.get(k) for k in required) or row.get("evidenceType") not in EVIDENCE_TYPES:
                raise ValueError("病例缺少来源、证据类型、病灶匹配或审核记录")
            if row.get("association") != "LESION" or row["split"] != "retrieval" or row["evidenceId"] in ids:
                raise ValueError("仅允许病灶级已匹配证据进入检索集，不接受患者级诊断或测试集")
            if len(row["excerpt"]) > 32000:
                raise ValueError("单条证据过长，请保留出处并按语义拆分")
            ids.add(row["evidenceId"])
        # Encode every historical ROI using precisely the same pipeline as online queries.
        vectors, records = [], []
        with ImageEncoder() as encoder:
            for row in rows:
                meta = json.loads(Path(row["metadataPath"]).read_text(encoding="utf-8"))
                volume = np.load(row["volumePath"], allow_pickle=False)
                images = crops(volume, row["box"], meta["spacing"])
                vector = encoder.encode_lesion(images)
                record = {k: v for k, v in row.items() if k not in {"volumePath", "metadataPath"}}
                record["roiImage"] = images[len(images)//2]["context"]
                vectors.append(vector)
                records.append(record)
        # The adapter changes the vector-space identity. Persist the effective
        # version so baseline and adapted snapshots cannot be mixed.
        return self.publish(records, vectors, encoder.version)

    def publish(self, rows, vectors, encoder_version):
        if not rows or len(rows) != len(vectors):
            raise ValueError("索引必须包含对应的病例与向量")
        snapshot = uuid.uuid4().hex
        directory = self.root/snapshot
        directory.mkdir()
        matrix = normalized(vectors).astype(np.float32)
        index = faiss.IndexFlatIP(matrix.shape[1])
        index.add(matrix)
        faiss.write_index(index, str(directory/"index.faiss"))
        data = {"snapshot": snapshot, "pipeline": PIPELINE_VERSION, "encoder": encoder_version,
                "retrieval": {"version": RETRIEVAL_VERSION, "rrfK": RRF_K,
                               "channelWeights": CHANNEL_WEIGHTS}, "records": rows}
        (directory/"records.json").write_text(json.dumps(data), encoding="utf-8")
        with self.db() as db:
            for row in rows:
                old = db.execute("SELECT payload FROM evidence WHERE id=?", (row["evidenceId"],)).fetchone()
                payload = json.dumps(row, sort_keys=True)
                if old and old[0] != payload:
                    raise ValueError("已存在的证据 ID 内容不同；修订必须使用新版本 ID")
                db.execute("INSERT OR IGNORE INTO evidence VALUES (?,1,?)", (row["evidenceId"], payload))
        self.activate(snapshot)
        return snapshot

    def activate(self, snapshot):
        if not snapshot.isalnum() or not (self.root/snapshot/"index.faiss").is_file():
            raise ValueError("索引版本不存在")
        staging = self.root/f".current-{uuid.uuid4().hex}"
        staging.write_text(snapshot, encoding="utf-8")
        os.replace(staging, self.root/"current")

    def revoke(self, evidence_id):
        with self.db() as db:
            db.execute("UPDATE evidence SET enabled=0 WHERE id=?", (evidence_id,))

    def valid(self, ids):
        with self.db() as db:
            enabled = {r[0] for r in db.execute("SELECT id FROM evidence WHERE enabled=1")}
        return set(ids).issubset(enabled)

    def evidence_image(self, evidence_id):
        """Return an image for one enabled evidence ID, never a caller-supplied path."""
        with self.db() as db:
            enabled = db.execute("SELECT enabled FROM evidence WHERE id=?", (evidence_id,)).fetchone()
        if not enabled or not enabled[0]:
            return None
        snapshot = self._current_snapshot()
        if snapshot is None:
            return None
        data = self._load_snapshot(snapshot)["data"]
        row = next((item for item in data.get("records", []) if item.get("evidenceId") == evidence_id), None)
        image = row.get("roiImage") if row else None
        return image if isinstance(image, str) and image.startswith("data:image/") else None

    def search(self, lesions, vectors, encoder_version, excluded_subjects=(), baseline_vectors=None):
        started = time.monotonic()
        if len(lesions) != len(vectors):
            raise ValueError("病灶和向量数量不匹配")
        learned_model = self._learned_fusion(encoder_version)
        if learned_model is not None:
            if baseline_vectors is None or len(baseline_vectors) != len(vectors):
                raise ValueError("学习型融合需要 baseline 查询向量")
        weights = [retrieval_weight(lesion) for lesion in lesions]
        low_confidence = [{"lesionId": l["lesionId"], "sizeMm": l.get("sizeMm"),
                           "confidence": l.get("confidence"), "reason": "SIZE_LT_2MM_AND_CONFIDENCE_LT_0_5"}
                          for l, w in zip(lesions, weights) if w is None]
        matches = [{"lesionId": l["lesionId"], "cases": [], "positionPrior": position_prior([]),
                    "rankingMethod": RETRIEVAL_VERSION, "channelContributions": {},
                    "retrievalConfidence": 0.0, "abstainReason": "LOW_CONFIDENCE_FINDING" if w is None else "NO_MATCH",
                    "evidenceStatus": "LOW_CONFIDENCE_FINDING" if w is None else "NO_MATCH",
                    "retrievalStatus": "LOW_CONFIDENCE_FINDING" if w is None else "NO_MATCH"}
                   for l, w in zip(lesions, weights)]
        empty = {"status": "NO_MATCH", "snapshot": None, "matches": matches, "caseRanking": [],
                 "lowConfidenceFindings": low_confidence, "retrievalVersion": RETRIEVAL_VERSION,
                 "pipeline": PIPELINE_VERSION, "rrfK": RRF_K}
        snapshot = self._current_snapshot()
        if snapshot is None:
            return empty
        data = self._load_snapshot(snapshot)["data"]
        if data["pipeline"] != PIPELINE_VERSION or data["encoder"] != encoder_version:
            raise ValueError("图像编码或预处理版本不匹配，需要重建索引")
        empty["snapshot"] = snapshot
        if not lesions or all(w is None for w in weights):
            return empty
        with self.db() as db:
            enabled = {r[0] for r in db.execute("SELECT id FROM evidence WHERE enabled=1")}
        # Filter BEFORE Top-K. Small exact baseline can enumerate all rows without ANN leakage.
        eligible = {i for i, r in enumerate(data["records"]) if r["evidenceId"] in enabled
                    and r["subjectId"] not in excluded_subjects and r["split"] == "retrieval"}
        if not eligible:
            empty["timings"] = {"faissSeconds": 0.0, "rerankingSeconds": 0.0, "faissSearchK": 0}
            return empty
        snapshot_data = self._load_snapshot(snapshot, with_index=True,
                                            with_baseline=learned_model is not None)
        index = snapshot_data["index"]
        baseline_index = snapshot_data["baselineIndex"]
        if learned_model is not None and index.d != baseline_index.d:
            raise ValueError("学习型融合的 baseline 与 adapter 索引维度不一致")
        candidates, global_lists = [], []
        query_vectors = normalized(vectors).astype(np.float32)
        # Filtering happens after FAISS, so the stopping point must account for how
        # many records can still be returned. Otherwise a heavily excluded corpus
        # needlessly expands the search window to the full index.
        eligible_target = min(SEARCH_TARGET, len(eligible))
        if eligible_target:
            search_k = min(index.ntotal, SEARCH_INITIAL_K)
            scores, positions = index.search(query_vectors, search_k)
            baseline_scores = baseline_positions = None
            if learned_model is not None:
                baseline_query_vectors = normalized(baseline_vectors).astype(np.float32)
                baseline_scores, baseline_positions = baseline_index.search(baseline_query_vectors, search_k)
            ranked_by_lesion = [self._ranked_rows(row_scores, row_positions, data["records"], eligible, eligible_target)
                                for row_scores, row_positions in zip(scores, positions)]
            active_count = sum(weight is not None for weight in weights)
            while active_count and search_k < index.ntotal and any(
                    len(rows) < eligible_target for rows, weight in zip(ranked_by_lesion, weights) if weight is not None):
                search_k = min(index.ntotal, max(search_k + 1, search_k * 2))
                scores, positions = index.search(query_vectors, search_k)
                if learned_model is not None:
                    baseline_scores, baseline_positions = baseline_index.search(baseline_query_vectors, search_k)
                ranked_by_lesion = [self._ranked_rows(row_scores, row_positions, data["records"], eligible, eligible_target)
                                    for row_scores, row_positions in zip(scores, positions)]
        else:
            search_k = 0
            scores = np.empty((len(lesions), 0), dtype=np.float32)
            positions = np.empty((len(lesions), 0), dtype=np.int64)
        for row_no, (lesion, weight, distances, indices) in enumerate(zip(lesions, weights, scores, positions)):
            if weight is None:
                candidates.append({"lesion": lesion, "weight": weight, "rankings": {}, "rows": [], "fused": []})
                continue
            ranked = self._ranked_rows(distances, indices, data["records"], eligible, SEARCH_TARGET)
            if learned_model is not None:
                base_by_position = {int(position): float(score)
                                    for score, position in zip(baseline_scores[row_no], baseline_positions[row_no])}
                for row in ranked:
                    position = next((i for i, record in enumerate(data["records"])
                                     if record["caseId"] == row["caseId"]), None)
                    if position is None:
                        raise ValueError("融合候选缺少索引位置")
                    if position not in base_by_position:
                        base_by_position[position] = float(
                            np.dot(baseline_query_vectors[row_no], baseline_index.reconstruct(position)))
                    row["baselineSimilarity"] = base_by_position[position]
            candidates.append({"lesion": lesion, "weight": weight, "rankings": {"image": ranked},
                               "rows": ranked, "fused": []})

        # Build every optional channel over the same image-selected pool. This keeps
        # the v4 comparison fair and makes missing fields neutral.
        rerank_started = time.monotonic()
        textual = [bool(info["rankings"] and has_query_attributes(info["lesion"])) for info in candidates]
        learned_lists = []
        with (Reranker() if any(textual) else nullcontext()) as reranker:
            for info, use_text in zip(candidates, textual):
                lesion, ranked = info["lesion"], info["rows"]
                if not ranked:
                    continue
                rankings = info["rankings"]
                if lesion.get("sizeMm") is not None:
                    rankings["size"] = size_ranking(lesion["sizeMm"], ranked)
                if lesion.get("anatomy"):
                    anatomy = anatomy_ranking(lesion["anatomy"], ranked)
                    if anatomy:
                        rankings["anatomy"] = anatomy
                morphology = morphology_ranking(lesion.get("morphology"), ranked)
                if morphology:
                    rankings["morphology"] = morphology
                if use_text:
                    query = retrieval_query(lesion)
                    rankings["text"] = sorted(
                        [{**r, "rerankScore": reranker.score(query, r["excerpt"])} for r in ranked],
                        key=lambda r: (-r["rerankScore"], str(r["caseId"])))
                if learned_model is not None:
                    adapter_scores = np.asarray([row["similarity"] for row in ranked], dtype=np.float32)
                    baseline_scores_for_rows = np.asarray([row.get("baselineSimilarity", 0.0) for row in ranked], dtype=np.float32)
                    order = np.argsort(-adapter_scores, kind="stable")
                    gap = float(adapter_scores[order[0]] - adapter_scores[order[1]]) if len(order) > 1 else 0.0
                    features = feature_matrix(lesion, ranked, baseline_scores_for_rows, adapter_scores, gap,
                                              learned_model.feature_names)
                    probabilities = learned_model.predict(features)
                    learned_rows = []
                    for row, probability in zip(ranked, probabilities):
                        learned_row = dict(row)
                        learned_row["learnedFusionScore"] = float(probability)
                        learned_row["score"] = float(probability)
                        learned_rows.append(learned_row)
                    learned_rows.sort(key=lambda row: (-row["learnedFusionScore"], str(row["caseId"])))
                    info["fusedRows"] = learned_rows
                    learned_lists.append((info["weight"], learned_rows))
                    info["learnedFusionFeatures"] = features
                    info["channelWeights"] = normalize_channel_weights(CHANNEL_WEIGHTS, rankings.keys())
                    continue
                active = normalize_channel_weights(CHANNEL_WEIGHTS, rankings.keys())
                info["channelWeights"] = active
                info["fused"] = weighted_rrf([(active[name], rankings[name]) for name in active], RRF_K)
                rows_by_id = {row["caseId"]: row for row in ranked}
                ranks = {name: {row["caseId"]: rank for rank, row in enumerate(rows, 1)}
                         for name, rows in rankings.items()}
                for fused in info["fused"]:
                    case_id = fused["caseId"]
                    row = dict(rows_by_id[case_id])
                    row["score"] = fused["score"]
                    row["rerankScore"] = row.get("rerankScore")
                    row["channelContributions"] = {
                        name: {"rank": ranks[name].get(case_id), "weight": active[name],
                               "rrfContribution": active[name]/(RRF_K+ranks[name][case_id])
                               if case_id in ranks[name] else 0.0}
                        for name in active
                    }
                    info.setdefault("fusedRows", []).append(row)
                global_lists.extend((info["weight"]*active[name], rankings[name]) for name in active)

        if learned_model is not None:
            learned_scores = {}
            for lesion_weight, rows in learned_lists:
                for row in rows:
                    learned_scores[row["caseId"]] = learned_scores.get(row["caseId"], 0.0) + lesion_weight * row["learnedFusionScore"]
            case_ranking = [{"caseId": case_id, "score": score}
                            for case_id, score in sorted(learned_scores.items(), key=lambda item: (-item[1], item[0]))]
        else:
            case_ranking = weighted_rrf(global_lists, RRF_K)
        fused_cases = {r["caseId"] for r in case_ranking[:20]}
        for match, info in zip(matches, candidates):
            fused_rows = [row for row in info.get("fusedRows", []) if row["caseId"] in fused_cases]
            fused_rows.sort(key=lambda row: (-row["score"], str(row["caseId"])))
            selected = fused_rows[:3]
            if not selected:
                continue
            rankings = info.get("rankings", {})
            active = info.get("channelWeights", {})
            top_score = fused_rows[0]["score"]
            second_score = fused_rows[1]["score"] if len(fused_rows) > 1 else 0.0
            margin = (top_score-second_score)/top_score if top_score else 0.0
            similarity = float(next((row["similarity"] for row in rankings.get("image", [])
                                     if row["caseId"] == fused_rows[0]["caseId"]), 0.0))
            similarity_confidence = max(0.0, min(1.0, (similarity+1.0)/2.0))
            agreement = channel_agreement(rankings)
            confidence = max(0.0, min(1.0, .4*agreement + .35*min(1.0, margin*10) + .25*similarity_confidence))
            reasons = []
            if len(active) <= 1:
                reasons.append("QUERY_ATTRIBUTES_INSUFFICIENT")
            if len(active) > 1 and agreement < REVIEW_AGREEMENT_THRESHOLD:
                reasons.append("CHANNEL_DISAGREEMENT")
            if len(fused_rows) > 1 and margin < REVIEW_MARGIN_THRESHOLD:
                reasons.append("TOP_RANK_MARGIN_LOW")
            if confidence < REVIEW_CONFIDENCE_THRESHOLD:
                reasons.append("LOW_FUSION_CONFIDENCE")
            status = "REVIEW_REQUIRED" if reasons else "MATCHED"
            contribution_summary = {
                name: {"weight": active[name], "rankedCaseIds": [row["caseId"] for row in rows],
                       "topCaseId": rows[0]["caseId"] if rows else None}
                for name, rows in rankings.items() if rows
            }
            if learned_model is not None:
                contribution_summary["learnedFusion"] = {
                    "modelRevision": learned_model.revision,
                    "featureNames": list(learned_model.feature_names),
                    "scores": [{"caseId": row["caseId"], "score": row["learnedFusionScore"]}
                               for row in info.get("fusedRows", [])[:10]],
                }
            match.update(cases=selected, positionPrior=position_prior(selected),
                         rankingMethod=learned_model.ranking_method if learned_model else RETRIEVAL_VERSION,
                         channelContributions=contribution_summary,
                         retrievalConfidence=round(confidence, 6),
                         abstainReason="|".join(reasons) if reasons else None,
                         evidenceStatus=status, retrievalStatus=status)
        status = "NO_MATCH"
        if any(m["retrievalStatus"] == "REVIEW_REQUIRED" for m in matches):
            status = "REVIEW_REQUIRED"
        elif any(m["cases"] for m in matches):
            status = "MATCHED"
        return {"status": status, "snapshot": snapshot,
                "matches": matches, "caseRanking": case_ranking, "pipeline": PIPELINE_VERSION,
                "fusedCandidateCaseIds": [r["caseId"] for r in case_ranking[:20]],
                "lowConfidenceFindings": low_confidence, "retrievalVersion": RETRIEVAL_VERSION, "rrfK": RRF_K,
                "timings": {"faissSeconds": rerank_started-started, "rerankingSeconds": time.monotonic()-rerank_started,
                            "faissSearchK": search_k}}
