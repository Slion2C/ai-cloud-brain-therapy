#!/usr/bin/env python3
"""Prepare authorized AIC publisher references and blinded private workpackages.

No source path is inspected until authorization succeeds. Only explicitly
declared, officially verified files are read. Publisher observations remain
private PUBLISHER_LABEL references; no acuity-to-ESI mapping, instruction-table
patient mapping, human review, predictions or training independence is inferred.
Reports contain aggregate counts, digests and fixed codes only.
"""
from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import io
import json
import os
import re
import stat
from collections import Counter
from pathlib import Path

import aic_source_access as access
import prepare_aic_evidence as evidence
from aic_task_compatibility import build_task_compatibility_report

SCHEMA = "aic-source-preparation-v1"
_SUPPORTED = {("mimic-iv-ed", "2.2"), ("mietic", "1.0.0")}
_DEFERRED_IMAGING = {"vindr-cxr", "vindr", "lidc", "lidc-idri", "ct"}
_CONTEXT_FIELDS = ("chiefcomplaint", "temperature", "heartrate", "resprate", "o2sat", "sbp", "dbp", "pain")
_UNMET = ["PUBLISHER_LABELS_NOT_PROJECT_DOUBLE_REVIEW", "TASK_LABEL_MAPPING_REQUIRES_REVIEW",
          "REAL_MODEL_PREDICTIONS_REQUIRED", "TRAINING_OVERLAP_UNKNOWN"]


class PreparationBlocked(Exception):
    """A fixed reason code, never a raw path, value or exception message."""


def _digest(value) -> str:
    return hashlib.sha256(evidence.canonical_json(value).encode("utf-8")).hexdigest()


def _report() -> dict:
    return {"schema": SCHEMA, "status": "PREPARATION_BLOCKED", "sourceReady": False,
            "clinicalStatus": "UNSCORABLE", "clinicalMetricsEligible": False,
            "containsRawPatientData": False, "containsRawModelResponses": False,
            "trainingOverlap": "UNKNOWN", "reasonCodes": [], "knownUnmetConditions": _UNMET.copy()}


def _source_key(value: str) -> tuple[str, str]:
    if not isinstance(value, str) or value.count("@") != 1:
        raise PreparationBlocked("SOURCE_ARGUMENT_INVALID")
    source_id, version = value.split("@")
    if not source_id or not version or source_id != source_id.strip() or version != version.strip():
        raise PreparationBlocked("SOURCE_ARGUMENT_INVALID")
    return source_id, version


def _freeze_name(value: str) -> None:
    parts, code = access._relative_parts(value)
    if code or len(parts) != 1 or re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]{0,79}", value) is None:
        raise PreparationBlocked("FREEZE_NAME_INVALID")


def _read_verified_bytes(path: Path, expected: str) -> bytes:
    """Bind parsed bytes to the approved digest and reject source links again."""
    before = access._path_info(path)
    if not stat.S_ISREG(before.st_mode):
        raise PreparationBlocked("NONREGULAR_SOURCE_FILE")
    flags = os.O_RDONLY | getattr(os, "O_BINARY", 0) | getattr(os, "O_NOFOLLOW", 0) | getattr(os, "O_NONBLOCK", 0)
    descriptor = os.open(path, flags)
    try:
        opened = os.fstat(descriptor)
        after = access._path_info(path)
        if not stat.S_ISREG(opened.st_mode) or len({(item.st_dev, item.st_ino) for item in (before, opened, after)}) != 1:
            raise PreparationBlocked("SOURCE_FILE_CHANGED")
        with os.fdopen(descriptor, "rb", closefd=False) as stream:
            data = stream.read()
    finally:
        os.close(descriptor)
    if hashlib.sha256(data).hexdigest() != expected:
        raise PreparationBlocked("SOURCE_FILE_CHANGED")
    return data


