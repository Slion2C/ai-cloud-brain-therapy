"""Audit LIDC patient splits and provenance for cross-partition leakage.

This audit is deliberately independent from ranking labels.  It checks the
identifiers that can make a lesion or source study appear in more than one
partition and records whether the training receipts are consistent with the
fixed gallery partition.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path


PARTITIONS = ("gallery", "development", "test")


def read_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def load_records(path: Path) -> list[dict]:
    payload = read_json(path)
    records = payload if isinstance(payload, list) else payload.get("records")
    if not isinstance(records, list) or not records:
        raise ValueError("metadata must contain a non-empty record list")
    return records


def _field_values(fields: dict, name: str) -> list[str]:
    values = fields.get(name) or []
    return [str(item.get("value")) for item in values
            if isinstance(item, dict) and item.get("value") not in (None, "")]


def identity_values(record: dict) -> dict[str, set[str]]:
    """Collect identity/provenance values available in the staged manifest."""
    selected = record.get("selectedAnnotation") or {}
    values: dict[str, set[str]] = defaultdict(set)

    def add(key: str, value):
        if value not in (None, ""):
            values[key].add(str(value))

    for key in ("caseId", "evidenceId", "subjectId", "trackingUID"):
        add(key, record.get(key))
    for key in ("annotationId", "segSOPInstanceUID", "segSHA256", "trackingUID"):
        add(key, selected.get(key))
    for uid in selected.get("sourceInstances") or []:
        add("sourceSOPInstanceUID", uid)
    for reader in selected.get("directSR") or []:
        if not isinstance(reader, dict):
            continue
        for key in ("srSOPInstanceUID", "srSHA256"):
            add(key, reader.get(key))
        fields = reader.get("fields") or {}
        for uid in _field_values(fields, "Source series for segmentation"):
            add("sourceSeriesInstanceUID", uid)
        for uid in _field_values(fields, "Tracking Unique Identifier"):
            add("srTrackingUID", uid)
    for image in record.get("images") or []:
        if not isinstance(image, dict):
            continue
        for key in ("tightSHA256", "contextSHA256"):
            add("cropSHA256", image.get(key))
    return dict(values)


def cross_partition(values_by_partition: dict[str, set[str]]) -> dict[str, list[str]]:
    present = {p for p, values in values_by_partition.items() if values}
    if len(present) <= 1:
        return {}
    return {"partitions": sorted(present), "values": sorted(
        set().union(*(values_by_partition[p] for p in present)))}


def audit_records(records: list[dict]) -> dict:
    partition_by_patient: dict[str, set[str]] = defaultdict(set)
    counts = defaultdict(int)
    identity_maps: dict[str, dict[str, dict[str, set[str]]]] = defaultdict(
        lambda: defaultdict(lambda: defaultdict(set)))
    duplicate_rows: dict[str, list[str]] = defaultdict(list)

    for record in records:
        partition = str(record.get("partition", ""))
        patient = str(record.get("subjectId", ""))
        counts[partition] += 1
        partition_by_patient[patient].add(partition)
        values = identity_values(record)
        for key, items in values.items():
            for value in items:
                identity_maps[key][value][partition].add(str(record.get("caseId")))
        for key in ("caseId", "evidenceId"):
            value = str(record.get(key, ""))
            if value:
                duplicate_rows[f"{key}:{value}"].append(str(record.get("caseId")))

    patient_leaks = {p: sorted(parts) for p, parts in partition_by_patient.items()
                     if len(parts) > 1}
    identity_leaks = {}
    for key, values in identity_maps.items():
        conflicts = {}
        for value, by_partition in values.items():
            conflict = cross_partition(by_partition)
            if conflict:
                conflicts[value] = conflict
        if conflicts:
            identity_leaks[key] = conflicts
    duplicate_ids = {key: rows for key, rows in duplicate_rows.items() if len(rows) > 1}
    patients_by_partition = {
        partition: sorted({str(r.get("subjectId")) for r in records
                           if r.get("partition") == partition})
        for partition in PARTITIONS
    }
    patient_sets = {p: set(v) for p, v in patients_by_partition.items()}
    patient_intersections = {
        f"{left}∩{right}": sorted(patient_sets[left] & patient_sets[right])
        for index, left in enumerate(PARTITIONS)
        for right in PARTITIONS[index + 1:]
    }
    return {
        "recordCounts": dict(counts),
        "patientCounts": {p: len(v) for p, v in patients_by_partition.items()},
        "patientIntersections": patient_intersections,
        "patientPartitionConflicts": patient_leaks,
        "identityCrossPartitionConflicts": identity_leaks,
        "duplicateCaseOrEvidenceIds": duplicate_ids,
        "checkedIdentityTypes": sorted(identity_maps),
        "pass": not patient_leaks and not any(patient_intersections.values())
        and not identity_leaks and not duplicate_ids,
    }


def audit_receipts(records: list[dict], adapter_report: dict | None,
                   fusion_report: dict | None) -> dict:
    by_partition = {
        partition: {str(r.get("caseId")) for r in records
                    if r.get("partition") == partition}
        for partition in PARTITIONS
    }
    result = {"adapter": {}, "fusion": {}}
    if adapter_report:
        counts = adapter_report.get("partitionCounts") or {}
        result["adapter"] = {
            "trainPatients": adapter_report.get("trainPatients"),
            "trainLesions": adapter_report.get("trainLesions"),
            "partitionCounts": counts,
            "declaredTrainingPartition": "gallery",
            "declaredCountsMatchManifest": all(
                int(counts.get(p, -1)) == len(by_partition[p]) for p in PARTITIONS),
            "testUsedForSelection": adapter_report.get("testUsedForSelection"),
        }
    if fusion_report:
        result["fusion"] = {
            "trainQueries": fusion_report.get("trainQueries"),
            "trainPairs": fusion_report.get("trainPairs"),
            "trainingPartition": fusion_report.get("trainingPartition"),
            "testUsedForTraining": fusion_report.get("testUsedForTraining"),
            "declaredDevelopmentQueriesMatchManifest": (
                int(fusion_report.get("trainQueries", -1)) == len(by_partition["development"])),
            "circularProxyFeatures": [name for name in fusion_report.get("features", [])
                                       if name in {"attributeMatchRate", "queryAttributeCompleteness"}],
        }
    return result


def audit_patient_split(path: Path | None) -> dict:
    if path is None:
        return {"provided": False}
    payload = read_json(path)
    partitions = payload.get("partitions") if isinstance(payload, dict) else None
    if not isinstance(partitions, dict) or not partitions:
        raise ValueError("patient split file must contain a partitions object")
    # stage_lidc_rois writes patient -> partition, while some older receipts
    # used partition -> patient map. Accept both and normalize them here.
    owners: dict[str, list[str]] = defaultdict(list)
    if all(str(value) in PARTITIONS for value in partitions.values()):
        for patient, declared in partitions.items():
            owners[str(patient)].append(str(declared))
    else:
        for partition, patients in partitions.items():
            if not isinstance(patients, dict):
                raise ValueError("patient split partitions must be a patient map")
            for patient, declared in patients.items():
                owners[str(patient)].append(str(declared))
                if str(declared) != str(partition):
                    raise ValueError(f"patient split value mismatch: {patient}")
    conflicts = {patient: sorted(set(values)) for patient, values in owners.items()
                 if len(set(values)) != 1}
    invalid_owners = sorted({value for values in owners.values() for value in values
                             if value not in PARTITIONS})
    counts = {partition: sum(values[0] == partition for values in owners.values())
              for partition in PARTITIONS}
    return {
        "provided": True,
        "path": str(path),
        "schema": payload.get("schema"),
        "counts": counts,
        "patientCount": len(owners),
        "partitionConflicts": conflicts,
        "invalidPartitionValues": invalid_owners,
        "pass": not conflicts and not invalid_owners
        and set(value for values in owners.values() for value in values).issubset(PARTITIONS),
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--metadata", type=Path, required=True)
    parser.add_argument("--adapter-report", type=Path)
    parser.add_argument("--fusion-report", type=Path)
    parser.add_argument("--patient-splits", type=Path,
                        help="optional full-catalog patient-splits.json")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    records = load_records(args.metadata)
    split = audit_records(records)
    full_patient_split = audit_patient_split(args.patient_splits)
    if full_patient_split.get("provided") and not full_patient_split.get("pass"):
        split["pass"] = False
    if full_patient_split.get("provided"):
        payload = read_json(args.patient_splits)
        declared = payload["partitions"]
        if all(str(value) in PARTITIONS for value in declared.values()):
            full_map = {str(patient): str(partition) for patient, partition in declared.items()}
        else:
            full_map = {str(patient): str(partition)
                        for partition, patients in declared.items()
                        for patient in patients}
        manifest_map = {str(record.get("subjectId")): str(record.get("partition"))
                        for record in records}
        mismatches = {patient: {"fullCatalog": full_map[patient], "manifest": partition}
                      for patient, partition in manifest_map.items()
                      if patient in full_map and full_map[patient] != partition}
        split["fullCatalogPatientPartitionMismatches"] = mismatches
        if mismatches:
            split["pass"] = False
    receipts = audit_receipts(
        records,
        read_json(args.adapter_report) if args.adapter_report else None,
        read_json(args.fusion_report) if args.fusion_report else None,
    )
    report = {
        "schema": "lidc-split-leakage-audit-v1",
        "createdAt": datetime.now(timezone.utc).isoformat(),
        "metadataPath": str(args.metadata),
        "metadataSHA256": hashlib.sha256(args.metadata.read_bytes()).hexdigest(),
        "technicalOnly": True,
        "splitUnit": "SUBJECT",
        "splitAudit": split,
        "fullCatalogPatientSplit": full_patient_split,
        "receiptAudit": receipts,
        "conclusion": (
            "NO_IDENTIFIER_CROSS_PARTITION_LEAK_FOUND_BUT_PROXY_LABEL_CIRCULARITY_REMAINS"
            if split["pass"] and receipts.get("fusion", {}).get("circularProxyFeatures")
            else "PASS" if split["pass"] else "LEAK_OR_DUPLICATE_REQUIRES_REBUILD"
        ),
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"pass": split["pass"], "conclusion": report["conclusion"],
                      "patientCounts": split["patientCounts"],
                      "crossPartitionIdentityTypes": sorted(split["identityCrossPartitionConflicts"]),
                      "circularProxyFeatures": receipts.get("fusion", {}).get("circularProxyFeatures", [])},
                     ensure_ascii=False))
    if not split["pass"]:
        raise SystemExit(2)


if __name__ == "__main__":
    main()
