"""Bound source checks following the exposed self-supervised holdout controls."""
from __future__ import annotations

import argparse
from collections import Counter
import datetime as dt
import math
from pathlib import Path
import re

import numpy as np
from PIL import Image

import aic_p1_controls as controls
import aic_p1_robustness as rb
import aic_p1_selfsup as ss

SCHEMA = "aic-p1-selfsup-source-audit-v1"
ENTRY = Path(__file__).resolve().parents[3] / "scripts/run_aic_p1_source_audit.py"
LIMITATIONS = ["Source identifiers are staged metadata, not a new clinical identity verification.",
              "No all-query perceptual near-duplicate screen was run; exact hashes only.",
              "Cross-FOV binding checks do not reconstruct original DICOM pixels.",
              "Near flags are not cleared by differing source identifiers.",
              "Exposed holdout and unknown initialization membership remain limitations."]


def bounded_file(value, source_root):
    source_root = Path(source_root).resolve(strict=True)
    raw = Path(value)
    raw = raw if raw.is_absolute() else source_root / raw
    if ".." in raw.parts or not raw.is_relative_to(source_root):
        raise ValueError("SOURCE_PATH_OUTSIDE_ROOT")
    cursor = source_root
    for part in raw.relative_to(source_root).parts:
        cursor = cursor / part
        if cursor.is_symlink():
            raise ValueError("SOURCE_SYMLINK_FORBIDDEN")
    path = raw.resolve(strict=True)
    if not path.is_file() or not path.is_relative_to(source_root):
        raise ValueError("SOURCE_PATH_OUTSIDE_ROOT")
    return path


def bind_rows(records, references):
    by = {row["caseId"]: row for row in records}
    if len(by) != len(records):
        raise ValueError("DUPLICATE_SOURCE_CASE")
    if len({x["caseId"] for x in references}) != len(references):
        raise ValueError("DUPLICATE_REFERENCE_CASE")
    selected = []
    for ref in references:
        row = by.get(ref["caseId"])
        if (not row or ref.get("authorized") is not True or ref.get("revoked") is not False
                or any(row.get(k) != ref.get(k) for k in ("caseId", "subjectId", "evidenceId", "partition"))
                or ss.digest(row) != ref.get("sourceSha256")):
            raise ValueError("SOURCE_AUTHORIZATION_OR_BINDING_INVALID")
        selected.append(row)
    return selected


def geometry_binding(row, geometry):
    for key in ("patientId", "studyInstanceUID", "seriesInstanceUID"):
        if not isinstance(geometry.get(key), str) or not geometry[key]:
            raise ValueError("SOURCE_IDENTITY_MISSING")
    instances = geometry.get("sourceInstances")
    if (not isinstance(instances, list) or not instances or len(set(instances)) != len(instances)
            or any(not isinstance(x, str) or not x for x in instances)):
        raise ValueError("SOURCE_INSTANCES_INVALID")
    slices = [x.get("slice") for x in row["images"]]
    if not slices or len(set(slices)) != len(slices):
        raise ValueError("SOURCE_SLICES_MISSING_OR_DUPLICATE")
    for image in row["images"]:
        z = image["slice"]
        if (type(z) is not int or z < 0 or z >= len(instances)
                or image.get("sourceSOPInstanceUID") != instances[z]):
            raise ValueError("SOURCE_SLICE_IDENTITY_MISMATCH")
    return {"mappedSubject": {row["subjectId"]}, "dicomSubject": {geometry["patientId"]},
            "study": {geometry["studyInstanceUID"]}, "series": {geometry["seriesInstanceUID"]},
            "sourceSlice": {x["sourceSOPInstanceUID"] for x in row["images"]}}


