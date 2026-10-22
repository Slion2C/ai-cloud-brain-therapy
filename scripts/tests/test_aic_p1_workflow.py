"""P1 regression: fairness, unavailable channels, evidence and private release boundaries."""
import copy
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "scripts"))
sys.path.append(str(REPO / "services/lesion-imaging"))

from aic_p0.core import digest, file_sha, read, write
from aic_p1.assets import diameter, numeric_asset, original_protocol
from aic_p1.workflow import (KS, evaluate, load, methods, package, paired_bootstrap,
                             preflight, rank_query, replay, smoke, tool_versions, validate_cohort)
from aic_p1.workflow import registered_methods


def source(case, patient, partition="gallery"):
    return {"caseId": case, "subjectId": patient, "partition": partition, "authorized": True,
            "revoked": False, "sourceSha256": digest(case), "sizeMm": 5.0,
            "sizeReferenceSha256": digest([case, "mm"])}


def cohort():
    gallery = [source("a", "patient-a"), source("b", "patient-b")]
    qs = []
    for n, partition in enumerate(("development", "test")):
        qs.append({**source("q" + str(n), "patient-q" + str(n), partition), "queryId": "q" + str(n),
                   "pool": ["a", "b"], "excludedSubjectIds": ["patient-q" + str(n)],
                   "historicalTestOrSelectionExposure": True, "descriptionAvailable": True,
                   "sharedDescriptionAvailable": True, "imageScores": {"a": .9, "b": .8},
                   "scenarios": {s: {"scores": {"a": -.2, "b": .4}} for s in ("shared_query", "source_attribute_query")}})
    return {"schema": "aic-p1-cohort-v1", "gallery": gallery, "queries": qs}


def frozen(root):
    c = cohort()
    run = {"schema": "aic-p1-run-v1", "runId": "fixture", "p0Binding": {"runId": "parent"},
           "cohortSha256": digest(c), "gallerySha256": digest(c["gallery"]),
           "candidatePoolSha256": digest([{"queryId": q["queryId"], "pool": q["pool"]} for q in c["queries"]]),
           "versions": {"tools": tool_versions(), "models": {"encoder": "revision"}, "preprocessing": "pipeline", "inventorySha256": digest([])},
           "methods": methods()}
    write(root / "cohort.json", c)
    write(root / "migration.json", {"assets": []})
    run["migrationSha256"] = file_sha(root / "migration.json")
    run["bindingSha256"] = digest(run)
    write(root / "run.json", run)
    write(root / "inventory.json", {"assetCount": 0, "assets": []})
    return run, c


