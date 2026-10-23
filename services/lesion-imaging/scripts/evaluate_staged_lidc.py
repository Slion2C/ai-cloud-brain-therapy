"""Offline image/BGE/RRF diagnostics on staged LIDC ROIs, never activate a clinical index."""
from __future__ import annotations
import argparse
import base64
import hashlib
import json
import time
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path
import faiss
import numpy as np
from lesion.algorithms import FOV_PIPELINE_VERSION, PIPELINE_VERSION, normalized
from lesion.lidc_staging import sha256_file
from lesion.models import ImageEncoder, Reranker, manifest
from scripts.stage_lidc_rois import write_json

SHARED_QUERY = "肺结节，公开人工标注区域"
# Crop pipeline the manifest must declare; set from --pipeline in main().
PIPELINE = PIPELINE_VERSION
PIPELINES = {"v2": PIPELINE_VERSION, "fov": FOV_PIPELINE_VERSION}

def features(row):
    """Only directly associated source attributes; no patient IDs or malignancy claims."""
    groups = row["selectedAnnotation"]["directSR"]
    parts = ["Pulmonary nodule."]
    if groups:
        # All groups remain in the provenance; select deterministically, never by scores.
        group = min(groups, key=lambda g: (g["srSOPInstanceUID"],g["groupIndex"]))
        for field in ("Texture","Margin","Spiculation","Lobular Pattern","Sphericity","Calcification","Internal structure"):
            for v in group["fields"].get(field, []):
                parts.append(f"{field}: {v['value']}.")
        for v in group["fields"].get("Diameter", []):
            parts.append(f"Source algorithm diameter: {v['value']:.2f} {v['unit']}.")
    else:
        parts.append("Source segmentation available; reader attributes not linked.")
    return " ".join(parts)

def encode_rows(rows, output, model_manifest):
    directory=output/"embedding-cache"
    directory.mkdir(parents=True,exist_ok=True)
    versions={k:v.get("revision") for k,v in model_manifest.items() if isinstance(v,dict)}
    matrix=[]
    started=time.monotonic()
    with ImageEncoder() as encoder:
        for i,row in enumerate(rows):
            if row.get("pipeline") != PIPELINE or row["selectedAnnotation"].get("geometryStatus")!="SOURCE_UID_AND_GEOMETRY_MATCHED":
                raise ValueError("Unvalidated geometry or incompatible crop pipeline")
            crop_receipts=[]
            for img in row["images"]:
                for scale in ("tight","context"):
                    path=Path(img[scale+"Path"])
                    if sha256_file(path)!=img[scale+"SHA256"]:
                        raise ValueError(f"Changed crop: {path}")
                    crop_receipts.append(img[scale+"SHA256"])
            signature=hashlib.sha256(json.dumps({"pipeline":PIPELINE,"encoder":model_manifest["encoder"],
                      "crops":crop_receipts},sort_keys=True).encode()).hexdigest()
            vector_path=directory/(row["evidenceId"]+".npy")
            receipt_path=vector_path.with_suffix(".json")
            if vector_path.exists() and receipt_path.exists():
                receipt=json.loads(receipt_path.read_text())
                if receipt["signature"]!=signature or receipt["vectorSHA256"]!=sha256_file(vector_path):
                    raise ValueError("Embedding cache signature mismatch")
                vector=np.load(vector_path,allow_pickle=False)
            else:
                def urls(scale):
                    return ["data:image/png;base64,"+base64.b64encode(Path(img[scale+"Path"]).read_bytes()).decode() for img in row["images"]]
                vector=encoder.encode_lesion([{"tight": tight, "context": context}
                    for tight, context in zip(urls("tight"), urls("context"))])
                np.save(vector_path,vector,allow_pickle=False)
                write_json(receipt_path,{"signature":signature,"vectorSHA256":sha256_file(vector_path),
                          "caseId":row["caseId"],"subjectId":row["subjectId"],"versions":versions,
                          "pipeline":PIPELINE,"dimensions":int(len(vector))})
            if vector.shape!=(1024,) or not np.isfinite(vector).all() or not np.isclose(np.linalg.norm(vector),1,atol=1e-5):
                raise ValueError("Invalid image embedding")
            matrix.append(vector)
            if (i+1)%50==0 or i+1==len(rows):
                print(json.dumps({"encodedLesions":i+1,"totalLesions":len(rows),"elapsedSeconds":round(time.monotonic()-started,2)}),flush=True)
    return normalized(matrix).astype(np.float32)

def ordered(scores, ids):
    return sorted(range(len(ids)), key=lambda i:(-float(scores[i]),ids[i]))

def rrf(image_order, text_order, ids, k=60):
    a={i:rank for rank,i in enumerate(image_order,1)}
    b={i:rank for rank,i in enumerate(text_order,1)}
    scores={i:1/(k+a[i])+1/(k+b[i]) for i in image_order}
    return sorted(image_order,key=lambda i:(-scores[i],ids[i]))

