import json
import os
import stat
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import run_aic_simulated_review as sr


class FilterContextTest(unittest.TestCase):
    def test_triage_drops_acuity_flag_ids_locator(self):
        ctx = {"chiefComplaint": "cough", "acuity": "3", "flag": "abnormal",
               "temperature": "97.8", "units": {"temperature": "Fahrenheit"},
               "subjectId": "s1", "locator": "triage.csv.gz#0"}
        out = sr._filter_context("triage", ctx)
        self.assertIn("chiefComplaint", out)
        self.assertIn("temperature", out)
        self.assertNotIn("acuity", out)
        self.assertNotIn("flag", out)
        self.assertNotIn("subjectId", out)
        self.assertNotIn("locator", out)

    def test_lab_keeps_reference_bounds_drops_flag(self):
        ctx = {"itemName": "hemoglobin", "value": "14", "unit": "g/dL",
               "refRangeLower": "12", "refRangeUpper": "16", "flag": "abnormal",
               "itemId": "50811", "locator": "labevents.csv.gz#0"}
        out = sr._filter_context("lab", ctx)
        self.assertIn("itemName", out)
        self.assertIn("refRangeLower", out)
        self.assertIn("refRangeUpper", out)
        self.assertNotIn("flag", out)
        self.assertNotIn("itemId", out)
        self.assertNotIn("locator", out)

    def test_prescription_keeps_drugs_drops_locator(self):
        ctx = {"medications": [{"drug": "a", "dose": "1", "locator": "rx#0"}],
               "gender": "F", "allergies": "unknown"}
        out = sr._filter_context("prescription", ctx)
        self.assertEqual(out["medications"][0], {"drug": "a", "dose": "1"})
        self.assertIn("allergies", out)


class SelectDistinctTest(unittest.TestCase):
    def test_exact_distinct_counts(self):
        items = []
        for domain, minimum in (("triage", 20), ("lab", 10), ("prescription", 10)):
            # 25 distinct subjects each, with a duplicate row per subject
            for i in range(25):
                sid = f"{domain}-s{i:03d}"
                items.append({"domain": domain, "subjectId": sid, "caseId": f"{sid}-a"})
                items.append({"domain": domain, "subjectId": sid, "caseId": f"{sid}-b"})
        got = {"triage": [], "lab": [], "prescription": []}
        for domain in got:
            domain_items = [i for i in items if i["domain"] == domain]
            selected, count = sr._select_distinct_subjects(domain_items, sr.DOMAIN_MIN_SUBJECTS[domain])
            got[domain] = selected
            self.assertEqual(count, sr.DOMAIN_MIN_SUBJECTS[domain])
            subjects = {i["subjectId"] for i in selected}
            self.assertEqual(len(subjects), sr.DOMAIN_MIN_SUBJECTS[domain])
        self.assertEqual(len(got["triage"]), 20)
        self.assertEqual(len(got["lab"]), 10)
        self.assertEqual(len(got["prescription"]), 10)

    def test_insufficient_count_raises(self):
        items = [{"domain": "lab", "subjectId": f"s{i}", "caseId": f"c{i}"} for i in range(3)]
        with self.assertRaises(ValueError):
            sr._select_distinct_subjects(items, 10)

    def test_missing_subject_id_raises(self):
        items = [{"domain": "lab", "caseId": "c0"}]
        with self.assertRaises(ValueError):
            sr._select_distinct_subjects(items, 1)


class PrivateSubjectSplitTest(unittest.TestCase):
    def test_pseudo_to_test_only(self):
        with tempfile.TemporaryDirectory() as tmp:
            freeze = Path(tmp) / "freeze"
            (freeze / "private").mkdir(parents=True)
            (freeze / "private" / "patient-map.json").write_text(
                json.dumps({"raw1": "p1", "raw2": "p2"}), encoding="utf-8")
            (freeze / "private" / "patient-splits.json").write_text(
                json.dumps({"raw1": "test", "raw2": "train"}), encoding="utf-8")
            mapping = sr._load_private_subject_splits(freeze)
            self.assertEqual(mapping, {"p1": "test", "p2": "train"})


