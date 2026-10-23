"""Export a small portable image-and-text review sample plus the 1,000-patient catalog."""
from __future__ import annotations
import argparse
import collections
import hashlib
import html
import json
import shutil
from pathlib import Path
from scripts.stage_lidc_rois import write_json
from lesion.lidc_staging import description

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--catalog",type=Path,required=True)
    p.add_argument("--stage-root",type=Path,required=True)
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--samples",type=int,default=24)
    a=p.parse_args()
    catalog=json.loads(a.catalog.read_text(encoding="utf-8"))
    stage=json.loads((a.stage_root/"staging-report.json").read_text())
    if stage["processedPatients"]!=len(catalog["records"]):
        raise ValueError("Wait for the complete staging report")
    records=json.loads((a.stage_root/"candidate-manifest.json").read_text())
    texture_counts=collections.Counter()
    diameter_bins=collections.Counter()
    partitions=collections.defaultdict(set)
    examples={}
    for row in records:
        partitions[row["partition"]].add(row["subjectId"])
        sr=row["selectedAnnotation"]["directSR"]
        fields=sr[0]["fields"] if sr else {}
        texture=" | ".join(str(v["value"]) for v in fields.get("Texture",[])) or "UNKNOWN"
        texture_counts[texture]+=1
        examples.setdefault(texture,[]).append(row)
        sizes=[v["value"] for v in fields.get("Diameter",[]) if v.get("unit")=="mm"]
        if sizes:
            d=float(sizes[0])
            bucket="<5 mm" if d<5 else "5-<10 mm" if d<10 else "10-<20 mm" if d<20 else ">=20 mm"
        else: bucket="UNKNOWN"
        diameter_bins[bucket]+=1
    patient_rows=[]
    for source in catalog["records"]:
        receipt=json.loads((a.stage_root/source["subjectId"]/"patient-result.json").read_text())
        row={**source,"eligibleForLesionIndex":False,"eligibleForActiveIndex":False,
             "clinicalReviewStatus":"PENDING_DOCTOR_ROI","ctIntegrityStatus":"PASS_FULL_PIXEL_DECODE",
             "stagingStatus":receipt["status"],"partition":receipt["partition"],
             "stagedLesionCount":len(receipt["records"]),"readerAnnotationCount":len(receipt["readerAnnotations"]),
             "processingErrors":receipt["errors"],"stagedCaseIds":[v["caseId"] for v in receipt["records"]]}
        row["textDescription"]=(f"公开 LIDC-IDRI 患者级目录：已校验 {source['ctSeries']['instanceCount']} 张原始 CT；"
          f"生成 {len(receipt['records'])} 个通过源标注空间匹配的候选结节，保留 {len(receipt['readerAnnotations'])} 份读者标注。"
          f"处理状态 {receipt['status']}，患者分组 {receipt['partition']}。尚未完成医生 ROI 审核；无标注不代表正常。")
        patient_rows.append(row)
    a.output.mkdir(parents=True,exist_ok=True)
    write_json(a.output/"lidc-1000-staging-catalog-v2.json",{"schema":"lidc-patient-staging-catalog-v2",
              "patientCount":len(patient_rows),"technicalOnly":True,"records":patient_rows})
    coverage={"schema":"lidc-staged-coverage-v1","technicalOnly":True,
              "textureSourceValues":dict(texture_counts),"sourceAlgorithmDiameterBins":dict(diameter_bins),
              "patientsWithROIByPartition":{k:len(v) for k,v in partitions.items()},
              "diseaseScope":"SOURCE_ANNOTATED_PULMONARY_NODULES_ONLY",
              "limitation":"Reader texture and source algorithm diameter are provenance/engineering strata, not diagnoses or clinical thresholds."}
    write_json(a.output/"coverage.json",coverage)
    # Include rare source texture values before filling with deterministic subjects.
    chosen=[]
    seen=set()
    for texture in sorted(examples,key=lambda t:(len(examples[t]),t)):
        for row in sorted(examples[texture],key=lambda r:r["caseId"]):
            if row["subjectId"] not in seen:
                chosen.append(row); seen.add(row["subjectId"]); break
    for row in sorted(records,key=lambda r:hashlib.sha256(("preview-v1/"+r["caseId"]).encode()).hexdigest()):
        if len(chosen)>=a.samples:break
        if row["subjectId"] not in seen:
            chosen.append(row); seen.add(row["subjectId"])
    chosen=chosen[:a.samples]
    assets=a.output/"review-samples"/"images"
    assets.mkdir(parents=True,exist_ok=True)
    cards=[]
    sample_manifest=[]
    for row in chosen:
        filename=row["evidenceId"]+".png"
        shutil.copyfile(row["previewPath"],assets/filename)
        excerpt=description(row["selectedAnnotation"],row["selectedAnnotation"]["directSR"])
        record={"caseId":row["caseId"],"subjectId":row["subjectId"],"partition":row["partition"],
                "image":"images/"+filename,"excerpt":excerpt,
                "sourceSEG":row["selectedAnnotation"]["segSOPInstanceUID"],
                "directSR":[g["srSOPInstanceUID"] for g in row["selectedAnnotation"]["directSR"]]}
        sample_manifest.append(record)
        cards.append('<article><img loading="lazy" src="images/'+html.escape(filename,quote=True)+'" alt="CT source mask overlay">'
          '<h2>'+html.escape(row["subjectId"])+' · '+html.escape(row["selectedAnnotation"]["trackingId"])+'</h2>'
          '<div class="tag">'+html.escape(row["partition"])+' / 待医生审核</div><p>'+html.escape(excerpt)+'</p>'
          '<details><summary>源标注追溯</summary><pre>'+html.escape(json.dumps(record,ensure_ascii=False,indent=2))+'</pre></details></article>')
    write_json(a.output/"review-samples"/"sample-records.json",sample_manifest)
    content='''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>LIDC 公开 CT · ROI 与来源描述</title><style>
body{margin:0;background:#f2f5f8;color:#142437;font:15px/1.65 system-ui,sans-serif}
header{background:#15293d;color:white;padding:26px 5vw}main{padding:24px 5vw;display:grid;grid-template-columns:repeat(auto-fit,minmax(320px,1fr));gap:22px}
article{background:white;border:1px solid #dce4eb;border-radius:8px;overflow:hidden}article img{width:100%;background:#000}
h2,p,details,.tag{margin:12px 18px}.tag{font-size:13px;color:#80531b}pre{white-space:pre-wrap;overflow-wrap:anywhere;font-size:11px}h1{font-size:25px}
</style><header><h1>公开胸部 CT：结节 ROI 与对应来源文字</h1>
<div>2026-09-26 · 橙色为公开源分割，绿色为其外接框；它们不是模型预测或医生签审。</div>
<div>文字直接整理自对应 SEG / SR，源图与原始标注可追溯。此页是按源质地属性分层的技术样本，不是随机临床评估。</div>
</header><main>'''+''.join(cards)+'</main></html>'
    (a.output/"review-samples"/"index.html").write_text(content,encoding="utf-8")
    print(json.dumps({"patientCatalog":len(patient_rows),"reviewSamples":len(chosen),"coverage":coverage},ensure_ascii=False))

if __name__=="__main__":
    main()
