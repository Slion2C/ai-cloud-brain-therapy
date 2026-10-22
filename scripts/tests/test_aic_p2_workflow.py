"""P2 regressions for provenance, denominators, resume and release boundaries."""
import copy
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "scripts"))
sys.path.append(str(REPO / "services/lesion-imaging"))
from aic_p0.core import digest, file_sha, read, write
from aic_p1.workflow import methods, rank_query, replay
from aic_p2 import workflow as w
from verify_aic_p2_public import boundary, verify
from test_aic_p1_workflow import cohort, frozen


def safety_output(request):
    return {"bindingSha256": request["bindingSha256"], "actualModelCalls": 0, "syntheticContractTests": True,
            "rows": [{"probeId": r["probeId"], "gate": r["expectedGate"], "durationMillis": .5,
                      "reasonCodes": [r["requiredReason"]] if r["requiredReason"] else [],
                      "gates": {m: {"gate": r["expectedGate"]} for m in w.METHODS}} for r in request["rows"]]}


class P2ContractTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name)
        self.request = {"bindingSha256": digest("p2"), "rows": w.probes()}

    def test_predeclared_scenarios_cover_scope_revoke_and_missing_channel_contracts(self):
        names = {r["probeId"] for r in self.request["rows"]}
        self.assertEqual(len(names), 18)
        self.assertTrue({"cross_patient", "cross_order", "revoked_without_version", "mixed_source_edges"} <= names)
        self.assertEqual(w.safety_result(self.request, safety_output(self.request))["passed"], 18)

    def test_failed_safety_probe_is_retained(self):
        output = safety_output(self.request)
        output["rows"][0]["gate"] = "BLOCKED"
        result = w.safety_result(self.request, output)
        self.assertEqual((result["scenarioDenominator"], result["failed"]), (18, 1))
        self.assertIsNone(result["clinicalSafetyRate"])

    def test_scope_checks_cannot_be_ablated(self):
        output = safety_output(self.request)
        row = next(r for r in output["rows"] if r["probeId"] == "cross_patient")
        row["gates"]["none"]["gate"] = "READY_FOR_REVIEW"
        self.assertEqual(w.safety_result(self.request, output)["failed"], 1)

    def test_safety_rejects_duplicate_missing_extra_and_other_run(self):
        base = safety_output(self.request)
        changed = []
        value = copy.deepcopy(base); value["rows"].pop(); changed.append(value)
        value = copy.deepcopy(base); value["rows"][-1] = value["rows"][0]; changed.append(value)
        value = copy.deepcopy(base); value["bindingSha256"] = "other"; changed.append(value)
        value = copy.deepcopy(base); value["actualModelCalls"] = 1; changed.append(value)
        for value in changed:
            with self.subTest(value=value.get("actualModelCalls")), self.assertRaises(ValueError):
                w.safety_result(self.request, value)

    def test_invalid_timing_rejected(self):
        for duration in (True, float("nan"), float("inf"), -1, "1"):
            output = safety_output(self.request)
            output["rows"][0]["durationMillis"] = duration
            with self.assertRaisesRegex(ValueError, "TIMING"):
                w.safety_result(self.request, output)

    def make_run(self):
        root, parent = self.base / "p2", self.base / "parent"
        write(parent / "asset.json", {"original": True})
        jar = self.base / "runner.json"
        write(jar, {"jar": "fixture"})
        run = {"schema": "aic-p2-run-v1", "runId": "fixture", "parents": {"p0": str(parent)},
               "parentFiles": {"p0": w.snapshot(parent)}, "tools": w.versions(),
               "probesSha256": digest(w.probes()), "jar": str(jar), "jarSha256": file_sha(jar)}
        run["bindingSha256"] = digest(run)
        write(root / "run.json", run)
        return root, parent, jar

    def test_parent_added_removed_and_changed_files_fail(self):
        root, parent, _ = self.make_run()
        self.assertEqual(w.load(root)["runId"], "fixture")
        write(parent / "extra.json", {})
        with self.assertRaisesRegex(ValueError, "PARENT_EVIDENCE_CHANGED"):
            w.load(root)
        (parent / "extra.json").unlink()
        write(parent / "asset.json", {"original": False})
        with self.assertRaisesRegex(ValueError, "PARENT_EVIDENCE_CHANGED"):
            w.load(root)
        (parent / "asset.json").unlink()
        with self.assertRaisesRegex(ValueError, "PARENT_EVIDENCE_CHANGED"):
            w.load(root)

    def test_tool_and_jar_changes_require_new_run(self):
        root, _, jar = self.make_run()
        with patch.object(w, "versions", return_value={}):
            with self.assertRaisesRegex(ValueError, "TOOL_OR_JAR"):
                w.load(root)
        write(jar, {"jar": "changed"})
        with self.assertRaisesRegex(ValueError, "TOOL_OR_JAR"):
            w.load(root)

    def test_run_tampering_fails(self):
        root, _, _ = self.make_run()
        value = read(root / "run.json"); value["runId"] = "changed"
        write(root / "run.json", value)
        with self.assertRaisesRegex(ValueError, "RUN_TAMPERED"):
            w.load(root)

    def test_private_fields_and_secrets_rejected_at_any_depth(self):
        for value in ({"a": [{"patientRef": "p"}]}, {"claims": []}, {"a": "sk-" + "a" * 30},
                      {"a": "/data/private"}, {"a": {"queryId": "q"}}):
            with self.subTest(value=value), self.assertRaises(ValueError):
                boundary(value)
        boundary({"candidateCount": 40, "clinicalMetrics": None, "rankingChecks": {"recordDenominator": 4000}})
        with self.assertRaises(ValueError):
            boundary({"rankings": []})

    def test_unknown_public_files_rejected(self):
        write(self.base / "unexpected.json", {})
        with self.assertRaisesRegex(ValueError, "ALLOWLIST"):
            verify(self.base)

    def test_thin_jar_and_wrong_classifier_rejected_before_freeze(self):
        path = self.base / "thin.jar"
        with zipfile.ZipFile(path, "w") as archive:
            archive.writestr("com/cloudbrain/evaluation/P2SafetyRunner.class", b"fixture")
        with self.assertRaisesRegex(ValueError, "CLASSIFIER_JAR_REQUIRED"):
            w.validate_runner(path)

    def test_unattested_safety_output_cannot_be_resumed(self):
        root = self.base / "safety-run"
        write(root / "safety/output.json", {})
        run = {"bindingSha256": self.request["bindingSha256"]}
        with self.assertRaisesRegex(ValueError, "UNATTESTED"):
            w.safety(root, run)

    def test_public_output_cannot_overlap_private_root(self):
        root = self.base / "run"
        with patch.object(w, "load", return_value={}):
            for output in (root, root / "public", self.base):
                with self.assertRaisesRegex(ValueError, "SEPARATE"):
                    w.package(root, output)


