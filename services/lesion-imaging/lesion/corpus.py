"""Immutable FAISS snapshots plus immediate evidence revocation. Never index clinical archives implicitly."""
import json
import os
import sqlite3
import uuid
import time
from pathlib import Path

import faiss
import numpy as np

from .algorithms import (PIPELINE_VERSION, normalized, weighted_rrf, fuse, crops,
                         retrieval_weight, retrieval_query, position_prior)
from .models import ImageEncoder, Reranker, manifest

EVIDENCE_TYPES = {"RADIOLOGIST_RATING", "REPORT_DIAGNOSIS", "FOLLOW_UP", "PATHOLOGY"}


class Corpus:
    def __init__(self, root):
        self.root = Path(root)
        self.root.mkdir(parents=True, exist_ok=True)
        with self.db() as db:
            db.execute("CREATE TABLE IF NOT EXISTS evidence(id TEXT PRIMARY KEY, enabled INTEGER NOT NULL, payload TEXT NOT NULL)")

    def db(self):
        return sqlite3.connect(self.root/"catalog.sqlite", timeout=30)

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
                vector = fuse(encoder.encode([r["tight"] for r in images]), encoder.encode([r["context"] for r in images]))
                record = {k: v for k, v in row.items() if k not in {"volumePath", "metadataPath"}}
                record["roiImage"] = images[len(images)//2]["context"]
                vectors.append(vector)
                records.append(record)
        return self.publish(records, vectors, manifest()["encoder"]["revision"])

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
        data = {"snapshot": snapshot, "pipeline": PIPELINE_VERSION, "encoder": encoder_version, "records": rows}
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

    def search(self, lesions, vectors, encoder_version, excluded_subjects=()):
        started = time.monotonic()
        if len(lesions) != len(vectors):
            raise ValueError("病灶和向量数量不匹配")
        weights = [retrieval_weight(lesion) for lesion in lesions]
        low_confidence = [{"lesionId": l["lesionId"], "sizeMm": l["sizeMm"],
                           "confidence": l["confidence"], "reason": "SIZE_LT_2MM_AND_CONFIDENCE_LT_0_5"}
                          for l, w in zip(lesions, weights) if w is None]
        matches = [{"lesionId": l["lesionId"], "cases": [], "positionPrior": position_prior([]),
                    "retrievalStatus": "LOW_CONFIDENCE_FINDING" if w is None else "NO_MATCH"}
                   for l, w in zip(lesions, weights)]
        empty = {"status": "NO_MATCH", "snapshot": None, "matches": matches, "caseRanking": [],
                 "lowConfidenceFindings": low_confidence, "retrievalVersion": "confidence-rrf-top20-v1"}
        if not (self.root/"current").exists():
            return empty
        snapshot = (self.root/"current").read_text(encoding="utf-8")
        data = json.loads((self.root/snapshot/"records.json").read_text(encoding="utf-8"))
        if data["pipeline"] != PIPELINE_VERSION or data["encoder"] != encoder_version:
            raise ValueError("图像编码或预处理版本不匹配，需要重建索引")
        empty["snapshot"] = snapshot
        if not lesions or all(w is None for w in weights):
            return empty
        index = faiss.read_index(str(self.root/snapshot/"index.faiss"))
        with self.db() as db:
            enabled = {r[0] for r in db.execute("SELECT id FROM evidence WHERE enabled=1")}
        # Filter BEFORE Top-K. Small exact baseline can enumerate all rows without ANN leakage.
        eligible = {i for i, r in enumerate(data["records"]) if r["evidenceId"] in enabled
                    and r["subjectId"] not in excluded_subjects and r["split"] == "retrieval"}
        lists, candidates = [], []
        scores, positions = index.search(normalized(vectors).astype(np.float32), index.ntotal)
        for lesion, weight, distances, indices in zip(lesions, weights, scores, positions):
            if weight is None:
                candidates.append((lesion, []))
                continue
            rows = [{**data["records"][int(i)], "similarity": float(s)} for s, i in zip(distances, indices) if i in eligible][:50]
            lists.append((weight, rows))
            candidates.append((lesion, rows))
        case_ranking = weighted_rrf(lists)
        fused_cases = {r["caseId"] for r in case_ranking[:20]}
        # Keep each lesion's own visual candidates, but use the shared RRF pool before BGE.
        pooled = []
        for lesion, rows in candidates:
            seen, unique = set(), []
            for row in rows:
                if row["caseId"] in fused_cases and row["caseId"] not in seen:
                    unique.append(row)
                    seen.add(row["caseId"])
            pooled.append((lesion, unique))
        candidates = pooled
        retrieved_at = time.monotonic()
        if any(rows for _, rows in candidates):
            with Reranker() as reranker:
                for match, (lesion, rows) in zip(matches, candidates):
                    query = retrieval_query(lesion)
                    ranked = sorted([{**r, "rerankScore": reranker.score(query, r["excerpt"])} for r in rows], key=lambda r: -r["rerankScore"])
                    seen, selected = set(), []
                    for r in ranked:
                        if r["caseId"] not in seen:
                            selected.append(r)
                            seen.add(r["caseId"])
                        if len(selected) == 3:
                            break
                    match.update(cases=selected, positionPrior=position_prior(selected))
                    if selected:
                        match["retrievalStatus"] = "MATCHED"
        return {"status": "MATCHED" if any(m["cases"] for m in matches) else "NO_MATCH", "snapshot": snapshot,
                "matches": matches, "caseRanking": case_ranking, "pipeline": PIPELINE_VERSION,
                "fusedCandidateCaseIds": [r["caseId"] for r in case_ranking[:20]],
                "lowConfidenceFindings": low_confidence, "retrievalVersion": "confidence-rrf-top20-v1",
                "timings": {"faissSeconds": retrieved_at-started, "rerankingSeconds": time.monotonic()-retrieved_at}}