def _header(value: str) -> str:
    value = value.strip().lstrip("\ufeff")
    # The publisher validation CSV has a known mangled subject_id header.
    # Normalize that header only; never infer a patient from clinical text.
    if value.lower() in {"subject_id", "ï»¿subject_id", "ï»¿ubject_id"}:
        return "subject_id"
    return value.lower()


def _read_table(root: Path, row: dict) -> list[dict]:
    parts, _ = access._relative_parts(row["relativePath"])
    data = _read_verified_bytes(root.joinpath(*parts), row["sha256"])
    if parts[-1].endswith(".gz"):
        data = gzip.decompress(data)
    rows = csv.reader(io.StringIO(data.decode("utf-8-sig"), newline=""))
    original = next(rows, None)
    if not original:
        raise PreparationBlocked("SOURCE_TABLE_HEADER_MISSING")
    header = [_header(field) for field in original]
    if len(set(header)) != len(header) or any(not field for field in header):
        raise PreparationBlocked("SOURCE_TABLE_HEADER_AMBIGUOUS")
    result = []
    for values in rows:
        record = {field: values[index] if index < len(values) else None for index, field in enumerate(header)}
        if len(values) > len(header):
            record["_extra_values"] = values[len(header):]
        if values == original:
            record["_repeated_header"] = True
        result.append(record)
    return result


def _declared_table(files: list[dict], names: tuple[str, ...], *, required=True) -> dict | None:
    matches = [row for row in files if row["relativePath"].replace("\\", "/").split("/")[-1] in names]
    if len(matches) > 1:
        raise PreparationBlocked("SOURCE_TABLE_SELECTION_AMBIGUOUS")
    if not matches and required:
        raise PreparationBlocked("REQUIRED_TABLE_NOT_DECLARED")
    return matches[0] if matches else None


def _value(row: dict, field: str):
    value = row.get(field)
    return value if isinstance(value, str) and value.strip() else None


def _subject(row: dict) -> str | None:
    value = _value(row, "subject_id")
    return f"mimic:{value.strip()}" if value and not row.get("_repeated_header") else None


def _acuity(value) -> bool:
    return isinstance(value, str) and re.fullmatch(r"[1-5]", value.strip()) is not None


def _extract(root: Path, source_id: str, version: str, files: list[dict]) -> tuple[list[dict], list[dict]]:
    names = ("triage.csv", "triage.csv.gz") if source_id == "mimic-iv-ed" else ("MIETIC-validate-samples.csv",)
    table = _declared_table(files, names)
    records = _read_table(root, table)
    consumed = [table]
    context = {}
    if source_id == "mimic-iv-ed":
        encounters = _declared_table(files, ("edstays.csv", "edstays.csv.gz"), required=False)
        if encounters:
            consumed.append(encounters)
            for row in _read_table(root, encounters):
                key = (_subject(row), _value(row, "stay_id"))
                if all(key):
                    context[key] = None if key in context else {field: _value(row, field) for field in ("gender", "arrival_transport") if _value(row, field)}
    labels = []
    occurrences = Counter()
    for row in records:
        subject = _subject(row)
        reasons = []
        if subject is None:
            reasons.append("MISSING_SUBJECT_ID")
        if row.get("_repeated_header"):
            reasons.append("REPEATED_HEADER_ROW")
        acuity = _value(row, "acuity")
        if not _acuity(acuity):
            reasons.append("PUBLISHER_ACUITY_MISSING_OR_INVALID")
        blind = {field: _value(row, field) for field in _CONTEXT_FIELDS if _value(row, field)}
        encounter_key = (subject, _value(row, "stay_id"))
        if encounter_key in context:
            if context[encounter_key] is None:
                reasons.append("AMBIGUOUS_ENCOUNTER_CONTEXT")
            else:
                blind.update(context[encounter_key])
        if not blind:
            reasons.append("MISSING_BLIND_CONTEXT")
        reference = {"acuity": acuity}
        if source_id == "mietic":
            decision = _value(row, "final decision")
            reference["finalDecision"] = decision
            reference["expertOpinions"] = {f"expert{number}": _value(row, f"expert {number} opinion") for number in (1, 2, 3)}
            if decision == "REMOVE":
                reasons.append("PUBLISHER_REMOVE")
            elif decision != "RETAIN":
                reasons.append("PUBLISHER_DECISION_MISSING_OR_INVALID")
        content = _digest({"source": source_id, "version": version, "record": row})
        occurrence = occurrences[content]
        occurrences[content] += 1
        if occurrence:
            reasons.append("DUPLICATE_SOURCE_RECORD")
        locator = f"content:{content}:occurrence:{occurrence}"
        case_id = evidence.sha256_str(f"triage:{subject or ''}:{locator}")[:16]
        labels.append({
            "schema": "aic-publisher-reference-v1", "caseId": case_id, "recordSha256": content,
            "domain": "triage", "subjectId": subject, "sourceLabelStatus": "PUBLISHER_LABEL",
            "source": source_id, "sourceVersion": version, "sourceFileSha256": table["sha256"],
            "locator": locator, "fields": blind, "publisherReference": reference, "rawSourceRow": row,
            "excluded": bool(reasons), "exclusionReasons": reasons,
            "projectReviewStatus": "PENDING", "clinicalScorable": False,
        })
    return labels, consumed