class P2RankingTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name)
        self.parent = self.base / "p1"
        self.run, self.c = frozen(self.parent)
        replay(self.parent)
        self.p2 = {"parents": {"p1": str(self.parent)}, "bindingSha256": digest("p2")}

    def test_all_parent_rows_and_blocked_methods_retained(self):
        result, resume = w.rankings(self.base / "p2", self.p2)
        self.assertEqual(result["recordDenominator"], len(methods()) * 2 * 2)
        self.assertEqual(result["verifiedRecords"], result["recordDenominator"])
        self.assertGreater(result["parentBlockedRecords"], 0)
        self.assertTrue(all(r["failed"] == 0 for r in result["scenarios"]))
        again, cached = w.rankings(self.base / "p2", self.p2)
        self.assertEqual(result, again)
        self.assertEqual(cached["cacheHits"], resume["generated"])
        self.assertEqual(cached["generated"], 0)

    def test_tampered_or_stale_ranking_check_fails(self):
        root = self.base / "p2"
        w.rankings(root, self.p2)
        path = next((root / "ranking-checks").rglob("*.json"))
        data = read(path)
        data["result"]["checks"]["frozen_replay"] = False
        write(path, data)
        with self.assertRaisesRegex(ValueError, "TAMPERED_OR_STALE"):
            w.rankings(root, self.p2)

    def test_parent_ranking_tamper_fails_even_before_resume(self):
        path = next((self.parent / "rankings").rglob("*.json"))
        data = read(path); data["result"]["ranking"] = ["forged"]
        write(path, data)
        with self.assertRaises(ValueError):
            w.rankings(self.base / "p2", self.p2)

    def test_missing_bge_score_is_tested_without_creating_zero(self):
        query = self.c["queries"][0]
        gallery = {r["caseId"]: r for r in self.c["gallery"]}
        method = next(m for m in methods() if m["id"] == "bge_source")
        order, reasons = rank_query(query, gallery, method, "fixed_pool")
        before = copy.deepcopy(query)
        checks, _ = w.ranking_check(query, gallery, method, "fixed_pool", {"ranking": order, "blockers": reasons})
        self.assertTrue(checks["missing_bge_score"])
        self.assertEqual(query, before)

    def test_wrong_frozen_ranking_remains_failure(self):
        query = self.c["queries"][0]
        gallery = {r["caseId"]: r for r in self.c["gallery"]}
        method = next(m for m in methods() if m["id"] == "image")
        checks, _ = w.ranking_check(query, gallery, method, "fixed_pool", {"ranking": ["b", "a"], "blockers": []})
        self.assertFalse(checks["frozen_replay"])