def fov_ratio(row, geometry):
    # This is the registered v2 10-mm-margin rule, not a pixel reconstruction.
    if row.get("pipeline") != "ct-nodule-roi-v2-axial3-lung1500-600-margin10mm-w06-fit512":
        raise ValueError("UNSUPPORTED_SOURCE_PREPROCESSING")
    box, spacing, shape = row["box"], row["spacing"], geometry["shape"]
    if (len(box) != 6 or len(spacing) != 3 or len(shape) != 3
            or not all(math.isfinite(float(x)) for x in box + spacing + shape)
            or any(x <= 0 for x in spacing + shape)
            or any(box[i] < 0 or box[i] >= box[i + 3] or box[i + 3] > shape[i] for i in range(3))
            or not np.allclose(spacing, geometry.get("spacing", []))):
        raise ValueError("SOURCE_GEOMETRY_INVALID")
    tight = [(math.floor(box[i]), math.ceil(box[i + 3])) for i in range(2)]
    context = [(max(0, math.floor(box[i] - 10 / spacing[i])),
                min(shape[i], math.ceil(box[i + 3] + 10 / spacing[i]))) for i in range(2)]
    return float(np.prod([(b - a) / (d - c) for (a, b), (c, d) in zip(tight, context)]))


def image_stats(path):
    with Image.open(path) as image:
        a = np.asarray(image.convert("L"), dtype=np.float32) / 255
    hist = np.bincount(np.rint(a * 255).astype(np.uint8).ravel(), minlength=256) / a.size
    nonzero = hist[hist > 0]
    return {"shape": list(a.shape), "pixelStd": float(a.std()),
            "entropyBits": float(-(nonzero * np.log2(nonzero)).sum()),
            "dominantPixelFraction": float(hist.max())}, a


def near_detail(pair, source_root, geometry_by_case):
    left, right = pair["train"], pair["holdout"]
    lp, rp = bounded_file(left["path"], source_root), bounded_file(right["path"], source_root)
    if ss.file_sha(lp) != left["sha256"] or ss.file_sha(rp) != right["sha256"]:
        raise ValueError("NEAR_PAIR_SOURCE_CHANGED")
    ls, a = image_stats(lp)
    rs, b = image_stats(rp)
    lg, rg = geometry_by_case[left["caseId"]], geometry_by_case[right["caseId"]]
    return {"screening": pair, "leftStats": ls, "rightStats": rs,
            "fullPixelRmse": float(np.sqrt(np.mean((a - b) ** 2))) if a.shape == b.shape else None,
            "fullPixelCorrelation": float(np.corrcoef(a.ravel(), b.ravel())[0, 1])
            if a.shape == b.shape and a.std() > 0 and b.std() > 0 else None,
            "sameDicomSubject": lg["patientId"] == rg["patientId"],
            "sameStudy": lg["studyInstanceUID"] == rg["studyInstanceUID"],
            "sameSeries": lg["seriesInstanceUID"] == rg["seriesInstanceUID"],
            "status": "UNRESOLVED_SCREENING_FLAG_NOT_ADJUDICATED"}


def intersections(groups):
    return {f"{a}_vs_{b}": {key: len(groups[a][key] & groups[b][key]) for key in groups[a]}
            for a, b in (("train", "holdout"), ("queries", "train"), ("queries", "holdout"))}


def public_result(binding, details, near_count):
    overlaps = details["intersections"]
    return {"schema": SCHEMA + "-public", "runId": binding["runId"],
            "bindingSha256": binding["bindingSha256"], "sourceBindingSha256": binding["sourceBindingSha256"],
            "sourceManifestSha256": binding["sourceManifestSha256"],
            "counts": details["counts"], "intersections": overlaps,
            "crossFov": details["crossFov"], "neighborCoverage": details["neighborCoverage"],
            "nearDuplicatePairCount": near_count,
            "nearDuplicateStatus": "UNRESOLVED" if near_count else "NO_PRIOR_SCREENING_FLAGS",
            "status": "OVERLAP_DETECTED" if any(v for x in overlaps.values() for v in x.values())
            else "NO_CHECKED_EXACT_OVERLAP_NEAR_FLAGS_RETAINED" if near_count else "NO_CHECKED_EXACT_OVERLAP",
            "sourceRunsUnchanged": True, "newModelCalls": 0, "gpuWallSeconds": 0,
            "technicalOnly": True, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
            "independentValidation": False, "modelSelectionAllowed": False,
            "limitations": LIMITATIONS}


