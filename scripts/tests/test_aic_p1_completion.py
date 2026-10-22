"""P1.1 asset audit, blind review, arbitration and fixed-pool metrics."""
from __future__ import annotations

import sys
import tempfile
import unittest
import datetime as dt
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "scripts"))
sys.path.insert(0, str(REPO / "scripts" / "tests"))
sys.path.append(str(REPO / "services/lesion-imaging"))

from aic_p0.core import digest, file_sha, now, read, write
from aic_p1 import review
from aic_p1.asset_audit import audit_assets
from aic_p1.workflow import create_child_run, evaluate, replay
from test_aic_p1_workflow import frozen


class P1CompletionTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.parent = Path(self.tmp.name) / "parent"
        self.child = Path(self.tmp.name) / "child"
        self.assets = Path(self.tmp.name) / "assets"
        self.parent.mkdir()
        self.assets.mkdir()
        self.run, self.cohort = frozen(self.parent)

    def registry(self):
        credential = self.assets / "credential.json"
        write(credential, {"professional": True})
        registry = self.assets / "reviewers.json"
        write(registry, {"reviewers": [
            {"id": "rad-a", "human": True, "status": "VERIFIED", "role": "radiologist", "domains": ["imaging"],
             "verifiedAt": now(), "credentialEvidence": "credential.json", "credentialEvidenceSha256": file_sha(credential)},
            {"id": "rad-b", "human": True, "status": "VERIFIED", "role": "radiologist", "domains": ["imaging"],
             "verifiedAt": now(), "credentialEvidence": "credential.json", "credentialEvidenceSha256": file_sha(credential)},
            {"id": "rad-c", "human": True, "status": "VERIFIED", "role": "radiologist", "domains": ["imaging"],
             "verifiedAt": now(), "credentialEvidence": "credential.json", "credentialEvidenceSha256": file_sha(credential)},
        ]})
        return registry

    def submit(self, pack_path, reviewer_id, registry, differing=False):
        pack = read(pack_path)
        tasks = []
        for index, task in enumerate(pack["tasks"]):
            relevance = 2 if int(digest([task["context"]["queryCaseId"], task["context"]["candidateCaseId"]])[:2], 16) % 2 == 0 else 1
            if differing and index == 0:
                relevance = 0
            task = dict(task)
            task["answer"] = {"relevance": relevance, "reason": "radiologist review"}
            task["reason"] = "radiologist review"
            task["annotatedAt"] = now()
            task["confirmed"] = True
            tasks.append(task)
        submission = self.assets / (reviewer_id + "-submission.json")
        write(submission, {"schema": pack["schema"], "runId": pack["runId"],
                           "bindingSha256": pack["bindingSha256"], "planSha256": pack["planSha256"],
                           "packId": pack["packId"], "role": pack["role"], "reviewerId": reviewer_id,
                           "tasks": tasks})
        return review.import_submission(self.child, submission, registry)

    def test_child_run_binds_parent_and_missing_assets_block(self):
        receipt = create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4")
        self.assertEqual(receipt["runId"], "aic-p1-20261017-v4")
        child = read(self.child / "run.json")
        self.assertEqual(child["parentRunId"], self.run["runId"])
        self.assertEqual(child["parentBindingSha256"], self.run["bindingSha256"])
        audit = read(self.child / "asset-audit.json")
        self.assertEqual(audit["verifiedCount"], 0)
        self.assertGreaterEqual(audit["blockedCount"], 5)
        self.assertFalse((self.parent / "asset-audit.json").exists())

    def test_audit_rejects_non_numeric_query_vector_manifest(self):
        mapping = self.assets / "rows.json"
        write(mapping, [{"queryId": q["queryId"], "caseId": q["caseId"], "subjectId": q["subjectId"],
                         "partition": q["partition"]} for q in self.cohort["queries"]])
        vector = self.assets / "query.json"
        write(vector, {"fake": True})
        manifest = self.assets / "asset-manifest.json"
        write(manifest, {"schema": "aic-p1-asset-manifest-v1", "required": ["original100_query_vectors"], "assets": [{
            "id": "original100_query_vectors", "path": "query.json", "kind": "query_vectors", "numeric": False,
            "sha256": file_sha(vector), "rowMappingPath": "rows.json", "rowMappingSha256": file_sha(mapping),
            "shape": [100, 1024], "protocol": "original100"}]})
        receipt = audit_assets(self.assets, self.assets / "audit.json", self.cohort,
                               run={"versions": {"models": {"encoder": "revision"}, "preprocessing": "pipeline"}},
                               manifest=manifest)
        self.assertEqual(receipt["verifiedCount"], 0)
        self.assertIn("ASSET_NUMERIC_ARRAY_REQUIRED", {b["reason"] for b in receipt["blockers"]})

    def test_blind_review_arbitration_and_fixed_pool_metrics(self):
        create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4")
        # The fixture is a v1 parent; child creation still binds to it and uses current tools.
        review.export(self.child)
        registry = self.registry()
        packs = {read(p)["role"]: p for p in (self.child / "reviews" / "p1-packs").glob("p1-*.json")}
        self.assertTrue(all("ranking" not in task["context"] and "method" not in task["context"]
                            for task in read(packs["A"])["tasks"]))
        self.submit(packs["A"], "rad-a", registry)
        self.submit(packs["B"], "rad-b", registry, differing=True)
        state = read(self.child / "reviews" / "p1-status.json")
        self.assertGreater(state["disputedPairs"], 0)
        self.assertEqual(state["arbitrationStatus"], "DISPUTED")
        arbitration = list((self.child / "reviews" / "p1-packs").glob("p1-arbitration-*.json"))
        self.assertEqual(len(arbitration), 1)
        self.submit(arbitration[0], "rad-c", registry)
        state = read(self.child / "reviews" / "p1-status.json")
        self.assertEqual(state["status"], "COMPLETE")
        self.assertEqual(state["arbitrationStatus"], "ADJUDICATED")
        replay(self.child)
        report = evaluate(self.child)
        fixed = [r for r in report["results"] if r["scope"] == "fixed_pool" and r["method"] == "image"]
        self.assertTrue(fixed)
        self.assertIsNotNone(fixed[0]["technicalMetrics"])
        self.assertIsNone(next(r for r in report["results"] if r["scope"] == "full_gallery" and r["method"] == "image")["technicalMetrics"])

    def test_verified_ranking_export_unlocks_only_bound_fixed_pool_method(self):
        ranking = self.assets / "structured.json"
        write(ranking, {"schema": "aic-p1-ranking-export-v1", "methodId": "structured_v4",
                        "rows": [{"queryId": q["queryId"], "ranking": list(q["pool"])} for q in self.cohort["queries"]]})
        manifest = self.assets / "asset-manifest.json"
        write(manifest, {"schema": "aic-p1-asset-manifest-v1", "required": ["structured_v4_query_channels"],
                         "assets": [{"id": "structured_v4_query_channels", "path": "structured.json",
                                     "kind": "ranking_export", "numeric": False, "methodId": "structured_v4",
                                     "sha256": file_sha(ranking), "protocol": "original100"}]})
        create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4", manifest=manifest)
        child = read(self.child / "run.json")
        method = next(m for m in child["methods"] if m["id"] == "structured_v4")
        self.assertEqual(method["scopeBlockers"]["fixed_pool"], [])
        replay(self.child)
        result = read(next((self.child / "rankings" / "fixed_pool" / "structured_v4").glob("*.json")))
        self.assertEqual(result["result"]["status"], "REPLAYED")

    def test_resolved_labels_are_hash_bound(self):
        create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4")
        review.export(self.child)
        registry = self.registry()
        packs = {read(p)["role"]: p for p in (self.child / "reviews" / "p1-packs").glob("p1-*.json")}
        self.submit(packs["A"], "rad-a", registry)
        self.submit(packs["B"], "rad-b", registry)
        labels = read(self.child / "reviews" / "p1-labels.json")
        key = next(iter(labels["labels"]))
        labels["labels"][key] = 2 if labels["labels"][key] != 2 else 0
        write(self.child / "reviews" / "p1-labels.json", labels)
        self.assertNotEqual(digest(labels["labels"]), labels["labelsSha256"])
        with self.assertRaisesRegex(ValueError, "LABELS_TAMPERED"):
            review.labels(self.child)
        replay(self.child)
        with self.assertRaisesRegex(ValueError, "LABELS_TAMPERED"):
            evaluate(self.child)

    def test_preview_manifest_is_bound_and_rejects_duplicate_or_outside_pairs(self):
        create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4")
        preview = self.assets / "preview.bin"
        preview.write_bytes(b"synthetic-preview")
        pair = {"queryId": self.cohort["queries"][0]["queryId"],
                "candidateId": self.cohort["queries"][0]["pool"][0]}
        item = {"path": preview.name, "sha256": file_sha(preview)}
        manifest = self.assets / "preview.json"
        write(manifest, {"schema": "aic-p1-preview-manifest-v1", "runId": "aic-p1-20261017-v4",
                         "bindingSha256": read(self.child / "run.json")["bindingSha256"],
                         "scope": "fixed_pool", "pairCount": 1,
                         "pairs": [{**pair, "query": item, "candidate": item}]})
        receipt = review.export(self.child)
        self.assertEqual(receipt["status"], "PENDING_PREVIEW_ASSETS")
        packs = list((self.child / "reviews" / "p1-packs").glob("p1-a-*.json"))
        self.assertEqual(receipt["previewPairs"], 0)
        with self.assertRaisesRegex(ValueError, "P1_PREVIEW_POOL_INCOMPLETE"):
            review._preview_map(manifest, read(self.child / "run.json"),
                               [(q["queryId"], c) for q, c in review.pairs(self.cohort)])

        duplicate = dict(read(manifest))
        duplicate["pairCount"] = 2
        duplicate["pairs"] = duplicate["pairs"] * 2
        duplicate_path = self.assets / "duplicate.json"
        write(duplicate_path, duplicate)
        with self.assertRaisesRegex(ValueError, "P1_PREVIEW_DUPLICATE_PAIR"):
            review._preview_map(duplicate_path, read(self.child / "run.json"),
                               [(q["queryId"], c) for q, c in review.pairs(self.cohort)])

        outside = dict(read(manifest))
        outside["pairs"] = [{**pair, "candidateId": "not-in-pool", "query": item, "candidate": item}]
        outside_path = self.assets / "outside.json"
        write(outside_path, outside)
        with self.assertRaisesRegex(ValueError, "P1_PREVIEW_PAIR_OUTSIDE_POOL"):
            review._preview_map(outside_path, read(self.child / "run.json"),
                               [(q["queryId"], c) for q, c in review.pairs(self.cohort)])

    def test_review_status_reports_missing_confirmation_and_handoff_verifier(self):
        create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4")
        review.export(self.child)
        self.assertEqual(review.verify_handoff(self.child)["status"], "PASS")
        registry = self.registry()
        pack = next((self.child / "reviews" / "p1-packs").glob("p1-a-*.json"))
        data = read(pack)
        tasks = []
        for index, task in enumerate(data["tasks"]):
            task = dict(task)
            task["answer"] = {"relevance": 1, "reason": "radiologist review"}
            task["reason"] = "radiologist review"
            task["annotatedAt"] = now()
            task["confirmed"] = index != 0
            tasks.append(task)
        submission = self.assets / "partial.json"
        write(submission, {"schema": data["schema"], "runId": data["runId"],
                           "bindingSha256": data["bindingSha256"], "planSha256": data["planSha256"],
                           "packId": data["packId"], "role": data["role"], "reviewerId": "rad-a",
                           "tasks": tasks})
        result = review.import_submission(self.child, submission, registry)
        self.assertEqual(result["status"], "IMPORTED")
        state = read(self.child / "reviews" / "p1-status.json")
        self.assertEqual(state["missingConfirmationTasks"], 1)
        self.assertEqual(state["status"], "PENDING")
        self.assertEqual(state["completedByRole"]["A"], 3)
        self.assertEqual(state["pendingByRole"]["A"], 1)

    def test_reviewer_verification_must_precede_annotation(self):
        create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4")
        review.export(self.child)
        pack = read(next((self.child / "reviews" / "p1-packs").glob("p1-a-*.json")))
        future = (dt.datetime.now(dt.timezone.utc) + dt.timedelta(minutes=2)).isoformat()
        credential = self.assets / "credential-future.json"
        write(credential, {"professional": True})
        registry = self.assets / "reviewers-future.json"
        write(registry, {"schema": "aic-p1-reviewer-registry-v1", "status": "READY", "reviewers": [
            {"id": "rad-a", "human": True, "status": "VERIFIED", "role": "radiologist", "domains": ["imaging"],
             "verifiedAt": future, "credentialEvidence": credential.name, "credentialEvidenceSha256": file_sha(credential)}
        ]})
        tasks = []
        for task in pack["tasks"]:
            task = dict(task)
            task["answer"] = {"relevance": 1, "reason": "radiologist review"}
            task["reason"] = "radiologist review"
            task["annotatedAt"] = now()
            task["confirmed"] = True
            tasks.append(task)
        submission = self.assets / "future-review.json"
        write(submission, {"schema": pack["schema"], "runId": pack["runId"],
                           "bindingSha256": pack["bindingSha256"], "planSha256": pack["planSha256"],
                           "packId": pack["packId"], "role": pack["role"], "reviewerId": "rad-a",
                           "tasks": tasks})
        with self.assertRaisesRegex(ValueError, "REVIEWER_NOT_VERIFIED_AT_ANNOTATION"):
            review.import_submission(self.child, submission, registry)

    def test_identical_submission_is_idempotent_and_conflict_is_retained(self):
        create_child_run(self.parent, self.child, self.assets, "aic-p1-20261017-v4")
        review.export(self.child)
        registry = self.registry()
        pack = next((self.child / "reviews" / "p1-packs").glob("p1-a-*.json"))
        self.submit(pack, "rad-a", registry)
        submission = self.assets / "rad-a-submission.json"
        self.assertEqual(review.import_submission(self.child, submission, registry)["status"], "ALREADY_IMPORTED")
        data = read(submission)
        data["tasks"][0] = dict(data["tasks"][0])
        data["tasks"][0]["answer"] = {"relevance": 0, "reason": "changed review"}
        data["tasks"][0]["reason"] = "changed review"
        write(submission, data)
        self.assertEqual(review.import_submission(self.child, submission, registry)["status"], "IMPORTED")
        self.assertEqual(len(list((self.child / "reviews" / "p1-imports").glob("*.json"))), 2)
        self.assertGreater(read(self.child / "reviews" / "p1-status.json")["disputedPairs"], 0)


if __name__ == "__main__":
    unittest.main()