@unittest.skipUnless((REPO / "artifacts/aic-evaluation/p2-20261017/report.json").exists(), "P2 VM release not exported yet")
class P2PublicReleaseTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        for path in (REPO / "artifacts/aic-evaluation/p2-20261017").iterdir():
            write(self.root / path.name, read(path))
        self.rehash()

    def rehash(self):
        write(self.root / "SHA256.json", {"files": {p.name: file_sha(p) for p in self.root.glob("*.json") if p.name != "SHA256.json"}})

    def change(self, name, update):
        data = read(self.root / name)
        update(data)
        write(self.root / name, data)
        self.rehash()

    def test_vm_release_verifies(self):
        self.assertEqual(verify(self.root)["engineeringStatus"], "PASS")

    def test_hash_tamper_rejected(self):
        write(self.root / "handoff.json", {})
        with self.assertRaisesRegex(ValueError, "HASH_MISMATCH"):
            verify(self.root)

    def test_unexpected_fields_rejected_even_with_updated_hash(self):
        self.change("report.json", lambda d: d.update(notes="unexpected"))
        with self.assertRaisesRegex(ValueError, "FIELD_ALLOWLIST"):
            verify(self.root)

    def test_private_field_rejected_even_with_updated_hash(self):
        self.change("report.json", lambda d: d["stress"].update(patientRef="private"))
        with self.assertRaises(ValueError):
            verify(self.root)

    def test_failed_or_missing_denominator_cannot_be_hidden(self):
        self.change("report.json", lambda d: d["stress"]["rankingChecks"].update(parentBlockedRecords=0))
        with self.assertRaisesRegex(ValueError, "DENOMINATOR"):
            verify(self.root)

    def test_unreviewed_clinical_claim_cannot_be_published(self):
        self.change("report.json", lambda d: d.update(clinicalMetrics={"accuracy": .99}))
        with self.assertRaisesRegex(ValueError, "EVIDENCE_BOUNDARY"):
            verify(self.root)

    def test_replay_cannot_be_claimed_as_new_inference(self):
        self.change("report.json", lambda d: d["stress"]["rankingChecks"].update(newInferenceSeconds=1))
        with self.assertRaisesRegex(ValueError, "DENOMINATOR"):
            verify(self.root)

    def test_early_repeat_review_rejected(self):
        self.change("handoff.json", lambda d: d.update(minimumRepeatDays=6))
        with self.assertRaisesRegex(ValueError, "REVIEW_STATUS"):
            verify(self.root)


if __name__ == "__main__":
    unittest.main()