def verify_public(root):
    root = Path(root)
    if {p.name for p in root.iterdir()} != {"report.json", "checksums.json"}:
        raise ValueError("PUBLIC_FILE_SET_INVALID")
    report = ss.read(root / "report.json")
    allowed = {"schema", "runId", "bindingSha256", "sourceBindingSha256", "sourceManifestSha256", "counts",
               "intersections", "crossFov", "neighborCoverage", "nearDuplicatePairCount", "nearDuplicateStatus",
               "status", "sourceRunsUnchanged", "newModelCalls", "gpuWallSeconds", "technicalOnly", "clinicalStatus",
               "clinicalMetrics", "independentValidation", "modelSelectionAllowed", "limitations"}
    if (set(report) != allowed or report["schema"] != SCHEMA + "-public"
            or report["clinicalStatus"] != "UNSCORABLE" or report["clinicalMetrics"] is not None
            or report["technicalOnly"] is not True or report["independentValidation"] is not False
            or report["modelSelectionAllowed"] is not False or report["newModelCalls"] != 0
            or report["gpuWallSeconds"] != 0 or report["sourceRunsUnchanged"] is not True
            or report["limitations"] != LIMITATIONS
            or not re.fullmatch(r"aic-p1-selfsup-[a-z0-9-]{1,100}", report["runId"])):
        raise ValueError("PUBLIC_CONTRACT_INVALID")
    for key in ("bindingSha256", "sourceBindingSha256", "sourceManifestSha256"):
        if not isinstance(report[key], str) or not re.fullmatch(r"[0-9a-f]{64}", report[key]):
            raise ValueError("PUBLIC_HASH_INVALID")
    def count(value):
        return type(value) is int and value >= 0
    partition_keys = {"train", "holdout", "queries"}
    for key in ("counts", "crossFov", "neighborCoverage"):
        if set(report[key]) != partition_keys:
            raise ValueError("PUBLIC_AGGREGATE_INVALID")
    for part in partition_keys:
        counts = report["counts"][part]
        fov = report["crossFov"][part]
        cov = report["neighborCoverage"][part]
        if (set(counts) != {"cases", "subjects", "cropFiles"} or not all(count(v) for v in counts.values())
                or set(fov) != {"cases", "tightContextSameSliceBoundCases", "outputSizes", "registeredTightContextAreaRatioQuantiles"}
                or fov["cases"] != counts["cases"] or fov["tightContextSameSliceBoundCases"] != counts["cases"]
                or any(not re.fullmatch(r"\([1-9][0-9]*, [1-9][0-9]*\)", k) or not count(v) for k, v in fov["outputSizes"].items())
                or sum(fov["outputSizes"].values()) != counts["cropFiles"]
                or len(fov["registeredTightContextAreaRatioQuantiles"]) != 5
                or any(type(v) not in (int, float) or not math.isfinite(v) or not 0 < v <= 1 for v in fov["registeredTightContextAreaRatioQuantiles"])
                or set(cov) != {"denominator", "reasons"} or cov["denominator"] != counts["cases"]
                or not set(cov["reasons"]) <= {"AVAILABLE", "SINGLE_REPRESENTATIVE_SLICE", "NO_DISTINCT_NEIGHBOR_PIXELS"}
                or not all(count(v) for v in cov["reasons"].values()) or sum(cov["reasons"].values()) != cov["denominator"]):
            raise ValueError("PUBLIC_AGGREGATE_INVALID")
    if set(report["intersections"]) != {"train_vs_holdout", "queries_vs_train", "queries_vs_holdout"}:
        raise ValueError("PUBLIC_AGGREGATE_INVALID")
    for values in report["intersections"].values():
        if (set(values) != {"mappedSubject", "dicomSubject", "study", "series", "sourceSlice", "file", "decodedGrayPixels"}
                or not all(count(v) for v in values.values())):
            raise ValueError("PUBLIC_AGGREGATE_INVALID")
    near_count = report["nearDuplicatePairCount"]
    expected_status = "OVERLAP_DETECTED" if any(v for x in report["intersections"].values() for v in x.values()) else (
        "NO_CHECKED_EXACT_OVERLAP_NEAR_FLAGS_RETAINED" if near_count else "NO_CHECKED_EXACT_OVERLAP")
    if (not count(near_count) or report["nearDuplicateStatus"] != ("UNRESOLVED" if near_count else "NO_PRIOR_SCREENING_FLAGS")
            or report["status"] != expected_status):
        raise ValueError("PUBLIC_STATUS_INVALID")
    # All nested results are fixed-key aggregate counts; no arbitrary case data.
    def check(value):
        if isinstance(value, dict):
            for key, item in value.items():
                if any(word in key.lower() for word in ("path", "caseid", "subjectid", "patientid", "image", "vector", "response")):
                    raise ValueError("PUBLIC_PRIVATE_FIELD")
                check(item)
        elif isinstance(value, list):
            for item in value:
                check(item)
        elif isinstance(value, str) and ("\\" in value or value.startswith("/")):
            raise ValueError("PUBLIC_PRIVATE_VALUE")
    check(report)
    if ss.read(root / "checksums.json") != {"files": {"report.json": ss.file_sha(root / "report.json")}}:
        raise ValueError("PUBLIC_CHECKSUM_INVALID")
    return {"status": "VALID", "clinicalStatus": "UNSCORABLE"}


