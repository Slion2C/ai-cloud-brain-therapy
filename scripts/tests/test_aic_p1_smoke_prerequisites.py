import copy
import datetime as dt
from pathlib import Path
import sys
import tempfile
import unittest
import json
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from aic_p0.core import file_sha, read, write
from aic_p1.adapter import validate
from aic_p1.smoke_inputs import prepare
from aic_p1.smoke_probe import validate_probe
from aic_p1.workflow import smoke
from aic_p1_remote_evidence import tunnel_options
import aic_p1_remote as remote
from p1_smoke_fixtures import adapter_fixture
from test_aic_p1_workflow import frozen


class SmokePrerequisiteTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.run, self.cohort = frozen(self.root)
        self.adapter, self.probe = adapter_fixture(self.root, self.run, self.cohort)
        context = patch("aic_p1.smoke_probe.namespace_sha", return_value="c" * 64)
        context.start()
        self.addCleanup(context.stop)

    def change_input(self, change):
        config = read(self.adapter)
        roi = config["rois"][0]
        path = self.root / roi["input"]
        body = read(path)
        change(body)
        write(path, body)
        roi["inputSha256"] = file_sha(path)
        write(self.adapter, config)

    def test_full_inputs_verified_but_not_runtime_ready(self):
        result = validate(self.adapter, self.root)
        self.assertEqual(result["representativeSlices"], [3, 2])
        self.assertEqual(result["status"], "INPUTS_VERIFIED_RUNTIME_PENDING")

    def test_partial_duplicated_reordered_and_mixed_scale_inputs_rejected(self):
        original = read(self.root / "input-0.json")
        changes = [lambda b: b["images"].pop(),
                   lambda b: b["images"].__setitem__(1, copy.deepcopy(b["images"][0])),
                   lambda b: b["images"].reverse(),
                   lambda b: b["images"][0].update(context=b["images"][1]["context"],
                                                   contextSha256=b["images"][1]["contextSha256"])]
        for change in changes:
            with self.subTest(change=change):
                write(self.root / "input-0.json", original)
                self.change_input(change)
                with patch("aic_p1.workflow.subprocess.run") as dispatch:
                    with self.assertRaisesRegex(ValueError, "FROZEN_REPRESENTATIVE"):
                        smoke(self.root, self.adapter, self.probe)
                    dispatch.assert_not_called()

    def test_tampered_image_and_manifest_block_before_dispatch(self):
        (self.root / "image-0-0.png").write_bytes(b"changed")
        with self.assertRaisesRegex(ValueError, "IMAGE_TAMPERED"):
            validate(self.adapter, self.root)
        write(self.root / "source.json", [])
        with self.assertRaisesRegex(ValueError, "MANIFEST_TAMPERED"):
            validate(self.adapter, self.root)

    def test_valid_probe_and_stale_unbound_or_unverified_probes(self):
        probe = read(self.probe)
        self.assertEqual(validate_probe(probe, self.run, file_sha(self.adapter))["status"], "READY_FOR_SMOKE")
        variants = [{"schema": "aic-p1-gpu-probe-v1"}, {"bindingSha256": "a" * 64},
                    {"adapterSha256": "a" * 64}, {"hostIdentityVerified": False},
                    {"endpointSha256": "a" * 64}, {"endpointMatches": False},
                    {"hostIdentityVerificationRelaxed": True},
                    {"createdAt": (dt.datetime.now(dt.timezone.utc) - dt.timedelta(minutes=16)).isoformat()},
                    {"createdAt": dt.datetime.now().isoformat()},
                    {"createdAt": (dt.datetime.now(dt.timezone.utc) + dt.timedelta(minutes=1)).isoformat()},
                    {"gateway": {**probe["gateway"], "executionMode": "LOCAL_CPU_DEMO"}},
                    {"gpu": {**probe["gpu"], "encodeEnabled": False}},
                    {"gpu": {**probe["gpu"], "httpStatus": 401}},
                    {"gpu": {**probe["gpu"], "runtimeEvidenceContract": None}},
                    {"gpu": {**probe["gpu"], "weightsVerified": False}},
                    {"gpu": {**probe["gpu"], "modelRevision": "wrong"}},
                    {"productionAssetCoverage": {"complete": True, "modelFiles": 0, "indexFiles": 0}},
                    {"dispatchNetworkNamespaceSha256": "a" * 64}]
        for variant in variants:
            with self.subTest(fields=list(variant)), self.assertRaises(ValueError):
                validate_probe({**probe, **variant}, self.run, file_sha(self.adapter))

    def test_missing_probe_cannot_be_bypassed_by_adapter_flags(self):
        with patch("aic_p1.workflow.subprocess.run") as dispatch:
            with self.assertRaisesRegex(ValueError, "FRESH_BOUND"):
                smoke(self.root, self.adapter)
            dispatch.assert_not_called()

    def test_complete_smoke_uses_tunnel_endpoint_and_retains_two_calls(self):
        def encode(command, **kwargs):
            self.assertEqual(kwargs["env"]["AIC_P1_GPU_URL"], "http://127.0.0.1:18097/gpu/encode")
            payload = read(command[command.index("--input") + 1])
            write(command[command.index("--output") + 1], {
                "vector": [1.0] * 1024, "device": "cuda", "modelCallCount": 1,
                "executionMode": "REAL_GPU_INFERENCE", "modelRevision": payload["modelRevision"],
                "preprocessing": payload["preprocessing"], "sourceSha256": payload["sourceSha256"]})
            return type("Result", (), {"returncode": 0})()
        with patch("aic_p1.workflow.subprocess.run", side_effect=encode) as dispatch:
            value = smoke(self.root, self.adapter, self.probe)
            self.assertEqual(value["status"], "SUCCEEDED")
            self.assertEqual(value["newModelCalls"], 2)
            self.assertEqual(value["dispatchAttempts"], 2)
            self.assertEqual(smoke(self.root, self.adapter, self.probe), value)
            self.assertEqual(dispatch.call_count, 2)
        self.assertEqual(value["clinicalStatus"], "UNSCORABLE")
        self.assertIsNone(value["clinicalMetrics"])

    def test_prepare_complete_slice_sets_with_private_receipt_and_no_overwrite(self):
        destination = self.root / "prepared"
        cases = [q["caseId"] for q in self.cohort["queries"]]
        result = prepare(self.root, self.root / "source.json", self.root, cases, destination)
        self.assertEqual(result["representativeSlices"], [3, 2])
        self.assertEqual(result["newModelCalls"], 0)
        self.assertEqual(len(read(destination / "input-migration.json")["files"]), 10)
        self.assertEqual(validate(destination / "adapter.json", self.root)["status"], "INPUTS_VERIFIED_RUNTIME_PENDING")
        self.assertNotIn("patient-q", str(result))
        with self.assertRaisesRegex(ValueError, "NEW_SMOKE_INPUT_DIRECTORY"):
            prepare(self.root, self.root / "source.json", self.root, cases, destination)

    def test_source_root_escape_is_rejected_before_copy(self):
        with self.assertRaisesRegex(ValueError, "PATH_OUTSIDE"):
            prepare(self.root, self.root / "source.json", self.root / "other-root",
                    [q["caseId"] for q in self.cohort["queries"]], self.root / "prepared")
        self.assertFalse((self.root / "prepared").exists())

    def test_ssh_host_key_and_endpoint_policy(self):
        text = ("ssh -o StrictHostKeyChecking=yes -o UserKnownHostsFile=/run/lesion-ssh/known_hosts "
                "-L 127.0.0.1:18097:127.0.0.1:8097 -p 44277 root@connect.bjb2.seetacloud.com")
        self.assertIn("StrictHostKeyChecking=yes", tunnel_options(text))
        for invalid in (text.replace("44277", "22"), text.replace("8097", "8098"),
                        text.replace("StrictHostKeyChecking=yes", "StrictHostKeyChecking=no")):
            with self.assertRaisesRegex(ValueError, "POLICY_MISMATCH"):
                tunnel_options(invalid)

    def test_mounted_manifests_and_npy_indices_are_enumerated(self):
        models, indices = self.root / "models", self.root / "runtime/demo-v1"
        models.mkdir()
        indices.mkdir(parents=True)
        (models / "manifest.json").write_bytes(b"{}")
        (indices / "vectors.npy").write_bytes(b"index")
        def inspect(command):
            name = command[-1]
            mounts = [{"Source": str(models), "Destination": "/models"},
                      {"Source": str(indices.parent), "Destination": "/data"}] if name.endswith("gateway") else []
            return json.dumps([{"Config": {"Labels": {}, "Env": [], "Cmd": []}, "Mounts": mounts,
                                "Image": "fixed-image", "State": {"Status": "running"}}]).encode()
        with patch.object(remote.subprocess, "check_output", side_effect=inspect):
            state, _, _ = remote.state()
        self.assertEqual(len(state["activeAssets"]), 2)
        self.assertTrue(state["assetCoverage"]["complete"])
        self.assertEqual(state["assetCoverage"]["indexFiles"], 1)

    def test_empty_asset_inventory_cannot_pass_coverage(self):
        data = {"Config": {"Labels": {}, "Env": []}, "Mounts": [],
                "Image": "fixed-image", "State": {"Status": "running"}}
        with patch.object(remote.subprocess, "check_output", return_value=json.dumps([data]).encode()):
            state, _, _ = remote.state()
        self.assertEqual(state["activeAssets"], {})
        self.assertFalse(state["assetCoverage"]["complete"])

    def test_versioned_contracts_accept_generated_private_handoffs(self):
        try:
            from jsonschema import Draft202012Validator
        except ImportError:
            self.skipTest("jsonschema optional in stdlib-only runner")
        docs = Path(__file__).resolve().parents[2] / "docs/evaluation/aic"
        for name, value in (("p1-gpu-adapter-v2", read(self.adapter)),
                            ("p1-gpu-probe-v2", read(self.probe))):
            schema = read(docs / f"{name}.schema.json")
            Draft202012Validator.check_schema(schema)
            Draft202012Validator(schema).validate(value)


if __name__ == "__main__":
    unittest.main()
