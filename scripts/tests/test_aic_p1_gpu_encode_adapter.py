import hashlib
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import aic_p1_gpu_adapter as adapter


class GpuEncodeAdapterTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        image = b"\x89PNG\r\n\x1a\nprivate-image"
        (self.root / "roi.png").write_bytes(image)
        sha = hashlib.sha256(image).hexdigest()
        self.payload = {
            "sourceSha256": "a" * 64, "modelRevision": "revision", "preprocessing": "pipeline",
            "images": [{"tight": "roi.png", "context": "roi.png",
                        "tightSha256": sha, "contextSha256": sha}],
        }
        self.input = self.root / "input.json"
        self.output = self.root / "output.json"
        self.input.write_text(json.dumps(self.payload), encoding="utf-8")
        self.response = {
            "vectors": [[1.0] * 1024], "encoderVersion": "revision", "pipeline": "pipeline",
            "device": "cuda", "executionMode": "REAL_GPU_INFERENCE", "modelCallCount": 1,
        }
        env = patch.dict(adapter.os.environ, {"LESION_SERVICE_TOKEN": "private-test-token-" * 3})
        env.start()
        self.addCleanup(env.stop)

    def test_valid_result_preserves_binding_and_sends_only_images(self):
        with patch.object(adapter, "_request", return_value=self.response) as request:
            result = adapter.run(self.input, self.output)
        self.assertEqual(result["sourceSha256"], self.payload["sourceSha256"])
        self.assertEqual(result["device"], "cuda")
        self.assertEqual(len(result["vector"]), 1024)
        self.assertNotIn("sourceSha256", str(request.call_args.args[2]))
        self.assertNotIn("private-test-token", self.output.read_text())

    def test_tampered_or_missing_image_hash_blocks_before_dispatch(self):
        for missing in (False, True):
            with self.subTest(missing=missing):
                if missing:
                    self.payload["images"][0].pop("tightSha256")
                    self.input.write_text(json.dumps(self.payload), encoding="utf-8")
                else:
                    (self.root / "roi.png").write_bytes(b"tampered")
                with patch.object(adapter, "_request") as request:
                    with self.assertRaisesRegex(ValueError, "IMAGE_(TAMPERED|HASH_REQUIRED)"):
                        adapter.run(self.input, self.output)
                    request.assert_not_called()

    def test_path_escape_blocks_before_dispatch(self):
        self.payload["images"][0]["tight"] = "../outside.png"
        self.input.write_text(json.dumps(self.payload), encoding="utf-8")
        with patch.object(adapter, "_request") as request:
            with self.assertRaisesRegex(ValueError, "IMAGE_PATH_INVALID"):
                adapter.run(self.input, self.output)
            request.assert_not_called()

    def test_invalid_vectors_versions_and_device_never_produce_success(self):
        variants = [
            {"vectors": [[1.0] * 1023]}, {"vectors": [[0.0] * 1024]},
            {"vectors": [[float("nan")] * 1024]}, {"vectors": [[True] * 1024]},
            {"encoderVersion": "other"}, {"pipeline": "other"},
            {"device": "cpu"}, {"device": None}, {"executionMode": None},
            {"modelCallCount": True}, {"modelCallCount": 2},
        ]
        for variant in variants:
            with self.subTest(variant=list(variant)):
                with patch.object(adapter, "_request", return_value={**self.response, **variant}):
                    with self.assertRaises(ValueError):
                        adapter.run(self.input, self.output)
                self.assertFalse(self.output.exists())

    def test_only_loopback_encoder_endpoints_allowed(self):
        for url in ("https://example.invalid/gpu/encode", "http://127.0.0.1:8097/other",
                    "http://127.0.0.1:8097/gpu/encode?token=secret",
                    "http://user:secret@127.0.0.1:8097/gpu/encode", "file:///private"):
            with self.subTest(url=url), self.assertRaisesRegex(ValueError, "LOOPBACK"):
                adapter._loopback_url(url)
        self.assertEqual(adapter._loopback_url("http://127.0.0.1:8097/gpu/encode"),
                         "http://127.0.0.1:8097/gpu/encode")

    def test_transport_disables_proxy_and_redirects(self):
        with patch.object(adapter, "build_opener") as build:
            build.return_value.open.return_value.__enter__.return_value.read.return_value = b"{}"
            adapter._request("http://127.0.0.1:8097/gpu/encode", "private-token", [])
        self.assertIsInstance(build.call_args.args[0], adapter.ProxyHandler)
        self.assertEqual(build.call_args.args[0].proxies, {})
        self.assertIsInstance(build.call_args.args[1], adapter._NoRedirect)
        self.assertIsNone(adapter._NoRedirect().redirect_request(None, None, 302, "", {}, "http://example.invalid"))


if __name__ == "__main__":
    unittest.main()