def audit(source_run, robustness_run, controls_run, manifest, root, run_id):
    source, run, _ = rb._source(source_run)
    old = Path(robustness_run).resolve(strict=True)
    previous, control_run, control_source, _ = controls._binding(controls_run)
    if control_source != source or Path(control_run["robustnessRun"]).resolve() != old:
        raise ValueError("SOURCE_RUNS_NOT_BOUND")
    roots = [source, old, previous]
    root = Path(root).resolve()
    if root.exists() or any(root.is_relative_to(p) or p.is_relative_to(root) for p in roots):
        raise ValueError("NEW_SEPARATE_AUDIT_RUN_REQUIRED")
    before = {str(p): rb.snapshot(p) for p in roots}
    source_root = Path(run["sourceRoot"]).resolve(strict=True)
    manifest = bounded_file(manifest, source_root)
    manifest_sha = ss.file_sha(manifest)
    records = ss.read(manifest)
    cohort = ss.read(Path(run["parentRoot"]) / "cohort.json")
    gallery = bind_rows(records, cohort["gallery"])
    queries = bind_rows(records, cohort["queries"])
    by = {x["caseId"]: x for x in gallery}
    frozen = {p: ss.read(source / (p + "-manifest.json")) for p in ("train", "holdout")}
    for part in frozen.values():
        for row in part:
            original = by[row["caseId"]]
            for image in row["images"]:
                raw = next((x for x in original["images"] if x["slice"] == image["slice"]), None)
                if raw is None or any(raw.get(k) != v for k, v in image.items() if k.endswith("SHA256")):
                    raise ValueError("FROZEN_IMAGE_MAPPING_CHANGED")
    parts = {p: [by[x["caseId"]] for x in rows] for p, rows in frozen.items()}
    parts["queries"] = queries
    groups, counts, geometry_by_case, receipt_files, ratios, coverage, private = {}, {}, {}, {}, {}, {}, {}
    fingerprints = {}
    for part, rows in parts.items():
        groups[part] = {k: set() for k in ("mappedSubject", "dicomSubject", "study", "series", "sourceSlice", "file", "decodedGrayPixels")}
        sizes, areas, neighbors, items = Counter(), [], Counter(), []
        for row in rows:
            gp = bounded_file(row["geometryPath"], source_root)
            geo = ss.read(gp)
            receipt_files[str(gp)] = ss.file_sha(gp)
            geometry_by_case[row["caseId"]] = geo
            for k, values in geometry_binding(row, geo).items():
                groups[part][k].update(values)
            areas.append(fov_ratio(row, geo))
            sanitized = []
            for image in row["images"]:
                for scale in ("tight", "context"):
                    path = bounded_file(image[scale + "Path"], source_root)
                    file_sha = ss.file_sha(path)
                    if file_sha != image[scale + "SHA256"]:
                        raise ValueError("IMAGE_HASH_CHANGED")
                    if str(path) not in fingerprints:
                        fingerprints[str(path)] = rb.fingerprint(path)[0]
                    groups[part]["file"].add(file_sha)
                    groups[part]["decodedGrayPixels"].add(fingerprints[str(path)])
                    with Image.open(path) as im:
                        sizes[str(tuple(im.size))] += 1
                    receipt_files[str(path)] = file_sha
                sanitized.append({k: v for k, v in image.items() if k != "sourceSOPInstanceUID"})
            sample = controls.samples_for([{**row, "images": sanitized}])[0]
            reason = "AVAILABLE" if sample["neighbor"] else "SINGLE_REPRESENTATIVE_SLICE" if len(sanitized) == 1 else "NO_DISTINCT_NEIGHBOR_PIXELS"
            neighbors[reason] += 1
            items.append({"caseId": row["caseId"], "subjectId": row["subjectId"], "geometrySha256": receipt_files[str(gp)],
                          "neighborStatus": reason, "registeredTightContextAreaRatio": areas[-1]})
        counts[part] = {"cases": len(rows), "subjects": len(groups[part]["mappedSubject"]),
                        "cropFiles": sum(len(x["images"]) * 2 for x in rows)}
        ratios[part] = {"cases": len(rows), "tightContextSameSliceBoundCases": len(rows),
                        "outputSizes": dict(sizes), "registeredTightContextAreaRatioQuantiles": np.quantile(areas, [0, .25, .5, .75, 1]).tolist()}
        coverage[part] = {"denominator": len(rows), "reasons": dict(neighbors)}
        private[part] = items
    near = ss.read(old / "near-duplicates-private.json")
    near_details = [near_detail(p, source_root, geometry_by_case) for p in near]
    details = {"counts": counts, "intersections": intersections(groups), "crossFov": ratios, "neighborCoverage": coverage}
    if ss.file_sha(manifest) != manifest_sha or any(rb.snapshot(p) != before[str(p)] for p in roots):
        raise ValueError("AUDIT_INPUT_CHANGED_DURING_EXECUTION")
    # Recheck all external dependencies before sealing the receipt.
    if any(ss.file_sha(p) != sha for p, sha in receipt_files.items()):
        raise ValueError("AUDIT_SOURCE_CHANGED_DURING_EXECUTION")
    binding = {"schema": SCHEMA, "runId": run_id, "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
               "sourceBindingSha256": run["bindingSha256"], "controlsBindingSha256": control_run["bindingSha256"],
               "sourceManifestSha256": manifest_sha, "sourceSnapshots": {p: ss.digest(v) for p, v in before.items()},
               "externalFilesSha256": ss.digest(receipt_files),
               "tools": {"entry": ss.file_sha(ENTRY), "audit": ss.file_sha(__file__), **controls.tools()}}
    binding["bindingSha256"] = ss.digest(binding)
    ss.write(root / "run.json", binding, immutable=True)
    ss.write(root / "dependencies-private.json", receipt_files, immutable=True)
    ss.write(root / "cases-private.json", private, immutable=True)
    ss.write(root / "near-details-private.json", near_details, immutable=True)
    for name, path in (("scripts/run_aic_p1_source_audit.py", ENTRY),
                       ("services/lesion-imaging/scripts/aic_p1_source_audit.py", Path(__file__)),
                       ("services/lesion-imaging/scripts/aic_p1_controls.py", Path(controls.__file__)),
                       ("services/lesion-imaging/scripts/aic_p1_robustness.py", Path(rb.__file__)),
                       ("services/lesion-imaging/scripts/aic_p1_selfsup.py", Path(ss.__file__))):
        target = root / "tools" / name
        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        target.write_bytes(path.read_bytes())
        target.chmod(0o600)
    public = public_result(binding, details, len(near))
    ss.write(root / "public/report.json", public, immutable=True)
    ss.write(root / "public/checksums.json", {"files": {"report.json": ss.file_sha(root / "public/report.json")}}, immutable=True)
    verify_public(root / "public")
    ss.write(root / "PRIVATE-SHA256.json", {"files": rb.snapshot(root)}, immutable=True)
    return {"status": public["status"], "counts": counts, "intersections": details["intersections"],
            "bindingSha256": binding["bindingSha256"], "nearDuplicateStatus": public["nearDuplicateStatus"], "newModelCalls": 0}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    command = sub.add_parser("audit")
    for name in ("source-run", "robustness-run", "controls-run", "manifest", "root", "run-id"):
        command.add_argument("--" + name, required=True)
    command = sub.add_parser("verify-public")
    command.add_argument("--root", required=True)
    args = vars(parser.parse_args())
    name = args.pop("command")
    import json
    print(json.dumps(verify_public(**args) if name == "verify-public" else audit(**args), ensure_ascii=True))


if __name__ == "__main__":
    main()