def _reject_links(path: Path) -> None:
    """Check existing output ancestors without following links/reparse points."""
    for probe in reversed((path, *path.parents)):
        try:
            info = probe.lstat()
        except FileNotFoundError:
            continue
        if access._is_link(info):
            raise PreparationBlocked("OUTPUT_SYMLINK_REJECTED")


def _private_directories(path: Path) -> None:
    _reject_links(path)
    missing = []
    probe = path
    while not probe.exists():
        missing.append(probe)
        probe = probe.parent
    for directory in reversed(missing):
        directory.mkdir(mode=0o700)
        os.chmod(directory, 0o700)
    os.chmod(path, 0o700)


def _preflight_freeze(out_root: Path, freeze_name: str) -> None:
    target = out_root / freeze_name
    _reject_links(target)
    if not target.exists():
        return
    expected = {"manifest.json", "private/patient-map.json", "private/patient-splits.json",
                "source-labels/triage.json", "blind-workpackages/triage.json"}
    actual = set()
    for directory, directories, files in os.walk(target, followlinks=False):
        for name in directories + files:
            _reject_links(Path(directory) / name)
        actual.update((Path(directory) / name).relative_to(target).as_posix() for name in files)
    if actual != expected:
        raise PreparationBlocked("FREEZE_CONTENT_CHANGED")