class P1Tests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.run, self.c = frozen(self.root)
        context = patch("aic_p1.smoke_probe.namespace_sha", return_value="c" * 64)
        context.start()
        self.addCleanup(context.stop)

    def method(self, name):
        return next(m for m in methods() if m["id"] == name)

    def rank(self, name, scope="fixed_pool"):
        return rank_query(self.c["queries"][0], {r["caseId"]: r for r in self.c["gallery"]}, self.method(name), scope)

    def test_all_methods_same_fixed_pool(self):
        for method in methods():
            order, blockers = self.rank(method["id"])
            if not blockers:
                self.assertEqual(set(order), {"a", "b"})

    def test_missing_bge_is_not_zero(self):
        del self.c["queries"][0]["scenarios"]["source_attribute_query"]["scores"]["a"]
        self.assertEqual(self.rank("bge_source")[0], [])
        self.assertIn("UNAVAILABLE", self.rank("rrf_source")[1][0])

    def test_missing_description_blocks_bge(self):
        self.c["queries"][0]["descriptionAvailable"] = False
        self.assertEqual(self.rank("bge_source")[0], [])

    def test_negative_bge_scores_remain_valid(self):
        self.assertEqual(self.rank("bge_source")[0], ["b", "a"])

    def test_size_uses_measurement_reference(self):
        self.c["gallery"][0]["sizeReferenceSha256"] = None
        self.assertEqual(self.rank("size")[0], [])

    def test_missing_size_not_negative(self):
        self.c["gallery"][0]["sizeMm"] = None
        self.assertEqual(self.rank("size", "full_gallery")[0], [])

    def test_diameter_must_be_explicit_mm(self):
        row = {"selectedAnnotation": {"directSR": [{"srSOPInstanceUID": "x", "groupIndex": 1,
               "fields": {"Diameter": [{"value": 12, "unit": "pixels"}]}}]}}
        self.assertEqual(diameter(row), (None, None))

    def test_full_gallery_not_inferred_from_pool(self):
        self.assertEqual(self.rank("image", "full_gallery")[0], [])

    def test_circular_control_excluded(self):
        self.assertFalse(self.method("full_proxy")["validControl"])
        self.assertEqual(self.rank("full_proxy")[0], [])

    def test_ablation_requires_actual_structured_baseline(self):
        for name in ("without_size", "without_text", "without_structured"):
            self.assertIn("STRUCTURED_V4_BASELINE_NOT_EXPORTED", self.rank(name)[1])

    def test_all_historical_dino_stages_include_unnumbered_style_stage(self):
        assets = [{"path": name + "/training-report.json", "sha256": digest(name)} for name in (
            "ct-rad-dino-style-20261006", "ct-rad-dino-phase2-20261006")]
        registered = {m["id"] for m in registered_methods(assets)}
        self.assertTrue(all(a["path"].split('/')[0] in registered for a in assets))

    def test_registered_v4_weights_come_from_frozen_asset(self):
        config = {"version": "v4", "rrfK": 60, "channelWeights": {"image": 1, "size": .5}}
        rows = registered_methods([{"path": "snapshot/records.json", "sha256": digest("frozen"),
                                    "retrievalConfiguration": config}])
        actual = next(m for m in rows if m["id"] == "structured_v4")["configuration"]
        self.assertEqual(actual["channelWeights"], config["channelWeights"])

    def test_patient_access_guard_survives_all_methods(self):
        self.c["gallery"][0]["subjectId"] = self.c["queries"][0]["subjectId"]
        for m in methods():
            self.assertEqual(self.rank(m["id"])[0], [])

    def test_revoked_sources_block_instead_of_shrinking_denominator(self):
        self.c["gallery"][0]["revoked"] = True
        with self.assertRaisesRegex(ValueError, "REVOKED"):
            validate_cohort(self.c)
        self.assertEqual(self.rank("image")[0], [])

    def test_duplicate_patient_rejected(self):
        self.c["queries"][1]["subjectId"] = self.c["queries"][0]["subjectId"]
        with self.assertRaisesRegex(ValueError, "DUPLICATE_QUERY_PATIENT"):
            validate_cohort(self.c)

    def test_historical_test_never_upgraded(self):
        self.c["queries"][1]["historicalTestOrSelectionExposure"] = False
        with self.assertRaisesRegex(ValueError, "HISTORY"):
            validate_cohort(self.c)
        self.assertFalse(preflight(self.root)["independentValidation"])

    def test_cross_partition_reference_rejected(self):
        self.c["queries"][0]["pool"] = ["q1"]
        with self.assertRaisesRegex(ValueError, "POOL"):
            validate_cohort(self.c)

    def test_row_score_misalignment_rejected(self):
        self.c["queries"][0]["imageScores"] = {"a": .1, "b": .9}
        with self.assertRaisesRegex(ValueError, "MISALIGNMENT"):
            validate_cohort(self.c)

    def test_nonfinite_score_rejected(self):
        self.c["queries"][0]["imageScores"]["a"] = float("nan")
        with self.assertRaisesRegex(ValueError, "MAPPING"):
            validate_cohort(self.c)

    def test_cache_replay_resume_zero_model_calls(self):
        a, b = replay(self.root), replay(self.root)
        self.assertEqual(b["cacheHits"], a["generated"])
        self.assertEqual(b["newModelCalls"], 0)

    def test_partial_replay_resumes_only_missing_record(self):
        a = replay(self.root)
        next((self.root / "rankings").rglob("*.json")).unlink()
        b = replay(self.root)
        self.assertEqual(b["generated"], 1)
        self.assertEqual(b["cacheHits"], a["generated"] - 1)

    def test_cache_tamper_rejected(self):
        replay(self.root)
        p = next((self.root / "rankings").rglob("*.json"))
        d = read(p)
        d["result"]["ranking"] = ["private-other-case"]
        write(p, d)
        with self.assertRaisesRegex(ValueError, "TAMPERED"):
            replay(self.root)

    def test_cache_invalidation_on_version_change(self):
        with patch("aic_p1.workflow.tool_versions", return_value={"new": "version"}):
            with self.assertRaisesRegex(ValueError, "TOOL_VERSION_CHANGED"):
                load(self.root)

    def test_frozen_manifest_tamper_rejected(self):
        d = read(self.root / "cohort.json")
        d["queries"][0]["pool"] = ["b", "a"]
        write(self.root / "cohort.json", d)
        with self.assertRaisesRegex(ValueError, "TAMPERED"):
            load(self.root)

    def test_unreviewed_labels_are_not_negative(self):
        replay(self.root)
        report = evaluate(self.root)
        self.assertIsNone(report["clinicalMetrics"])
        self.assertIsNone(report["validMethodRanking"])
        self.assertEqual(report["reviewCoverage"]["adjudicatedPairs"], 0)
        self.assertEqual(report["reviewCoverage"]["poolPairsRequired"], 4)
        self.assertTrue(all(r["queryDenominator"] == 1 for r in report["results"]))

    def test_pair_bootstrap_not_quality_claim(self):
        value = paired_bootstrap([("a", 5.0), ("b", 7.0)])
        self.assertEqual(value["draws"], 2000)
        self.assertFalse(value["improvementProven"])
        self.assertEqual(value, paired_bootstrap([("a", 5.0), ("b", 7.0)]))

    def test_ci_crossing_zero_no_improvement(self):
        value = paired_bootstrap([("a", -2.0), ("b", 2.0)])
        self.assertLessEqual(value["lower"], 0)
        self.assertGreaterEqual(value["upper"], 0)
        self.assertFalse(value["improvementProven"])

    def test_gpu_blocked_no_cpu_substitute(self):
        value = smoke(self.root)
        self.assertEqual(value["status"], "BLOCKED")
        self.assertEqual(value["newModelCalls"], 0)
        self.assertEqual(value["executionMode"], "REAL_GPU_INFERENCE")

    def test_smoke_timeout_and_retry_bound(self):
        config = self.adapter()
        import subprocess
        with patch("aic_p1.workflow.subprocess.run", side_effect=subprocess.TimeoutExpired("adapter", 120)) as call:
            value = smoke(self.root, config, self.probe)
        self.assertEqual(call.call_count, 4)
        self.assertIsNone(value["newModelCalls"])
        self.assertEqual(value["dispatchAttempts"], 4)
        self.assertTrue(all(r["status"] == "TIMEOUT" for r in value["attempts"]))
        self.assertEqual(smoke(self.root, config), value)

    def adapter(self):
        from p1_smoke_fixtures import adapter_fixture
        config, self.probe = adapter_fixture(self.root, self.run, self.c)
        return config

    def test_smoke_model_version_mismatch(self):
        config = self.adapter()
        d = read(config)
        d["modelRevision"] = "other"
        write(config, d)
        with self.assertRaisesRegex(ValueError, "MODEL_VERSION"):
            smoke(self.root, config)

    def test_smoke_cpu_output_cannot_satisfy_real_gpu_contract(self):
        config = self.adapter()
        def cpu_output(command, **kwargs):
            output = Path(command[command.index("--output") + 1])
            write(output, {"vector": [1.0] * 1024, "device": "cpu", "modelCallCount": 1,
                           "executionMode": "REAL_GPU_INFERENCE", "modelRevision": "revision",
                           "preprocessing": "pipeline", "sourceSha256": digest("q0")})
            return type("Result", (), {"returncode": 0})()
        with patch("aic_p1.workflow.subprocess.run", side_effect=cpu_output):
            value = smoke(self.root, config, self.probe)
        self.assertEqual(value["status"], "BLOCKED")
        self.assertEqual(value["dispatchAttempts"], 4)
        self.assertTrue(all(r["status"] == "FAILED" for r in value["attempts"]))

    def test_public_package_no_private_records_and_hashes_valid(self):
        replay(self.root)
        evaluate(self.root)
        smoke(self.root)
        destination = self.root / "public"
        package(self.root, destination)
        for name, expected in read(destination / "SHA256.json")["files"].items():
            self.assertEqual(file_sha(destination / name), expected)
        content = "".join(p.read_text(encoding="utf-8") for p in destination.glob("*.json"))
        for forbidden in ("patient-q", '"ranking"', '"pool"', '"subjectId"', '"vector"'):
            self.assertNotIn(forbidden, content)

    def test_public_report_tamper_rejected(self):
        replay(self.root)
        evaluate(self.root)
        smoke(self.root)
        report = read(self.root / "report.json")
        report["rawPatient"] = "forbidden"
        write(self.root / "report.json", report)
        with self.assertRaisesRegex(ValueError, "HASH_MISMATCH"):
            package(self.root, self.root / "public")

    def test_public_verifier_rejects_added_private_file(self):
        from verify_aic_p1_public import verify
        replay(self.root)
        evaluate(self.root)
        smoke(self.root)
        destination = self.root / "public"
        package(self.root, destination)
        self.assertEqual(verify(destination)["status"], "PASS")
        write(destination / "rankings.json", {"patientId": "private"})
        with self.assertRaisesRegex(ValueError, "UNEXPECTED_PUBLIC_ARTIFACT"):
            verify(destination)

    def test_migration_receipt_tamper_rejected(self):
        write(self.root / "migration.json", {"assets": [], "changed": True})
        with self.assertRaisesRegex(ValueError, "HASH_MISMATCH"):
            load(self.root)

    def test_numeric_asset_rejects_nan_and_reports_dimension(self):
        try:
            import numpy as np
        except ImportError:
            self.skipTest("numpy unavailable in stdlib-only P0 runner")
        p = self.root / "vectors.npy"
        np.save(p, np.ones((3, 8)))
        self.assertEqual(numeric_asset(p)["vectors"]["shape"], [3, 8])
        np.save(p, np.array([[float("nan")]]))
        with self.assertRaisesRegex(ValueError, "NONFINITE"):
            numeric_asset(p)

    def test_faiss_unicode_path_uses_binary_reader(self):
        try:
            import faiss
            import numpy as np
        except ImportError:
            self.skipTest("faiss unavailable in stdlib-only P0 runner")
        index = faiss.IndexFlatIP(8)
        index.add(np.ones((2, 8), dtype=np.float32))
        p = self.root / ("index-" + chr(0x4e91) + ".faiss")
        p.write_bytes(faiss.serialize_index(index).tobytes())
        self.assertEqual(numeric_asset(p)["vectors"]["shape"], [2, 8])