class RubricTextTest(unittest.TestCase):
    def test_triage_rubric_mentions_fahrenheit(self):
        self.assertIn("Fahrenheit", sr._prompt(sr.REVIEWER_A_ROLE, "triage"))

    def test_prescription_rubric_mentions_incomplete_history(self):
        self.assertIn("INSUFFICIENT_INFORMATION", sr._prompt(sr.REVIEWER_A_ROLE, "prescription"))

    def test_imaging_rubric_mentions_visual_similarity(self):
        self.assertIn("visual ROI similarity", sr._prompt(sr.REVIEWER_A_ROLE, "imaging"))

    def test_roles_differ(self):
        self.assertNotEqual(sr._prompt(sr.REVIEWER_A_ROLE, "lab"), sr._prompt(sr.REVIEWER_B_ROLE, "lab"))


class FrozenOutputsTest(unittest.TestCase):
    def _mk_freeze(self, root: Path, tamper: bool = False) -> Path:
        freeze = root / "freeze"
        wp_dir = freeze / "blind-workpackages"
        wp_dir.mkdir(parents=True)
        wp = wp_dir / "triage.json"
        wp.write_text('{"items": []}\n', encoding="utf-8")
        files = {"blind-workpackages/triage.json": wp.read_bytes()}
        entries = sorted((rel, sr.hashlib.sha256(data).hexdigest()) for rel, data in files.items())
        outputs = sr.hashlib.sha256(json.dumps(entries, sort_keys=True, ensure_ascii=False,
                                               separators=(",", ":")).encode("utf-8")).hexdigest()
        manifest = {"outputsSha256": outputs}
        fp = sr.hashlib.sha256(json.dumps(manifest, sort_keys=True, ensure_ascii=False,
                                          separators=(",", ":")).encode("utf-8")).hexdigest()
        manifest["contentFingerprint"] = fp
        (freeze / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")
        if tamper:
            wp.write_text('{"items": [{"tampered": true}]}\n', encoding="utf-8")
        return freeze

    def test_verify_ok(self):
        with tempfile.TemporaryDirectory() as tmp:
            freeze = self._mk_freeze(Path(tmp))
            sr.verify_frozen_outputs(freeze / "blind-workpackages")  # no raise

    def test_verify_tampered(self):
        with tempfile.TemporaryDirectory() as tmp:
            freeze = self._mk_freeze(Path(tmp), tamper=True)
            with self.assertRaises(ValueError):
                sr.verify_frozen_outputs(freeze / "blind-workpackages")


def _ok(role, label="UNKNOWN"):
    return {"role": role, "ok": True, "label": label, "reason": "r", "evidence": "e",
            "uncertainty": "u", "usage": {"total_tokens": 5}, "model": "m",
            "requestId": "req", "timestampUtc": "2026-01-01T00:00:00+00:00"}


class ReviewItemRetryTest(unittest.TestCase):
    def test_a_success_b_failure_retries_b_only(self):
        calls = []

        def fake_run_role(config, role, domain, case_id, context, images, timeout):
            calls.append(role)
            if role == sr.REVIEWER_A_ROLE:
                return _ok(role)
            if role == sr.REVIEWER_B_ROLE:
                if calls.count(sr.REVIEWER_B_ROLE) == 1:
                    return {"role": role, "ok": False, "error": "invalid JSON", "usage": {}}
                return _ok(role)
            return _ok(role)

        with tempfile.TemporaryDirectory() as tmp:
            with mock.patch.object(sr, "_run_role", side_effect=fake_run_role):
                result = sr._review_item({"domain": "lab", "caseId": "c1", "context": {}},
                                         {"LLM_MODEL": "m", "LLM_BASE_URL": "b", "LLM_API_KEY": "k",
                                          "VISION_MODEL": "v", "VISION_API_KEY": "k"},
                                         Path(tmp), 10, 2)
        self.assertEqual(result["label"], "UNKNOWN")  # A/B agree on UNKNOWN
        # A requested once, B requested twice (retry), no adjudicator
        self.assertEqual(calls.count(sr.REVIEWER_A_ROLE), 1)
        self.assertEqual(calls.count(sr.REVIEWER_B_ROLE), 2)
        self.assertEqual(calls.count(sr.ADJUDICATOR_ROLE), 0)

    def test_cached_role_no_api_and_changed_input_invalidates(self):
        with tempfile.TemporaryDirectory() as tmp:
            cache = Path(tmp)
            config = {"LLM_MODEL": "m", "LLM_BASE_URL": "b", "LLM_API_KEY": "k",
                      "VISION_MODEL": "v", "VISION_API_KEY": "k"}
            # pre-populate A cache for a given context
            with mock.patch.object(sr, "_run_role", return_value=_ok(sr.REVIEWER_A_ROLE)):
                sr._review_item({"domain": "lab", "caseId": "c1", "context": {"value": "1"}},
                                 config, cache, 10, 0)
            calls = []
            with mock.patch.object(sr, "_run_role", side_effect=lambda *a, **k: calls.append(a[1]) or _ok(a[1])):
                sr._review_item({"domain": "lab", "caseId": "c1", "context": {"value": "1"}},
                                 config, cache, 10, 0)
                self.assertNotIn(sr.REVIEWER_A_ROLE, calls)  # A cached
                sr._review_item({"domain": "lab", "caseId": "c1", "context": {"value": "2"}},
                                 config, cache, 10, 0)
                self.assertIn(sr.REVIEWER_A_ROLE, calls)  # changed input invalidates cache


class PairFreezingTest(unittest.TestCase):
    def _manifest(self, root: Path, n_test: int = 20, n_gallery: int = 20) -> Path:
        m = root / "candidate-manifest.json"
        records = []
        for i in range(n_test):
            records.append({"subjectId": f"t{i}", "partition": "test", "evidenceId": f"le{i}",
                            "images": [{"slice": "s", "sourceSOPInstanceUID": "u", "tightPath": "t.png",
                                         "tightSHA256": "0" * 64, "contextPath": "c.png", "contextSHA256": "0" * 64}]})
        for i in range(n_gallery):
            records.append({"subjectId": f"g{i}", "partition": "gallery", "evidenceId": f"lg{i}",
                            "images": [{"slice": "s", "sourceSOPInstanceUID": "u", "tightPath": "t.png",
                                         "tightSHA256": "0" * 64, "contextPath": "c.png", "contextSHA256": "0" * 64}]})
        m.write_text(json.dumps(records), encoding="utf-8")
        return m

    def test_300_unique_and_reload_preserves_dates(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            m = self._manifest(root)
            out = root / "out"
            pairs, schedule = sr.load_or_create_pairs(m, root, out, 42)
            self.assertEqual(len(pairs), 300)
            self.assertEqual(len(schedule), 30)
            lesion_ids = {(p["queryLesionId"], p["candidateLesionId"]) for p in pairs}
            self.assertEqual(len(lesion_ids), 300)
            first_dates = [s["dueDate"] for s in schedule]
            pairs2, schedule2 = sr.load_or_create_pairs(m, root, out, 42)
            self.assertEqual(pairs, pairs2)
            self.assertEqual([s["dueDate"] for s in schedule2], first_dates)

    def test_tamper_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            m = self._manifest(root)
            out = root / "out"
            sr.load_or_create_pairs(m, root, out, 42)
            p = out / "imaging-pairs.json"
            data = json.loads(p.read_text(encoding="utf-8"))
            data["pairs"][0]["queryLesionId"] = "tampered"
            p.write_text(json.dumps(data), encoding="utf-8")
            with self.assertRaises(ValueError):
                sr.load_or_create_pairs(m, root, out, 42)

    def test_changed_source_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            m = self._manifest(root)
            out = root / "out"
            sr.load_or_create_pairs(m, root, out, 42)
            m2 = self._manifest(root, n_test=21, n_gallery=20)
            with self.assertRaises(ValueError):
                sr.load_or_create_pairs(m2, root, out, 42)


class ImageVerifyTest(unittest.TestCase):
    def test_missing_sha_and_escape(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "tight.png").write_bytes(b"\x89PNG\r\n\x1a\n" + b"x" * 8)
            with self.assertRaises(FileNotFoundError):
                sr._verified_image_b64(root, {"tightPath": "missing.png", "tightSHA256": "0" * 64}, "tightPath", "tightSHA256")
            with self.assertRaises(ValueError):
                sr._verified_image_b64(root, {"tightPath": "../outside.png", "tightSHA256": "0" * 64}, "tightPath", "tightSHA256")
            with self.assertRaises(ValueError):
                sr._verified_image_b64(root, {"tightPath": "tight.png", "tightSHA256": "zz"}, "tightPath", "tightSHA256")


class AuditReportTest(unittest.TestCase):
    def test_parse_rejects_wrongcase_and_empty_uncertainty(self):
        r = sr._parse_label(json.dumps({"caseId": "c1", "label": "true", "reason": "r",
                                        "evidence": "e", "uncertainty": "u"}), "triage", "c1")
        self.assertFalse(r["ok"])  # label not in allowed case
        r2 = sr._parse_label(json.dumps({"caseId": "c1", "label": "TRUE", "reason": "r",
                                         "evidence": "e", "uncertainty": ""}), "triage", "c1")
        self.assertFalse(r2["ok"])  # empty uncertainty must fail (no auto-fill)

    def test_run_role_returns_actual_model(self):
        ok_body = json.dumps({"caseId": "c1", "label": "TRUE", "reason": "r",
                              "evidence": "e", "uncertainty": "u"})
        with mock.patch.object(sr, "_chat", return_value={"content": ok_body, "usage": {},
                                                           "requestId": "req", "model": "actual-model"}):
            res = sr._run_role({"LLM_MODEL": "requested-model", "LLM_BASE_URL": "b",
                                "LLM_API_KEY": "k", "VISION_MODEL": "v", "VISION_API_KEY": "k"},
                               sr.REVIEWER_A_ROLE, "triage", "c1", {}, None, 10)
        self.assertEqual(res["model"], "actual-model")
        self.assertEqual(res["requestedModel"], "requested-model")

    def test_http_error_attempt_includes_binding(self):
        def boom(*a, **k):
            raise sr.urllib.error.URLError("boom")
        with tempfile.TemporaryDirectory() as tmp:
            with mock.patch.object(sr, "_run_role_cached", side_effect=boom):
                result = sr._review_item({"domain": "lab", "caseId": "c1", "context": {}},
                                         {"LLM_MODEL": "m", "LLM_BASE_URL": "b", "LLM_API_KEY": "k",
                                          "VISION_MODEL": "v", "VISION_API_KEY": "k"},
                                         Path(tmp), 10, 0)
        self.assertTrue(result["audit"])
        self.assertTrue(all(a.get("domain") == "lab" and a.get("caseId") == "c1"
                           and a.get("roleCacheKey") for a in result["audit"]))

    def test_cached_resume_avoids_requests(self):
        with tempfile.TemporaryDirectory() as tmp:
            cache = Path(tmp)
            config = {"LLM_MODEL": "m", "LLM_BASE_URL": "b", "LLM_API_KEY": "k",
                      "VISION_MODEL": "v", "VISION_API_KEY": "k"}
            calls = []
            with mock.patch.object(sr, "_run_role", side_effect=lambda *a, **k: calls.append(a[1]) or
                                   _ok(sr.REVIEWER_A_ROLE)):
                sr._review_item({"domain": "lab", "caseId": "c1", "context": {"value": "1"}},
                                config, cache, 10, 0)
            calls.clear()
            with mock.patch.object(sr, "_run_role", side_effect=lambda *a, **k: calls.append(a[1]) or
                                   _ok(sr.REVIEWER_A_ROLE)):
                sr._review_item({"domain": "lab", "caseId": "c1", "context": {"value": "1"}},
                                config, cache, 10, 0)
                self.assertNotIn(sr.REVIEWER_A_ROLE, calls)  # cached A not re-requested


    def test_summarize_domain_mixed(self):
        rows = [
            {"error": None, "label": "UNKNOWN", "agreement": True},
            {"error": None, "label": "INSUFFICIENT_INFORMATION", "agreement": False,
             "adjudicator": {"ok": True}},
            {"error": "boom", "label": None, "agreement": None},
            {"error": "adjudicator failed", "label": "UNKNOWN", "agreement": False,
             "adjudicator": {"ok": False}},
        ]
        s = sr.summarize_domain(rows)
        self.assertEqual(s["denominator"], 4)
        self.assertEqual(s["success"], 2)
        self.assertEqual(s["failed"], 2)
        self.assertEqual(s["unknown"], 1)
        self.assertEqual(s["abstain"], 2)
        self.assertEqual(s["agreement"], 1)
        self.assertEqual(s["adjudicated"], 1)
        self.assertEqual(s["adjudicationAttempted"], 2)

    @unittest.skipIf(os.name == "nt", "POSIX permissions only")
    def test_append_audit_permissions(self):
        old = os.umask(0o022)
        try:
            with tempfile.TemporaryDirectory() as tmp:
                cache = Path(tmp) / "cache"
                sr._append_audit(cache, {"role": "x"})
                self.assertEqual(stat.S_IMODE(os.stat(cache).st_mode) & 0o777, 0o700)
                self.assertEqual(stat.S_IMODE(os.stat(cache / "audit.jsonl").st_mode) & 0o777, 0o600)
        finally:
            os.umask(old)


if __name__ == "__main__":
    unittest.main()