def prepare_sources(source_registry, *, source: str, source_root, out_root,
                    freeze_name: str, seed: int = 42, task_inputs=None) -> dict:
    """Prepare one selected source, returning only an aggregate safe report."""
    report = _report()
    try:
        _freeze_name(freeze_name)
        if not isinstance(seed, int) or isinstance(seed, bool):
            raise PreparationBlocked("SEED_INVALID")
        source_id, version = _source_key(source)
        authorization = access.authorize_source(source_registry, source_id, version)
        if not authorization["authorized"]:
            report["reasonCodes"] = authorization["reasons"]
            return report
        if (source_id, version) not in _SUPPORTED:
            raise PreparationBlocked("IMAGING_PATIENT_IDENTITY_REQUIRES_REVIEW" if source_id in _DEFERRED_IMAGING else "SOURCE_ADAPTER_NOT_IMPLEMENTED")
        verification = access.verify_source_files(source_registry, source_id, version, source_root)
        if not verification["verified"]:
            report["reasonCodes"] = verification["reasons"]
            return report
        report["sourceReady"] = True
        source_row = next(row for row in source_registry["sources"] if row["sourceId"] == source_id and row["version"] == version)
        root = Path(os.path.abspath(os.fspath(source_root)))
        output = Path(os.path.abspath(os.fspath(out_root)))
        if output.is_relative_to(root) or (output / freeze_name).is_relative_to(root):
            raise PreparationBlocked("OUTPUT_INSIDE_SOURCE_REJECTED")
        labels, consumed = _extract(root, source_id, version, source_row["officialChecksum"]["files"])
        if not labels:
            raise PreparationBlocked("SOURCE_TABLE_EMPTY")
        subjects = {label["subjectId"] for label in labels if label["subjectId"] is not None}
        subject_split = evidence.build_mimic_splits(subjects, seed, ratios=(60, 20, 20))
        for label in labels:
            label["split"] = subject_split.get(label["subjectId"])
        conflicts, checked = evidence.detect_cross_partition(
            [label for label in labels if label["subjectId"] is not None], subject_split, ("subjectId", "caseId"))
        if conflicts:
            raise PreparationBlocked("PATIENT_SPLIT_LEAKAGE")
        cross_partition = {"pass": True, "checkedFields": sorted(checked), "conflictCount": 0,
                           "rowsWithoutPatientIdentity": len(labels) - sum(label["subjectId"] is not None for label in labels)}
        counts = Counter(subject_split.values())
        shortfall = {"triageTest": max(0, 20 - counts["test"]), "triageDevelopment": max(0, 10 - counts["development"])}
        overlap = {"status": "UNKNOWN", "clinicalScorable": False, "reasonCodes": ["TRAINING_OVERLAP_UNKNOWN"]}
        # Source bytes were already bound to approved hashes. Build the common
        # manifest without rereading source paths, then bind relative digests.
        manifest = evidence.build_manifest(
            freeze_name=freeze_name, seed=seed, subject_split=subject_split, source_files=[],
            derived_relations=[], cross_partition=cross_partition, training_overlap=overlap,
            shortfall=shortfall)
        manifest.update({
            "preparationSchema": SCHEMA, "preparationToolSha256": evidence.sha256_file(Path(__file__)),
            "sourceFileSha256": {row["relativePath"]: row["sha256"] for row in consumed},
            "inputFingerprint": _digest(sorted((row["relativePath"], row["sha256"]) for row in consumed)),
            "sourceAccessRegistrySha256": _digest(source_registry),
            "taskCompatibility": build_task_compatibility_report(task_inputs),
            "splitStrategy": "SHA256_SHARED_MIMIC_SUBJECT_60_20_20",
            "sourceRowDenominator": len(labels), "publisherLabelStatus": "PUBLISHER_LABEL",
            "clinicalMetricsEligible": False,
            "limitations": _UNMET.copy(),
        })
        _preflight_freeze(output, freeze_name)
        _private_directories(output)
        freeze = evidence.write_private_bundle(output, freeze_name, manifest, {"triage": labels}, subject_split)
        frozen_manifest = json.loads((freeze / "manifest.json").read_text(encoding="utf-8"))
        exclusion_counts = Counter(code for label in labels for code in label["exclusionReasons"])
        decisions = Counter(label["publisherReference"].get("finalDecision") for label in labels)
        report.update({
            "status": "FROZEN_FOR_LABEL_REVIEW", "sourceRows": len(labels), "sourceRowDenominator": len(labels),
            "publisherLabelRows": len(labels), "subjectCount": len(subjects), "splitCounts": manifest["splitCounts"],
            "rowSplitCounts": {split: sum(label["split"] == split for label in labels) for split in evidence.SPLIT_NAMES},
            "rowsWithoutPatientIdentity": sum(label["subjectId"] is None for label in labels),
            "excludedRows": sum(label["excluded"] for label in labels), "exclusionCounts": dict(sorted(exclusion_counts.items())),
            "publisherDecisionCounts": {name: decisions[name] for name in ("RETAIN", "REMOVE")},
            "crossPartitionPass": True, "shortfall": shortfall,
            "inputFingerprint": manifest["inputFingerprint"], "freezeFingerprint": frozen_manifest["contentFingerprint"],
            "outputsSha256": frozen_manifest["outputsSha256"], "taskCompatibility": manifest["taskCompatibility"],
        })
        if any(not label["fields"] for label in labels):
            report["knownUnmetConditions"].append("BLIND_CONTEXT_INCOMPLETE")
        if source_id == "mietic":
            report["knownUnmetConditions"].append("MIETIC_INSTRUCTIONS_PATIENT_MAPPING_NOT_INFERRED")
            if len(labels) != 50:
                report["knownUnmetConditions"].append("MIETIC_PUBLISHED_50_ROW_COUNT_NOT_MET")
    except PreparationBlocked as exc:
        report["reasonCodes"] = [exc.args[0]]
    except access._UnsafeSource:
        report["reasonCodes"] = ["SOURCE_PATH_UNSAFE"]
    except FileExistsError:
        report["reasonCodes"] = ["FREEZE_CONTENT_CHANGED"]
    except (OSError, ValueError, TypeError, UnicodeError, csv.Error, EOFError):
        report["reasonCodes"] = ["SOURCE_PREPARATION_FAILED"]
    return report