class HistoricalProtocolTests(unittest.TestCase):
    def setUp(self):
        try:
            import faiss
            import numpy as np
        except ImportError:
            self.skipTest("numpy/faiss unavailable in stdlib-only P0 runner")
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.records = [{**source("c" + str(i), "g" + str(i)), "evidenceId": "e" + str(i),
                         "sourceDOI": "10.7937/fixture", "license": "CC-BY-3.0"} for i in range(50)]
        gallery = {"records": [{k: r[k] for k in ("caseId", "subjectId", "evidenceId")} for r in self.records],
                   "pipeline": "fixture-pipeline", "modelRevisions": {"encoder": "fixture-revision"}}
        ids = [r["caseId"] for r in self.records]
        scores = {c: float(50 - i) for i, c in enumerate(ids)}
        queries, pairs = [], []
        for i in range(100):
            part = "development" if i < 50 else "test"
            row = {**source("query" + str(i), "qpatient" + str(i), part), "evidenceId": "qe" + str(i),
                   "sourceDOI": "10.7937/fixture", "license": "CC-BY-3.0"}
            self.records.append(row)
            queries.append({"queryCaseId": row["caseId"], "querySubjectId": row["subjectId"], "partition": part,
                            "excludedSubjectIds": [row["subjectId"]], "imageOrder": ids, "imageScores": scores,
                            "attributeQuery": "existing source description", "sharedQuery": "existing generic query",
                            "scenarios": {s: {"bgeOrder": ids, "jointOrder": ids, "scores": scores} for s in ("shared_query", "source_attribute_query")}})
            pairs.extend({"queryCaseId": row["caseId"], "candidateCaseId": r["caseId"], "candidateSubjectId": r["subjectId"],
                          "labelStatus": "PENDING", "relevance": None} for r in self.records[:50])
        write(self.root / "candidate-manifest.json", self.records)
        gallery["manifestSHA256"] = file_sha(self.root / "candidate-manifest.json")
        write(self.root / "research-gallery.json", gallery)
        self.diagnostics = {"schema": "lidc-offline-ranking-diagnostics-v1", "outcomes": queries, "rrfK": 60,
                            "modelRevisions": gallery["modelRevisions"], "pipeline": gallery["pipeline"],
                            "summary": {}}
        write(self.root / "ranking-diagnostics.json", self.diagnostics)
        write(self.root / "relevance-review-queue.json", {"pairs": pairs})
        index = faiss.IndexFlatIP(1024)
        index.add(np.ones((50, 1024), dtype=np.float32))
        faiss.write_index(index, str(self.root / "research-gallery.faiss"))
        self.freeze = {"pipeline": gallery["pipeline"], "modelRevisions": gallery["modelRevisions"],
                       "partitionPatients": {"gallery": 50, "development": 50, "test": 50},
                       "queries": [{"caseId": q["queryCaseId"], "subjectId": q["querySubjectId"], "partition": q["partition"],
                                    "candidateCaseIds": q["imageOrder"]} for q in queries],
                       "files": {k: {"sha256": file_sha(self.root / name)} for k, name in {
                           "manifest": "candidate-manifest.json", "diagnostics": "ranking-diagnostics.json",
                           "gallery": "research-gallery.json", "queue": "relevance-review-queue.json", "index": "research-gallery.faiss"}.items()}}
        self.save_freeze()

    def save_freeze(self):
        write(self.root / "evaluation-freeze.json", self.freeze)

    def validate(self):
        return original_protocol(self.root, self.root / "candidate-manifest.json", self.root / "evaluation-freeze.json")

    def test_original_100_reference_hashes_and_rows(self):
        self.assertEqual(len(self.validate()[1]["outcomes"]), 100)

    def test_original_cache_tamper(self):
        self.diagnostics["outcomes"][0]["imageScores"]["c0"] = 0
        write(self.root / "ranking-diagnostics.json", self.diagnostics)
        with self.assertRaisesRegex(ValueError, "HASH_MISMATCH"):
            self.validate()

    def test_revision_mismatch_even_with_new_file_hash(self):
        self.diagnostics["modelRevisions"] = {"encoder": "other"}
        write(self.root / "ranking-diagnostics.json", self.diagnostics)
        self.freeze["files"]["diagnostics"]["sha256"] = file_sha(self.root / "ranking-diagnostics.json")
        self.save_freeze()
        with self.assertRaisesRegex(ValueError, "MODEL_OR_PREPROCESSING_MISMATCH"):
            self.validate()

    def test_vector_dimensions_checked(self):
        import faiss
        import numpy as np
        index = faiss.IndexFlatIP(8)
        index.add(np.ones((50, 8), dtype=np.float32))
        faiss.write_index(index, str(self.root / "research-gallery.faiss"))
        self.freeze["files"]["index"]["sha256"] = file_sha(self.root / "research-gallery.faiss")
        self.save_freeze()
        with self.assertRaisesRegex(ValueError, "VECTOR_DIMENSION"):
            self.validate()

    def test_original_pool_not_substituted(self):
        self.freeze["queries"][0]["candidateCaseIds"] = ["c1", "c0"]
        self.save_freeze()
        with self.assertRaisesRegex(ValueError, "FROZEN_QUERY_OR_POOL_MISMATCH"):
            self.validate()


if __name__ == "__main__":
    unittest.main()