def displacement(image_order, other, top=10):
    n=min(top,len(image_order))
    a={i:r for r,i in enumerate(image_order)}
    b={i:r for r,i in enumerate(other)}
    return {"top1Changed":image_order[0]!=other[0],
            "top10Overlap":len(set(image_order[:n])&set(other[:n]))/n,
            "meanAbsoluteRankShift":float(np.mean([abs(a[i]-b[i]) for i in a]))}

def select_queries(rows, per_split):
    selected=[]
    for split in ("development","test"):
        by_patient={}
        for i,row in enumerate(rows):
            if row["partition"]==split:
                by_patient.setdefault(row["subjectId"],[]).append(i)
        subjects=sorted(by_patient,key=lambda p:hashlib.sha256(("query-selection-v1/"+p).encode()).hexdigest())[:per_split]
        for subject in subjects:
            selected.append(min(by_patient[subject],key=lambda i:rows[i]["caseId"]))
    return selected

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--manifest",type=Path,required=True)
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--encode-only",action="store_true")
    p.add_argument("--limit",type=int,default=0)
    p.add_argument("--queries-per-split",type=int,default=50)
    p.add_argument("--pool-size",type=int,default=50)
    p.add_argument("--rrf-k",type=int,default=60)
    p.add_argument("--pipeline",choices=sorted(PIPELINES),default="v2")
    a=p.parse_args()
    global PIPELINE
    PIPELINE=PIPELINES[a.pipeline]
    rows=json.loads(a.manifest.read_text(encoding="utf-8"))
    if a.limit:
        if not a.encode_only: raise ValueError("--limit is for encoding smoke only")
        rows=rows[:a.limit]
    if not rows or len({r["caseId"] for r in rows})!=len(rows):
        raise ValueError("Unique nonempty lesion cases required")
    patients={}
    for r in rows:
        previous=patients.setdefault(r["subjectId"],r["partition"])
        if previous!=r["partition"]: raise ValueError("Patient leakage across partitions")
    a.output.mkdir(parents=True,exist_ok=True)
    config=manifest()
    started=time.monotonic()
    matrix=encode_rows(rows,a.output,config)
    if a.encode_only:
        write_json(a.output/"encoding-smoke.json",{"lesions":len(rows),"dimensions":matrix.shape[1],
                   "elapsedSeconds":time.monotonic()-started,"activeIndexModified":False})
        return
    gallery_indices=[i for i,r in enumerate(rows) if r["partition"]=="gallery"]
    query_indices=select_queries(rows,a.queries_per_split)
    if not gallery_indices or not query_indices: raise ValueError("Both gallery and held-out queries required")
    gallery=[rows[i] for i in gallery_indices]
    ids=[r["caseId"] for r in gallery]
    if set(r["subjectId"] for r in gallery)&set(rows[i]["subjectId"] for i in query_indices):
        raise ValueError("Patient leakage before top-k")
    np.save(a.output/"all-staged-embeddings.npy",matrix,allow_pickle=False)
    index=faiss.IndexFlatIP(matrix.shape[1])
    index.add(matrix[gallery_indices])
    faiss.write_index(index,str(a.output/"research-gallery.faiss"))
    write_json(a.output/"research-gallery.json",{"schema":"lidc-research-gallery-v1","clinicalUse":False,
              "activeIndexModified":False,"pipeline":PIPELINE,"manifestSHA256":sha256_file(a.manifest),
              "modelRevisions":{k:v.get("revision") for k,v in config.items() if isinstance(v,dict)},
              "records":[{"caseId":r["caseId"],"subjectId":r["subjectId"],"evidenceId":r["evidenceId"],
                          "excerpt":r["excerpt"],"previewPath":r["previewPath"]} for r in gallery]})
    passages=[features(r) for r in gallery]
    similarities,positions=index.search(matrix[query_indices],index.ntotal)
    shared_scores=[]
    outcomes=[]
    with Reranker() as reranker:
        for i,passage in enumerate(passages):
            shared_scores.append(reranker.score(SHARED_QUERY,passage))
            if (i+1)%100==0:
                print(json.dumps({"sharedTextScored":i+1,"galleryLesions":len(gallery)}),flush=True)
        for qi,(query_index,distances,candidates) in enumerate(zip(query_indices,similarities,positions)):
            query=rows[query_index]
            score_map={int(i):float(s) for i,s in zip(candidates,distances)}
            # Tie break on case ID, then truncate. The complete gallery excludes both query splits.
            pool=sorted(range(len(gallery)),key=lambda i:(-score_map[i],ids[i]))[:a.pool_size]
            pool_ids=[ids[i] for i in pool]
            image_scores=[score_map[i] for i in pool]
            image_order=ordered(image_scores,pool_ids)
            query_text=features(query)
            specific=[reranker.score(query_text,passages[i]) for i in pool]
            shared=[shared_scores[i] for i in pool]
            scenarios={}
            for name,scores in (("shared_query",shared),("source_attribute_query",specific)):
                text_order=ordered(scores,pool_ids)
                joint=rrf(image_order,text_order,pool_ids,a.rrf_k)
                scenarios[name]={"bgeOrder":[pool_ids[i] for i in text_order],
                                 "jointOrder":[pool_ids[i] for i in joint],
                                 "bgeVsImage":displacement(image_order,text_order),
                                 "jointVsImage":displacement(image_order,joint),
                                 "scores":{pool_ids[i]:float(scores[i]) for i in range(len(pool))}}
            outcome={"queryCaseId":query["caseId"],"querySubjectId":query["subjectId"],"partition":query["partition"],
                     "excludedSubjectIds":[query["subjectId"]],"imageOrder":[pool_ids[i] for i in image_order],
                     "imageScores":{ids[i]:score_map[i] for i in pool},
                     "sharedQuery":SHARED_QUERY,"attributeQuery":query_text,
                     "scenarios":scenarios,"clinicalRelevanceStatus":"PENDING_CLINICAL_ADJUDICATION"}
            outcomes.append(outcome)
            write_json(a.output/"ranking-progress.json",{"completedQueries":len(outcomes),"targetQueries":len(query_indices),
                       "queryCaseIds":[r["queryCaseId"] for r in outcomes],"technicalOnly":True})
            if (qi+1)%10==0 or qi+1==len(query_indices):
                print(json.dumps({"rankedQueries":qi+1,"totalQueries":len(query_indices),
                                  "elapsedSeconds":round(time.monotonic()-started,2)}),flush=True)
    summaries={}
    for split in ("development","test","combined"):
        subset=[r for r in outcomes if split=="combined" or r["partition"]==split]
        summaries[split]={}
        for scenario in ("shared_query","source_attribute_query"):
            summaries[split][scenario]={"queries":len(subset)}
            for method in ("bgeVsImage","jointVsImage"):
                summaries[split][scenario][method]={field:float(np.mean([r["scenarios"][scenario][method][field] for r in subset]))
                     for field in ("top1Changed","top10Overlap","meanAbsoluteRankShift")} if subset else {}
    report={"schema":"lidc-offline-ranking-diagnostics-v1","createdAt":datetime.now(timezone.utc).isoformat(),
            "technicalOnly":True,"clinicalEvaluation":False,"activeIndexModified":False,
            "stagedLesions":len(rows),"stagedPatients":len(patients),"galleryLesions":index.ntotal,
            "galleryPatients":len({r["subjectId"] for r in gallery}),"queryCount":len(outcomes),
            "queriesPerSplitRequested":a.queries_per_split,"poolSize":a.pool_size,"rrfK":a.rrf_k,
            "patientIsolationVerified":True,"queryPolicy":"one deterministic lesion per held-out patient",
            "queryOrigin":"source SR attributes, not physician-authored clinical queries",
            "relevanceLabels":"PENDING_CLINICAL_ADJUDICATION","clinicalMetrics":{"recall":None,"ndcg":None,"mrr":None},
            "noMatchThreshold":None,"pipeline":PIPELINE,
            "modelRevisions":{k:v.get("revision") for k,v in config.items() if isinstance(v,dict)},
            "elapsedSeconds":time.monotonic()-started,"summary":summaries,"outcomes":outcomes,
            "limitations":["LIDC model-training overlap possible","Source SEG ROIs; detector evaluation is separate",
                           "Scores and rank changes do not measure diagnostic or retrieval accuracy",
                           "No unreviewed lesion is published to the active service"]}
    write_json(a.output/"ranking-diagnostics.json",report)
    # All pairs in the reranking pool are queued; null means UNJUDGED, never an invented negative.
    by_id={r["caseId"]:r for r in rows}
    queue=[]
    for q in outcomes:
        for candidate in q["imageOrder"]:
            r=by_id[candidate]
            queue.append({"pairId":q["queryCaseId"]+"::"+candidate,"queryCaseId":q["queryCaseId"],
                          "querySubjectId":q["querySubjectId"],"candidateCaseId":candidate,"candidateSubjectId":r["subjectId"],
                          "partition":q["partition"],"queryPreview":by_id[q["queryCaseId"]]["previewPath"],
                          "candidatePreview":r["previewPath"],"relevance":None,
                          "labelStatus":"PENDING_CLINICAL_ADJUDICATION","reviewer":"","rationale":""})
    # Blind stable order; ranking scores omitted from the adjudication file.
    queue.sort(key=lambda r:hashlib.sha256(("blind-order-v1/"+r["pairId"]).encode()).hexdigest())
    write_json(a.output/"relevance-review-queue.json",{"schema":"lidc-relevance-review-queue-v1","clinicalEvaluation":False,
               "pairs":queue,"labelPolicy":"Qualified independent review required; null is unjudged. Pool labels alone support reranking, not whole-gallery Recall."})
    print(json.dumps({k:report[k] for k in ("stagedLesions","galleryLesions","galleryPatients","queryCount","elapsedSeconds")}),flush=True)

if __name__=="__main__":
    main()