class _Parser(argparse.ArgumentParser):
    def error(self, message):
        raise PreparationBlocked("ARGUMENTS_INVALID")


def _outside_source(path, source_root) -> Path:
    target = Path(os.path.abspath(os.fspath(path)))
    root = Path(os.path.abspath(os.fspath(source_root)))
    if target.is_relative_to(root):
        raise PreparationBlocked("DECLARATION_OR_REPORT_INSIDE_SOURCE_REJECTED")
    return target


def main(argv: list[str] | None = None) -> int:
    parser = _Parser(description="Prepare authorized AIC source references without clinical scoring")
    parser.add_argument("--source-access-registry", required=True)
    parser.add_argument("--source", required=True)
    parser.add_argument("--source-root", required=True)
    parser.add_argument("--out-root", required=True)
    parser.add_argument("--freeze-name", required=True)
    parser.add_argument("--task-inputs")
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--report", required=True)
    report = _report()
    report_path = None
    try:
        args = parser.parse_args(argv)
        _freeze_name(args.freeze_name)
        registry_path = _outside_source(args.source_access_registry, args.source_root)
        report_path = _outside_source(args.report, args.source_root)
        _reject_links(registry_path)
        source_registry = json.loads(registry_path.read_text(encoding="utf-8"))
        # Optional task declarations never become model/reviewer context.
        task_inputs = None
        if args.task_inputs:
            task_path = _outside_source(args.task_inputs, args.source_root)
            _reject_links(task_path)
            task_inputs = json.loads(task_path.read_text(encoding="utf-8"))
        report = prepare_sources(source_registry, source=args.source, source_root=args.source_root,
                                 out_root=args.out_root, freeze_name=args.freeze_name,
                                 seed=args.seed, task_inputs=task_inputs)
        _reject_links(report_path)
        _private_directories(report_path.parent)
        if report_path.exists():
            if not report_path.is_file() or json.loads(report_path.read_text(encoding="utf-8")) != report:
                raise PreparationBlocked("REPORT_CONTENT_CHANGED")
        else:
            with report_path.open("x", encoding="utf-8") as stream:
                json.dump(report, stream, ensure_ascii=False, indent=2)
                stream.write("\n")
            os.chmod(report_path, 0o600)
    except PreparationBlocked as exc:
        report = _report()
        report["reasonCodes"] = [exc.args[0]]
    except (OSError, ValueError, TypeError, UnicodeError):
        report = _report()
        report["reasonCodes"] = ["DECLARATION_OR_REPORT_INVALID"]
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["status"] == "FROZEN_FOR_LABEL_REVIEW" else 2


if __name__ == "__main__":
    raise SystemExit(main())
