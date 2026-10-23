"""Prepare auditable matches, never auto-promote radiologist scores to clinical diagnosis.

Run locally against TCIA XML, local source-instance metadata and the detector smoke result.
The output deliberately lacks review approval and cannot be ingested until reviewed.
"""
import argparse
import json
from pathlib import Path
import xml.etree.ElementTree as ET

import numpy as np


def iou(a, b):
    a, b = np.asarray(a, float), np.asarray(b, float)
    intersection = np.maximum(0, np.minimum(a[3:], b[3:])-np.maximum(a[:3], b[:3])).prod()
    return float(intersection / max(1e-12, (a[3:]-a[:3]).prod()+(b[3:]-b[:3]).prod()-intersection))


def main():
    parser = argparse.ArgumentParser()
    for name in ("xml", "metadata", "volume", "detection", "subject", "output"):
        parser.add_argument("--"+name, required=True)
    args = parser.parse_args()
    raw = Path(args.xml).read_bytes()
    if len(raw)>20*1024*1024 or b"<!DOCTYPE" in raw or b"<!ENTITY" in raw:
        raise ValueError("XML过大或包含不支持的文档声明")
    root = ET.fromstring(raw)
    for e in root.iter():e.tag=e.tag.rsplit("}",1)[-1]
    meta = json.loads(Path(args.metadata).read_text(encoding="utf-8"))
    positions = {uid:i for i,uid in enumerate(meta["sourceInstances"])}
    annotations = []
    for reader, session in enumerate(root.findall(".//readingSession"),1):
        for nodule in session.findall("unblindedReadNodule"):
            points = []
            for roi in nodule.findall("roi"):
                if roi.findtext("inclusion", "TRUE").upper()=="FALSE":continue
                z = positions.get(roi.findtext("imageSOP_UID"))
                if z is None:continue
                for point in roi.findall("edgeMap"):
                    points.append([int(point.findtext("xCoord")),int(point.findtext("yCoord")),z])
            if not points:continue
            p = np.asarray(points)
            annotations.append({"reader":reader,"noduleId":nodule.findtext("noduleID"),
                "box":[*p.min(0).tolist(),*(p.max(0)+1).tolist()],
                "ratings":{e.tag:e.text for e in nodule.findall("characteristics/*")}})
    detection = json.loads(Path(args.detection).read_text(encoding="utf-8"))
    lesions = detection.get("result",detection)["lesions"]
    candidates = []
    for lesion in lesions:
        matched = [{**a,"iou":iou(lesion["box"],a["box"])} for a in annotations if iou(lesion["box"],a["box"])>=.1]
        if not matched:continue
        candidates.append({"evidenceId":f"LIDC-{args.subject}-{lesion['lesionId']}-v1", "caseId":args.subject,
            "historicalLesionId":lesion["lesionId"],"subjectId":args.subject,"split":"retrieval","association":"LESION",
            "evidenceType":"RADIOLOGIST_RATING","source":"https://www.cancerimagingarchive.net/collection/lidc-idri/",
            "version":Path(args.xml).name,"excerpt":"LIDC放射科医师原始属性评分（不是病理确诊；不同读者分别保留）："+json.dumps(matched,ensure_ascii=False),
            "matchedBy":"","reviewedBy":"","matchCandidates":matched,"volumePath":str(Path(args.volume).resolve()),
            "metadataPath":str(Path(args.metadata).resolve()),"box":lesion["box"]})
    Path(args.output).write_text(json.dumps(candidates,ensure_ascii=False,indent=2),encoding="utf-8")
    print(f"生成 {len(candidates)} 条待审核匹配；需核对是否同一病灶并填写审核信息。未匹配检测不会附加诊断。")


if __name__=="__main__":main()
