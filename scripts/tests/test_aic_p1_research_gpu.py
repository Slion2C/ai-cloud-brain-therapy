import base64
import copy
from pathlib import Path
import sys
from types import SimpleNamespace
import unittest
from unittest.mock import Mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from aic_p0.core import digest, file_sha, read
from aic_p1.smoke_probe import validate_probe
from aic_p1_research_gpu import CudaWitness, image_signature
import test_aic_p1_smoke_prerequisites as prerequisites
import test_aic_p1_gpu_encode_adapter as encode_tests
import aic_p1_gpu_adapter as adapter
from unittest.mock import patch


class ResearchBindingTests(unittest.TestCase):
    setUp = prerequisites.SmokePrerequisiteTests.setUp

    def test_encoding_only_accepts_bound_research_index_without_production_index(self):
        probe = read(self.probe)
        probe["productionAssetCoverage"] = {"scope": "ENCODING_SMOKE", "complete": True, "modelFiles": 2, "indexFiles": 0}
        probe["researchTunnelVerified"] = True
        probe["gpu"].update(runId=self.run["runId"], bindingSha256=self.run["bindingSha256"],
                            researchIndexBinding={"gallerySha256": self.run["gallerySha256"], "researchIndexSha256": "a" * 64})
        self.assertEqual(validate_probe(probe, self.run, file_sha(self.adapter))["status"], "READY_FOR_SMOKE")
        for field, value in (("runId", "other"), ("bindingSha256", "b" * 64), ("researchIndexBinding", {})):
            changed = copy.deepcopy(probe)
            changed["gpu"][field] = value
            with self.assertRaisesRegex(ValueError, "RESEARCH_ENCODING_BINDING"):
                validate_probe(changed, self.run, file_sha(self.adapter))


class ResearchAdapterTests(unittest.TestCase):
    setUp = encode_tests.GpuEncodeAdapterTests.setUp

    def test_research_endpoint_requires_real_forward_evidence_and_input_binding(self):
        endpoint = "http://127.0.0.1:18199/gpu/encode"
        with patch.object(adapter, "_request", return_value=self.response):
            with self.assertRaisesRegex(ValueError, "CUDA_FORWARD"):
                adapter.run(self.input, self.output, endpoint)
        row = self.payload["images"][0]
        evidence = {"modelParameterDevice": "cuda", "cudaForwardCalls": 2,
                    "inputSetSha256": digest([[row["tightSha256"], row["contextSha256"]]])}
        response = {**self.response, "runtimeEvidenceContract": "aic-p1-cuda-runtime-v1", "cudaEvidence": evidence}
        with patch.object(adapter, "_request", return_value=response):
            self.assertEqual(adapter.run(self.input, self.output, endpoint)["cudaEvidence"], evidence)


class CudaWitnessTests(unittest.TestCase):
    def tensor(self, device):
        return SimpleNamespace(device=SimpleNamespace(type=device))

    def test_model_and_actual_cuda_forwards_are_required(self):
        torch = SimpleNamespace(Tensor=SimpleNamespace, cuda=Mock(), __version__="test", version=SimpleNamespace(cuda="test"))
        torch.cuda.is_available.return_value = True
        model = Mock()
        model.parameters.return_value = [self.tensor("cpu")]
        with self.assertRaisesRegex(ValueError, "MODEL_NOT_ON_CUDA"):
            with CudaWitness(torch, model):
                pass
        model.parameters.return_value = [self.tensor("cuda")]
        model.modules.return_value = [model]
        with CudaWitness(torch, model) as witness:
            witness.observe(model, (self.tensor("cpu"),), self.tensor("cuda"))
        with self.assertRaisesRegex(ValueError, "NO_CUDA_FORWARD"):
            witness.evidence()
        model.register_forward_hook.return_value.remove.assert_called_once()
        witness.observe(model, (self.tensor("cuda"),), self.tensor("cuda"))
        self.assertEqual(witness.evidence()["cudaForwardCalls"], 1)

    def test_image_signature_matches_ordered_frozen_file_hashes(self):
        import hashlib
        data = b"\x89PNG\r\n\x1a\nfixture"
        url = "data:image/png;base64," + base64.b64encode(data).decode()
        sha = hashlib.sha256(data).hexdigest()
        self.assertEqual(image_signature([{"tight": url, "context": url}]), digest([[sha, sha]]))
        with self.assertRaisesRegex(ValueError, "INVALID_PNG"):
            image_signature([{"tight": "http://example.invalid/image.png", "context": url}])


if __name__ == "__main__":
    unittest.main()
