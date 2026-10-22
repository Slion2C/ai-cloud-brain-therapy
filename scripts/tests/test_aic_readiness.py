"""Synthetic readiness tests; no clinical data, secrets or model calls."""
from __future__ import annotations

import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import aic_source_access as access
import prepare_aic_readiness as readiness


def source(access_status="PENDING", checksum_status="PENDING"):
    return {
        "sourceId": "synthetic-source",
        "version": "v1",
        "accessStatus": access_status,
        "credentialingVerified": access_status == "VERIFIED",
        "trainingVerified": access_status == "VERIFIED",
        "duaVerified": access_status == "VERIFIED",
        "verifiedAt": "2026-10-12T08:00:00Z" if access_status == "VERIFIED" else None,
        "attestationSha256": "a" * 64 if access_status == "VERIFIED" else None,
        "officialChecksum": {"status": checksum_status,
                             "manifestSha256": "b" * 64 if checksum_status == "VERIFIED" else None,
                             "files": []},
    }


def registry(source_row=None):
    return {"schema": access.SCHEMA, "sources": [source_row or source()]}


def tasks(label_status="PENDING"):
    return {
        "triage": {"productFields": ["actualDepartment"],
                    "referenceFields": ["expectedDepartment"], "labelStatus": label_status},
        "lab": {"productFields": ["actualAbnormalItems"],
                 "referenceFields": ["expectedAbnormalItems"], "labelStatus": label_status},
        "prescription": {"productFields": ["actualCovered"],
                          "referenceFields": ["expectedCovered"], "labelStatus": label_status},
        "imaging": {"productFields": ["actualCtLesionRelevance"],
                     "referenceFields": ["expectedCtLesionRelevance"], "labelStatus": label_status},
    }


class ReadinessReportTest(unittest.TestCase):
    def test_pending_access_is_blocked_without_touching_source_root(self):
        report = readiness.build_readiness_report(registry(), tasks(),
                                                   verification_roots={"synthetic-source@v1": object()},
                                                   verify_sources=["synthetic-source@v1"])
        self.assertEqual(report["status"], "PREPARATION_BLOCKED")
        self.assertFalse(report["clinicalMetricsEligible"])
        self.assertIn("SOURCE_ACCESS_BLOCKED", report["reasonCodes"])
        self.assertEqual(report["sourceAccess"]["fileVerificationRequested"], 1)
        self.assertEqual(report["sourceAccess"]["filesVerifiedSources"], 0)

    def test_semantically_compatible_tasks_still_need_labels(self):
        report = readiness.build_readiness_report(registry(), tasks("LABELED"))
        self.assertEqual(report["status"], "PREPARATION_BLOCKED")
        self.assertFalse(report["clinicalMetricsEligible"])
        self.assertEqual(report["taskCompatibility"]["summary"]["status"], "COMPATIBLE")

    def test_verified_source_files_require_explicit_selection_and_match(self):
        with tempfile.TemporaryDirectory(prefix="aic-readiness-synthetic-") as directory:
            root = Path(directory)
            payload = b"synthetic-readiness-content"
            (root / "sample.bin").write_bytes(payload)
            verified = source("VERIFIED", "VERIFIED")
            verified["officialChecksum"]["files"] = [{
                "relativePath": "sample.bin", "sha256": hashlib.sha256(payload).hexdigest()}]
            report = readiness.build_readiness_report(
                registry(verified), tasks("LABELED"),
                verification_roots={"synthetic-source@v1": root},
                verify_sources=["synthetic-source@v1"])
            self.assertEqual(report["status"], "READY_FOR_LABEL_REVIEW")
            self.assertEqual(report["sourceAccess"]["filesVerifiedSources"], 1)
            serialized = json.dumps(report)
            self.assertNotIn(str(root), serialized)
            self.assertNotIn("sample.bin", serialized)

    def test_invalid_task_semantics_remain_blocked(self):
        descriptor = tasks("LABELED")
        descriptor["triage"] = {"productFields": ["actualEsi"],
                                 "referenceFields": ["acuity"], "labelStatus": "LABELED"}
        report = readiness.build_readiness_report(registry(), descriptor)
        self.assertIn("TASK_COMPATIBILITY_BLOCKED", report["reasonCodes"])
        self.assertFalse(report["clinicalMetricsEligible"])


if __name__ == "__main__":
    unittest.main()
