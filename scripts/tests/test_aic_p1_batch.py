"""Bounded CUDA batches, source previews and full-gallery replay regressions."""
import copy
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
import subprocess

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from aic_p0.core import digest, file_sha, read, write
from aic_p1 import batch, previews, review
from aic_p1.asset_audit import _ranking_export
from aic_p1.workflow import create_child_run, replay
from p1_smoke_fixtures import adapter_fixture
from test_aic_p1_workflow import frozen


class BatchTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.base = Path(self.tmp.name)
        self.root = self.base / "run"
        self.run, self.cohort = frozen(self.root)
        self.adapter, self.probe = adapter_fixture(self.root, self.run, self.cohort)
        self.inputs = self.base / "input"
        batch.prepare(self.root, self.root / "source.json", self.root, self.inputs)
        self.descriptor = self.inputs / "batch-inputs.json"
        probe = read(self.probe)
        probe["adapterSha256"] = file_sha(self.descriptor)
        write(self.probe, probe)
        namespace = patch("aic_p1.smoke_probe.namespace_sha", return_value="c" * 64)
        namespace.start()
        self.addCleanup(namespace.stop)

    def output(self, payload):
        return {**{k: payload[k] for k in ("sourceSha256", "modelRevision", "preprocessing")},
                "vector": [0.5] * 1024, "device": "cuda", "executionMode": "REAL_GPU_INFERENCE", "modelCallCount": 1,
                "cudaEvidence": {"modelParameterDevice": "cuda", "cudaForwardCalls": 1,
                                 "inputSetSha256": digest([[i["tightSha256"], i["contextSha256"]] for i in payload["images"]])}}

    def success(self, command, **kwargs):
        payload = read(command[command.index("--input") + 1])
        write(command[command.index("--output") + 1], self.output(payload))
        return subprocess.CompletedProcess(command, 0)

    def test_complete_batch_resumes_without_extra_calls(self):
        with patch("aic_p1.batch.subprocess.run", side_effect=self.success) as dispatch:
            result = batch.infer(self.root, self.descriptor, self.probe)
            self.assertEqual((result["completedQueries"], result["newModelCalls"], result["cacheReused"]), (2, 2, 0))
            self.assertEqual(batch.infer(self.root, self.descriptor, self.probe), result)
            self.assertEqual(dispatch.call_count, 2)
        self.assertEqual(len(list((self.root / "batch-dispatch-intents").glob("*.json"))), 2)

    def test_timeout_retains_unknown_counts_and_full_denominator(self):
        with patch("aic_p1.batch.subprocess.run", side_effect=subprocess.TimeoutExpired("adapter", 120)) as dispatch:
            result = batch.infer(self.root, self.descriptor, self.probe)
        self.assertEqual(dispatch.call_count, 2)
        self.assertEqual(result["status"], "BLOCKED")
        self.assertEqual((result["queryCount"], result["pendingQueries"]), (2, 2))
        self.assertIsNone(result["newModelCalls"])
        self.assertEqual([r["status"] for r in result["rows"]], ["FAILED", "NOT_DISPATCHED"])

    def test_cached_query_is_validated_and_not_counted_as_new(self):
        config = read(self.descriptor)
        payload = read(self.inputs / config["rois"][0]["input"])
        cached = self.base / "cached.json"
        write(cached, self.output(payload))
        cache = {config["rois"][0]["caseId"]: {"path": cached, "bindingSha256": "a" * 64, "runId": "accepted"}}
        with patch("aic_p1.batch.cached_outputs", return_value=cache), patch("aic_p1.batch.subprocess.run", side_effect=self.success) as dispatch:
            result = batch.infer(self.root, self.descriptor, self.probe, self.base)
        self.assertEqual(dispatch.call_count, 1)
        self.assertEqual((result["cacheReused"], result["newModelCalls"]), (1, 1))
        corrupted = read(cached)
        corrupted["sourceSha256"] = "b" * 64
        with self.assertRaisesRegex(ValueError, "CUDA_OUTPUT_INVALID"):
            batch.validate_output(corrupted, payload)

    def test_query_order_and_vector_execution_provenance_are_checked(self):
        config = read(self.descriptor)
        original = copy.deepcopy(config)
        config["rois"].reverse()
        write(self.descriptor, config)
        with self.assertRaisesRegex(ValueError, "QUERY_ORDER"):
            batch.validate(self.root, self.descriptor)
        payload = read(self.inputs / original["rois"][0]["input"])
        for change in ({"device": "cpu"}, {"vector": [0.0] * 1024}, {"vector": [float("nan")] * 1024},
                       {"vector": [1.0] * 768}, {"modelCallCount": 0}, {"cudaEvidence": {}}):
            with self.assertRaisesRegex(ValueError, "CUDA_OUTPUT_INVALID"):
                batch.validate_output({**self.output(payload), **change}, payload)


class PreviewAndReplayTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.base = Path(self.tmp.name)
        self.parent = self.base / "parent"
        self.run, self.cohort = frozen(self.parent)

    def test_full_gallery_asset_preserves_parent_methods_and_frozen_pool(self):
        self.run["methods"].append({"id": "ct-dino-history", "algorithm": "registered_only", "configuration": {},
                                   "validControl": True, "scopeBlockers": {s: ["MISSING"] for s in ("fixed_pool", "full_gallery")},
                                   "sourceProxyCircularity": False})
        self.run.pop("bindingSha256")
        self.run["bindingSha256"] = digest(self.run)
        write(self.parent / "run.json", self.run)
        assets = self.base / "assets"
        data = {"schema": "aic-p1-ranking-export-v1", "methodId": "image", "scope": "full_gallery",
                "rows": [{"queryId": q["queryId"], "ranking": ["b", "a"]} for q in self.cohort["queries"]]}
        write(assets / "ranking.json", data)
        write(assets / "asset-manifest.json", {"schema": "aic-p1-asset-manifest-v1", "assets": [{
            "id": "image_full", "path": "ranking.json", "sha256": file_sha(assets / "ranking.json"),
            "kind": "ranking_export", "numeric": False, "scope": "full_gallery", "methodId": "image"}]})
        child = self.base / "child"
        create_child_run(self.parent, child, assets, "child")
        self.assertEqual(len(read(child / "run.json")["methods"]), len(self.run["methods"]))
        replay(child)
        for scope, expected in (("fixed_pool", ["a", "b"]), ("full_gallery", ["b", "a"])):
            result = read(next((child / "rankings" / scope / "image").glob("*.json")))["result"]
            self.assertEqual(result["ranking"], expected)
            self.assertEqual(result["newModelCalls"], 0)
        data["rows"].append(data["rows"][0])
        write(assets / "bad.json", data)
        with self.assertRaisesRegex(ValueError, "QUERY_SET"):
            _ranking_export(assets / "bad.json", {"methodId": "image"}, self.cohort)
        grandchild = self.base / "grandchild"
        empty = self.base / "empty"
        empty.mkdir()
        create_child_run(child, grandchild, empty, "grandchild")
        method = next(m for m in read(grandchild / "run.json")["methods"] if m["id"] == "image")
        self.assertEqual(method["scopeBlockers"]["full_gallery"], ["PARENT_RANKING_EXPORT_REAUDIT_REQUIRED"])
        self.assertNotIn("rankingExportAssets", method["configuration"])

    def test_preview_packages_are_self_contained_idempotent_and_hash_checked(self):
        from PIL import Image, PngImagePlugin
        sources = []
        for n, row in enumerate([*self.cohort["queries"], *self.cohort["gallery"]]):
            path = self.base / f"source-{n}.png"
            metadata = PngImagePlugin.PngInfo()
            metadata.add_text("subjectId", "synthetic-private")
            Image.new("RGB", (8, 9), (n, 80, 60)).save(path, pnginfo=metadata)
            source = {k: row[k] for k in ("caseId", "subjectId", "partition")}
            source.update(pipeline="pipeline", evidenceId=f"evidence-{n}", images=[{
                "tightPath": path.name, "contextPath": path.name, "tightSHA256": file_sha(path), "contextSHA256": file_sha(path)}])
            row.update(sourceSha256=digest(source), evidenceId=source["evidenceId"])
            sources.append(source)
        write(self.base / "sources.json", sources)
        write(self.parent / "cohort.json", self.cohort)
        self.run["cohortSha256"] = digest(self.cohort)
        self.run["gallerySha256"] = digest(self.cohort["gallery"])
        self.run.pop("bindingSha256")
        self.run["bindingSha256"] = digest(self.run)
        write(self.parent / "run.json", self.run)
        out = self.base / "preview-set"
        result = previews.prepare(self.parent, self.base / "sources.json", self.base, out)
        self.assertEqual(result["pairCount"], 4)
        receipt = review.export(self.parent, out / "preview-manifest.json")
        self.assertEqual(receipt["status"], "PENDING_QUALIFIED_REVIEWERS")
        self.assertEqual(review.export(self.parent, out / "preview-manifest.json"), receipt)
        self.assertTrue(review.verify_handoff(self.parent)["readyToHandoff"])
        pack = read(self.parent / "reviews/p1-delivery/A/review.json")
        item = pack["tasks"][0]["context"]["previews"]["query"]
        image = self.parent / "reviews/p1-delivery/A" / item["path"]
        with Image.open(image) as sheet:
            self.assertEqual(sheet.size, (16, 33))
            self.assertEqual(sheet.info, {})
        image.write_bytes(b"tampered")
        with self.assertRaisesRegex(ValueError, "PREVIEW_TAMPERED"):
            review.verify_handoff(self.parent)


if __name__ == "__main__":
    unittest.main()
