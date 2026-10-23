"""Build compact, unreviewed LIDC lesion artifacts without changing the active index."""
from __future__ import annotations
import argparse
import base64
import concurrent.futures
import hashlib
import io
import json
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path
import numpy as np
import pydicom
from PIL import Image, ImageDraw
from lesion.algorithms import PIPELINE_VERSION, crops
from lesion.dicom import build_volume
from lesion.lidc_staging import description, matching_sr, read_sr_groups, seg_regions, sha256_file

def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    tmp.replace(path)

def partitions(records):
    # The three already-used smoke patients cannot be independent held-out queries.
    used = {"LIDC-IDRI-0001", "LIDC-IDRI-0003", "LIDC-IDRI-0005"}
    ids = sorted(r["subjectId"] for r in records)
    reserved = [p for p in ids if p in used]
    rest = sorted((p for p in ids if p not in used), key=lambda p: hashlib.sha256(("lidc-20260926-v1/"+p).encode()).hexdigest())
    order = reserved + rest
    n_gallery, n_dev = max(len(reserved), int(len(order)*.7)), int(len(order)*.15)
    return {p: "gallery" if i < n_gallery else "development" if i < n_gallery+n_dev else "test"
            for i, p in enumerate(order)}

def prepare_patient(record, ct_root, annotations, output, partition, run_id):
    patient, series = record["subjectId"], record["ctSeries"]
    dest = output / patient
    receipt = dest / "patient-result.json"
    if receipt.exists():
        old = json.loads(receipt.read_text())
        if old.get("runId") == run_id and old.get("complete"):
            return old
        raise ValueError(f"Existing artifacts have another configuration: {receipt}")
    dest.mkdir(parents=True, exist_ok=True)
    result = {"patientId": patient, "runId": run_id, "partition": partition,
              "status": "PENDING", "complete": False, "records": [], "readerAnnotations": [], "errors": []}
    try:
        ct_paths = sorted((ct_root/patient/"CT"/series["crdcSeriesUuid"]).glob("*.dcm"))
        items = [(pydicom.dcmread(p, force=False), p) for p in ct_paths]
        if len(items) != int(series["instanceCount"]):
            raise ValueError("CT count changed after integrity validation")
        for ds, _ in items:
            if str(ds.PatientID) != patient or str(ds.SeriesInstanceUID) != series["seriesInstanceUID"] or str(ds.StudyInstanceUID) != series["studyInstanceUID"]:
                raise ValueError("CT identity changed after integrity validation")
        ct_by_uid = {str(ds.SOPInstanceUID): ds for ds, _ in items}
        if len(ct_by_uid) != len(items):
            raise ValueError("Duplicate CT SOP UID")
        for_uids = {str(ds.get("FrameOfReferenceUID", "")) for ds, _ in items}
        if len(for_uids) != 1 or "" in for_uids:
            raise ValueError("Inconsistent/missing CT frame of reference")
        volume, metadata = build_volume(items)
        metadata.update(patientId=patient, seriesInstanceUID=series["seriesInstanceUID"],
                        studyInstanceUID=series["studyInstanceUID"], frameOfReferenceUID=next(iter(for_uids)),
                        ctGeometryStatus="PASS", technicalOnly=True)
        write_json(dest/"ct-geometry.json", metadata)
        result["ctGeometryStatus"] = "PASS"
        result["ctSlices"] = len(items)
        z_by_uid = {uid:z for z,uid in enumerate(metadata["sourceInstances"])}
        sr_groups, sr_errors = read_sr_groups(sorted((annotations/patient/"SR").glob("*/*.dcm")),
                                             patient, series["studyInstanceUID"], series["seriesInstanceUID"])
        result["errors"].extend(sr_errors)
        variants = []
        seg_paths = sorted((annotations/patient/"SEG").glob("*/*.dcm"))
        for seg_path in seg_paths:
            try:
                seg = pydicom.dcmread(seg_path, force=False)
                regions = seg_regions(seg, ct_by_uid, z_by_uid, metadata, patient,
                                      series["studyInstanceUID"], series["seriesInstanceUID"])
                digest = sha256_file(seg_path)
                for region in regions:
                    sr = matching_sr(sr_groups, str(seg.SOPInstanceUID), region)
                    variant_id = hashlib.sha256((patient+"/"+str(seg.SOPInstanceUID)+"/"+str(region["segmentNumber"])).encode()).hexdigest()[:24]
                    variant = {k:v for k,v in region.items() if k != "mask"}
                    variant.update(annotationId=variant_id, segPath=str(seg_path), segSHA256=digest,
                                   segSOPInstanceUID=str(seg.SOPInstanceUID), directSR=sr,
                                   clinicalReviewStatus="PENDING_DOCTOR_ROI")
                    variants.append((variant, region["mask"]))
                    result["readerAnnotations"].append(variant)
            except Exception as exc:
                result["errors"].append({"path": str(seg_path), "error": f"{type(exc).__name__}: {exc}"})
        result["segObjects"] = len(seg_paths)
        grouped = {}
        for variant, mask in variants:
            grouped.setdefault(variant["trackingUID"], []).append((variant,mask))
        for tracking, readers in sorted(grouped.items()):
            # Retain all reader evidence, use a deterministic single variant for this technical experiment.
            variant, mask = min(readers, key=lambda pair: (not bool(pair[0]["directSR"]), pair[0]["segSOPInstanceUID"], pair[0]["segmentNumber"]))
            key = hashlib.sha256((patient+"/"+tracking).encode()).hexdigest()[:20]
            lesion_dir = dest/key
            lesion_dir.mkdir(parents=True, exist_ok=True)
            np.savez_compressed(lesion_dir/"source-mask.npz", mask=mask, originXYZ=np.asarray(variant["box"][:3]),
                                boxXYZ=np.asarray(variant["box"]), spacingXYZ=np.asarray(metadata["spacing"]))
            images = crops(volume, variant["box"], metadata["spacing"])
            image_records = []
            for image in images:
                entry = {"slice": image["slice"], "sourceSOPInstanceUID": metadata["sourceInstances"][image["slice"]]}
                for scale in ("tight", "context"):
                    path = lesion_dir/f"{image['slice']:04d}-{scale}.png"
                    path.write_bytes(base64.b64decode(image[scale].split(",",1)[1]))
                    entry[scale+"Path"] = str(path)
                    entry[scale+"SHA256"] = sha256_file(path)
                image_records.append(entry)
            # An overlay is for review only; it is never encoded.
            middle = images[len(images)//2]
            overlay = Image.open(io.BytesIO(base64.b64decode(middle["full"].split(",",1)[1]))).convert("RGB")
            z = middle["slice"] - variant["box"][2]
            plane = mask[:,:,z].T
            left,top,_,right,bottom,_ = variant["box"]
            patch = np.asarray(overlay).copy()
            patch_part = patch[top:bottom,left:right]
            patch_part[plane>0] = (.55*patch_part[plane>0]+.45*np.array([255,80,0])).astype(np.uint8)
            overlay = Image.fromarray(patch)
            ImageDraw.Draw(overlay).rectangle([left,top,right-1,bottom-1],outline=(0,255,0),width=1)
            overlay.save(lesion_dir/"review-overlay.png")
            row = {"caseId": f"{patient}-nodule-{key}", "evidenceId": f"lidc-staged-{key}-v1",
                   "subjectId": patient, "trackingUID": tracking, "partition": partition,
                   "split": "pending_review", "eligibleForActiveIndex": False, "reviewedBy": "",
                   "clinicalReviewStatus": "PENDING_DOCTOR_ROI", "technicalOnly": True,
                   "source": record["source"], "sourceCatalogVersion": record["version"],
                   "annotationSource": "QIICR LIDC-IDRI DICOM SEG/SR",
                   "sourceDOI": "10.7937/TCIA.2018.h7umfurq", "license": "CC BY 3.0 (source attribution retained)",
                   "association": "LESION", "evidenceType": "RADIOLOGIST_RATING",
                   "selectedAnnotation": variant, "readerAnnotationIds": [v["annotationId"] for v,_ in readers],
                   "selectionPolicy": "direct-SR-first then SEG-SOP-UID; no best-reader selection",
                   "box": variant["box"], "spacing": metadata["spacing"],
                   "geometryPath": str(dest/"ct-geometry.json"), "maskPath": str(lesion_dir/"source-mask.npz"),
                   "images": image_records, "previewPath": str(lesion_dir/"review-overlay.png"),
                   "pipeline": PIPELINE_VERSION, "excerpt": description(variant,variant["directSR"]),
                   "detectionStatus": "NOT_RUN_SOURCE_SEG_ROI", "clinicalRelevanceLabels": "PENDING_CLINICAL_ADJUDICATION",
                   "pathologyStatus": "NOT_INFERRED_FROM_READER_RATINGS"}
            result["records"].append(row)
        result["status"] = ("SOURCE_ROI_READY_FOR_REVIEW" if result["records"] else "NO_SEG_ANNOTATION_NOT_NORMAL") if not result["errors"] else "PARTIAL_REVIEW_REQUIRED"
    except Exception as exc:
        result["status"] = "CT_GEOMETRY_OR_PROCESSING_REJECTED"
        result["errors"].append({"patientId": patient, "error": f"{type(exc).__name__}: {exc}"})
    result["complete"] = True  # Processing receipt only; not a clinical pass.
    write_json(receipt,result)
    return result

def main():
    parser=argparse.ArgumentParser()
    for name in ("catalog","ct-root","annotations","integrity","output"):
        parser.add_argument("--"+name,type=Path,required=True)
    parser.add_argument("--workers",type=int,default=4)
    parser.add_argument("--patients",nargs="*")
    args=parser.parse_args()
    catalog=json.loads(args.catalog.read_text(encoding="utf-8"))
    integrity=json.loads(args.integrity.read_text(encoding="utf-8"))
    if integrity.get("schema")!="lidc-ct-download-validation-v2" or not integrity.get("pixelsDecoded"):
        raise ValueError("Full pixel/identity integrity receipt required")
    valid={r["patientId"]:r for r in integrity["validation"]}
    all_records=catalog["records"]
    split=partitions(all_records)
    records=[r for r in all_records if not args.patients or r["subjectId"] in args.patients]
    for r in records:
        receipt=valid.get(r["subjectId"],{})
        if not receipt.get("complete") or receipt.get("seriesInstanceUID")!=r["ctSeries"]["seriesInstanceUID"]:
            raise ValueError(f"CT integrity failed: {r['subjectId']}")
    args.output.mkdir(parents=True,exist_ok=True)
    run_id=hashlib.sha256((sha256_file(args.catalog)+sha256_file(args.integrity)+PIPELINE_VERSION+"lidc-staging-v1").encode()).hexdigest()
    write_json(args.output/"patient-splits.json",{"schema":"lidc-patient-splits-v1","seed":"lidc-20260926-v1",
              "partitions":split,"counts":dict(Counter(split.values())),"technicalOnly":True,
              "priorSmokePatientsReservedForGallery":["LIDC-IDRI-0001","LIDC-IDRI-0003","LIDC-IDRI-0005"]})
    results=[]
    with concurrent.futures.ProcessPoolExecutor(max_workers=args.workers) as pool:
        jobs=[pool.submit(prepare_patient,r,args.ct_root,args.annotations,args.output,split[r["subjectId"]],run_id) for r in records]
        for future in concurrent.futures.as_completed(jobs):
            results.append(future.result())
            if len(results)%10==0 or len(results)==len(records):
                print(json.dumps({"processedPatients":len(results),"lesions":sum(len(r["records"]) for r in results),
                                  "statuses":dict(Counter(r["status"] for r in results))}),flush=True)
    results.sort(key=lambda r:r["patientId"])
    rows=[r for p in results for r in p["records"]]
    write_json(args.output/"candidate-manifest.json",rows)
    write_json(args.output/"reader-annotations.json",[{"patientId":p["patientId"],**r} for p in results for r in p["readerAnnotations"]])
    summary={"schema":"lidc-staging-report-v1","runId":run_id,"createdAt":datetime.now(timezone.utc).isoformat(),
             "processedPatients":len(results),"patientsWithROIs":sum(bool(p["records"]) for p in results),
             "uniqueLesions":len(rows),"readerAnnotations":sum(len(p["readerAnnotations"]) for p in results),
             "representativeSlices":sum(len(r["images"]) for r in rows),
             "encodingCrops":sum(2*len(r["images"]) for r in rows),
             "statuses":dict(Counter(p["status"] for p in results)),
             "partitionLesions":dict(Counter(r["partition"] for r in rows)),
             "errors":[e for p in results for e in p["errors"]],
             "technicalOnly":True,"clinicalReviewStatus":"PENDING_DOCTOR_ROI",
             "activeIndexModified":False,"detectionStatus":"NOT_RUN_SOURCE_SEG_ROI"}
    write_json(args.output/"staging-report.json",summary)
    print(json.dumps({k:v for k,v in summary.items() if k!="errors"}),flush=True)

if __name__=="__main__":
    main()
