import importlib
import json
import httpx
import numpy as np
import tempfile
from fastapi.testclient import TestClient


def test_auth_and_no_remote_upload_before_pixel_review(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR",str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN","x"*32)
    from lesion import app as module
    importlib.reload(module)
    client=TestClient(module.app)
    assert client.get('/health').status_code in (401,403)
    headers={"Authorization":"Bearer "+"x"*32}
    r=client.post('/detect',headers=headers,json={"batchId":"a"*32,"seriesId":"b"*32,"pixelsReviewed":False})
    assert r.status_code==422
    assert "像素" in r.json()["detail"] or "烧录" in r.json()["detail"]


def test_remote_payload_excludes_patient_tags(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR",str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN","x"*32)
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module,"load_series",lambda *args:(np.zeros((4,4,3)),{"affineLps":np.eye(4).tolist(),"PatientName":"PRIVATE"}))
    monkeypatch.setattr(module,"series_path",lambda *args:tmp_path)
    def remote(path,files):
        assert path=="/gpu/detect"
        with np.load(files['volume'][1],allow_pickle=False) as z:
            assert set(z.files)=={'volume','affine'}
        return {"lesions":[]}
    monkeypatch.setattr(module,"remote",remote)
    r=TestClient(module.app).post('/detect',headers={"Authorization":"Bearer "+"x"*32},json={"batchId":"a"*32,"seriesId":"b"*32,"pixelsReviewed":True})
    assert r.status_code==200
    assert r.json()["lesions"]==[]
    assert r.json()["timings"]["transferAndDetectionSeconds"]>=0


def test_region_labels_saved_locally_and_stale_labels_removed(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR",str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN","x"*32)
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module,"load_series",lambda *args:(np.zeros((4,4,3)),{"affineLps":np.eye(4).tolist()}))
    monkeypatch.setattr(module,"series_path",lambda *args:tmp_path)
    labels=np.zeros((4,4,3),dtype=np.uint8)
    labels[1:3,1:3,1]=4
    replies=[{"lesions":[],"regionLabels":module.pack_labels(labels)},{"lesions":[],"regionLabels":None},
             {"lesions":[],"regionLabels":module.pack_labels(labels[:, :, :2])}]
    monkeypatch.setattr(module,"remote",lambda *args,**kwargs:replies.pop(0))
    client=TestClient(module.app)
    body={"batchId":"a"*32,"seriesId":"b"*32,"pixelsReviewed":True}
    headers={"Authorization":"Bearer "+"x"*32}
    r=client.post('/detect',headers=headers,json=body)
    assert r.status_code==200 and "regionLabels" not in r.json()
    with np.load(tmp_path/"regions.npz") as saved:
        assert np.array_equal(saved["labels"],labels)
    assert client.post('/detect',headers=headers,json=body).status_code==200
    assert not (tmp_path/"regions.npz").exists()
    r=client.post('/detect',headers=headers,json=body)
    assert r.status_code==422 and "区域标签图" in r.json()["detail"]


def test_upstream_timeout_is_explicit_failure_without_fake_result(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR",str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN","x"*32)
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module,"load_series",lambda *args:(np.zeros((4,4,3)),{"affineLps":np.eye(4).tolist()}))
    monkeypatch.setattr(module,"remote",lambda *args,**kwargs: (_ for _ in ()).throw(httpx.ReadTimeout("test timeout")))
    response=TestClient(module.app).post('/detect',headers={"Authorization":"Bearer "+"x"*32},json={"batchId":"a"*32,"seriesId":"b"*32,"pixelsReviewed":True})
    assert response.status_code==503
    assert "未生成模拟结果" in response.json()["detail"]


def test_remote_upload_bypasses_environment_proxy(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_GPU_URL", "http://127.0.0.1:8097")
    monkeypatch.setenv("LESION_GPU_TOKEN", "y" * 32)
    from lesion import app as module
    importlib.reload(module)
    captured = {}

    class Response:
        status_code = 200
        headers = {"content-type": "application/json"}

        @staticmethod
        def json():
            return {"ok": True}

    def post(url, **kwargs):
        captured.update(kwargs)
        return Response()

    monkeypatch.setattr(module.httpx, "post", post)
    with tempfile.TemporaryFile() as source:
        source.write(b"payload")
        source.seek(0)
        assert module.remote("/gpu/detect", files={"volume": ("volume.npz", source, "application/octet-stream")}) == {"ok": True}
        assert captured["files"]["volume"][1] is source
        assert source.read() == b"payload"
    assert captured["trust_env"] is False


def test_empty_reviewed_retrieval_is_explicit_no_lesions(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR",str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN","x"*32)
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module,"load_series",lambda *args:(np.zeros((4,4,3)),{"spacing":[1,1,1]}))
    remote_called=False
    def remote(*args,**kwargs):
        nonlocal remote_called
        remote_called=True
        raise AssertionError("empty retrieval must not call GPU")
    monkeypatch.setattr(module,"remote",remote)
    response=TestClient(module.app).post('/retrieve',headers={"Authorization":"Bearer "+"x"*32},json={"batchId":"a"*32,"seriesId":"b"*32,"pixelsReviewed":True,"lesions":[]})
    assert response.status_code==200
    assert response.json()["status"]=="NO_LESIONS"
    assert remote_called is False


def test_retrieval_runs_encoder_and_corpus_locally(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.delenv("LESION_LIBRARY_URL", raising=False)
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module, "load_series", lambda *args: (
        np.zeros((32, 32, 4)), {"spacing": [1, 1, 1]}))
    monkeypatch.setattr(module, "remote", lambda *args, **kwargs:
                        (_ for _ in ()).throw(AssertionError("local retrieval must not call remote GPU")))
    encoded = []

    def local_encoder(queries):
        encoded.extend(queries)
        return [[1.0, 0.0]], "encoder-local"

    monkeypatch.setattr(module, "encode_queries_locally", local_encoder)

    class LocalCorpus:
        def __init__(self, root):
            assert root == module.CORPUS_ROOT

        def search(self, lesions, vectors, version, excluded):
            assert version == "encoder-local"
            assert vectors == [[1.0, 0.0]]
            assert excluded == ["current-subject"]
            return {"status": "MATCHED", "snapshot": "local-snapshot", "matches": [{
                "lesionId": lesions[0]["lesionId"],
                "cases": [{"evidenceId": "e1", "caseId": "c1", "roiImage": "data:image/png;base64,ok"}],
            }], "caseRanking": []}

    monkeypatch.setattr("lesion.corpus.Corpus", LocalCorpus)
    response = TestClient(module.app).post(
        "/retrieve",
        headers={"Authorization": "Bearer " + "x" * 32},
        json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True,
              "excludedSubjects": ["current-subject"],
              "lesions": [{"lesionId": "L1", "box": [4, 4, 1, 12, 12, 3], "origin": "DOCTOR"}]})
    assert response.status_code == 200
    assert len(encoded) == 1 and encoded[0]["lesionId"] == "L1"
    assert response.json()["retrievalExecutionLocation"] == "LOCAL"
    assert response.json()["matches"][0]["cases"][0]["imageSource"] == "LOCAL_SNAPSHOT"


def test_evidence_validation_is_local(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module, "remote", lambda *args, **kwargs:
                        (_ for _ in ()).throw(AssertionError("evidence validation must not call remote")))

    class LocalCorpus:
        def __init__(self, root):
            assert root == module.CORPUS_ROOT

        def valid(self, ids):
            return ids == ["e1"]

    monkeypatch.setattr("lesion.corpus.Corpus", LocalCorpus)
    client = TestClient(module.app)
    headers = {"Authorization": "Bearer " + "x" * 32}
    assert client.post("/evidence/validate", headers=headers, json={"ids": ["e1"]}).json() == {"valid": True}


def test_health_reports_evaluation_evidence_when_mounted(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    evidence = tmp_path / "evidence"
    evidence.mkdir()
    (evidence / "public-evidence-freeze-report.json").write_text(json.dumps(
        {"freezeName": "f1", "trainingOverlap": {"status": "LOCAL_COHORT_NO_MATCH", "clinicalScorable": False}}), encoding="utf-8")
    (evidence / "training-overlap-report.json").write_text(json.dumps(
        {"status": "KNOWN_OVERLAP", "testIndependence": False}), encoding="utf-8")
    (evidence / "ai-simulated-review-report.json").write_text(json.dumps(
        {"status": "AI_SIMULATED", "humanReviewed": False}), encoding="utf-8")
    (evidence / "checksums.json").write_text(json.dumps({"files": {"a": "x"}}), encoding="utf-8")
    monkeypatch.setenv("AIC_EVIDENCE_DIR", str(evidence))
    from lesion import app as module
    importlib.reload(module)
    r = TestClient(module.app).get("/health", headers={"Authorization": "Bearer " + "x" * 32})
    assert r.status_code == 200
    ev = r.json()["evaluationEvidence"]
    assert ev["mounted"] is True
    assert ev["freezeName"] == "f1"
    assert ev["trainingOverlapStatus"] == "LOCAL_COHORT_NO_MATCH"
    assert ev["trainingTestIndependence"] is False
    assert ev["clinicalScorable"] is False
    assert ev["simulatedReviewStatus"] == "AI_SIMULATED"
    assert ev["humanReviewed"] is False
    assert ev["checksumsPresent"] is True


def test_health_evaluation_evidence_unmounted(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("AIC_EVIDENCE_DIR", str(tmp_path / "missing"))
    from lesion import app as module
    importlib.reload(module)
    r = TestClient(module.app).get("/health", headers={"Authorization": "Bearer " + "x" * 32})
    assert r.status_code == 200
    ev = r.json()["evaluationEvidence"]
    assert ev["mounted"] is False
    assert ev["checksumsPresent"] is False


def test_health_uses_overlap_audit_when_freeze_status_is_unknown(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    evidence = tmp_path / "evidence"
    evidence.mkdir()
    (evidence / "public-evidence-freeze-report.json").write_text(json.dumps(
        {"freezeName": "f1", "trainingOverlap": {"status": "UNKNOWN", "clinicalScorable": False}}), encoding="utf-8")
    (evidence / "training-overlap-report.json").write_text(json.dumps(
        {"status": "KNOWN_OVERLAP", "testIndependence": False}), encoding="utf-8")
    monkeypatch.setenv("AIC_EVIDENCE_DIR", str(evidence))
    from lesion import app as module
    importlib.reload(module)
    response = TestClient(module.app).get(
        "/health", headers={"Authorization": "Bearer " + "x" * 32})
    assert response.status_code == 200
    assert response.json()["evaluationEvidence"]["trainingOverlapStatus"] == "KNOWN_OVERLAP"


def test_remote_retrieval_endpoint_is_disabled_by_default(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_ROLE", "gpu")
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.delenv("LESION_ALLOW_REMOTE_RETRIEVAL", raising=False)
    from lesion import app as module
    importlib.reload(module)
    response = TestClient(module.app).post(
        "/gpu/retrieve",
        headers={"Authorization": "Bearer " + "x" * 32},
        json={"lesions": [], "vectors": [], "excludedSubjects": [], "encoderVersion": "unused"})
    assert response.status_code == 404


def test_local_cpu_demo_mode_is_explicit_and_does_not_call_remote(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_EXECUTION_MODE", "local")
    from lesion import app as module
    importlib.reload(module)
    volume = np.zeros((8, 8, 3), dtype=np.float32)
    volume[3, 4, 1] = 100
    monkeypatch.setattr(module, "load_series", lambda *args: (volume, {"affineLps": np.eye(4).tolist(), "spacing": [1, 1, 1]}))
    monkeypatch.setattr(module, "series_path", lambda *args: tmp_path)
    monkeypatch.setattr(module, "remote", lambda *args, **kwargs: (_ for _ in ()).throw(AssertionError("demo must not call remote")))
    headers = {"Authorization": "Bearer " + "x" * 32}
    client = TestClient(module.app)
    detected = client.post("/detect", headers=headers,
                           json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True})
    assert detected.status_code == 200
    assert detected.json()["demoOnly"] is True
    assert detected.json()["executionMode"] == "LOCAL_CPU_DEMO"
    assert detected.json()["modelVersion"] == "demo-cpu-baseline-v1"
    health = client.get("/health", headers=headers)
    assert health.status_code == 200
    assert health.json()["executionMode"] == "LOCAL_CPU_DEMO"
    assert health.json()["demoOnly"] is True
    assert health.json()["localModelConfigured"] is True
    assert health.json()["remoteModelConfigured"] is False


def test_unavailable_remote_gpu_host_refuses_calls_without_demo_fallback(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_EXECUTION_MODE", "remote")
    monkeypatch.setenv("LESION_REMOTE_GPU_HOST_STATUS", "UNAVAILABLE")
    monkeypatch.setenv("LESION_ALLOW_REMOTE_RETRIEVAL", "true")
    monkeypatch.setenv("LESION_GPU_URL", "http://127.0.0.1:8097")
    monkeypatch.setenv("LESION_GPU_TOKEN", "y" * 32)
    monkeypatch.setenv("LESION_LIBRARY_URL", "http://127.0.0.1:8098")
    monkeypatch.setenv("LESION_LIBRARY_TOKEN", "z" * 32)
    from lesion import app as module
    importlib.reload(module)
    volume = np.zeros((8, 8, 3), dtype=np.float32)
    monkeypatch.setattr(module, "load_series", lambda *args: (volume, {"affineLps": np.eye(4).tolist(), "spacing": [1, 1, 1]}))
    monkeypatch.setattr(module.httpx, "post", lambda *args, **kwargs: (_ for _ in ()).throw(AssertionError("unavailable host must not open a network call")))
    monkeypatch.setattr(module.httpx, "get", lambda *args, **kwargs: (_ for _ in ()).throw(AssertionError("unavailable host must not open a network call")))
    headers = {"Authorization": "Bearer " + "x" * 32}
    client = TestClient(module.app)
    detected = client.post("/detect", headers=headers,
                           json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True})
    assert detected.status_code == 422
    assert detected.json()["detail"] == module.REMOTE_HOST_UNAVAILABLE_MESSAGE
    retrieved = client.post("/retrieve", headers=headers,
                            json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True,
                                  "lesions": [{"lesionId": "L1", "box": [1, 1, 0, 4, 4, 2], "origin": "DOCTOR"}]})
    assert retrieved.status_code == 422
    assert retrieved.json()["detail"] == module.REMOTE_HOST_UNAVAILABLE_MESSAGE
    try:
        module.library_get("/library/evidence/demo")
    except ValueError as exc:
        assert str(exc) == module.REMOTE_HOST_UNAVAILABLE_MESSAGE
    else:
        raise AssertionError("library read must be refused")
    health = client.get("/health", headers=headers).json()
    assert health["executionMode"] == "REMOTE_GPU_UNAVAILABLE"
    assert health["demoOnly"] is False
    assert health["runtimeAvailable"] is False
    assert health["remoteGpuHostStatus"] == "UNAVAILABLE"
    assert health["customModelAttached"] is False
    assert health["gpuConfigured"] is False
    assert health["remoteModelConfigured"] is False
    assert health["imageLibraryConfigured"] is False
    assert health["retrievalExecutionLocation"] == "REMOTE_GPU_UNAVAILABLE"


def test_remote_detection_does_not_switch_retrieval_to_demo(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_EXECUTION_MODE", "remote")
    monkeypatch.setenv("LESION_REMOTE_GPU_HOST_STATUS", "AVAILABLE")
    monkeypatch.setenv("LESION_ALLOW_REMOTE_RETRIEVAL", "false")
    monkeypatch.setenv("LESION_GPU_URL", "http://127.0.0.1:8097")
    monkeypatch.setenv("LESION_GPU_TOKEN", "y" * 32)
    from lesion import app as module
    importlib.reload(module)
    volume = np.zeros((8, 8, 3), dtype=np.float32)
    monkeypatch.setattr(module, "load_series", lambda *args: (volume, {"affineLps": np.eye(4).tolist(), "spacing": [1, 1, 1]}))
    monkeypatch.setattr(module, "series_path", lambda *args: tmp_path)

    def fake_remote(path, **kwargs):
        assert path == "/gpu/detect"
        return {"lesions": [], "executionMode": "LOCAL_CPU_DEMO", "demoOnly": True, "clinicalStatus": "SCORED"}

    monkeypatch.setattr(module, "remote", fake_remote)
    headers = {"Authorization": "Bearer " + "x" * 32}
    client = TestClient(module.app)
    health = client.get("/health", headers=headers).json()
    assert health["detectionExecutionLocation"] == "REMOTE_GPU"
    assert health["retrievalExecutionLocation"] == "REMOTE_RETRIEVAL_DISABLED"
    assert health["retrievalEnabled"] is False
    assert health["demoOnly"] is False
    detected = client.post("/detect", headers=headers,
                           json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True})
    assert detected.status_code == 200
    assert detected.json()["executionMode"] == "REMOTE_GPU"
    assert detected.json()["demoOnly"] is False
    assert detected.json()["researchOnly"] is True
    assert detected.json()["clinicalStatus"] == "UNSCORABLE"
    retrieved = client.post("/retrieve", headers=headers,
                            json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True,
                                  "lesions": [{"lesionId": "L1", "box": [1, 1, 0, 4, 4, 2], "origin": "DOCTOR"}]})
    assert retrieved.status_code == 200
    body = retrieved.json()
    assert body["status"] == "RETRIEVAL_DISABLED"
    assert body["matches"] == []
    assert body["similarCases"] == 0
    assert body["demoOnly"] is False
    assert body["reportDraft"] == "PREPARED_WITHOUT_SIMILAR_CASES"
    assert body["doctorConfirmRequired"] is True
    assert body["warnings"] == [module.REMOTE_RETRIEVAL_DISABLED_MESSAGE]


def test_local_demo_stays_local_when_remote_host_is_unavailable(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_EXECUTION_MODE", "local")
    monkeypatch.setenv("LESION_REMOTE_GPU_HOST_STATUS", "UNAVAILABLE")
    from lesion import app as module
    importlib.reload(module)
    volume = np.zeros((8, 8, 3), dtype=np.float32)
    volume[3, 4, 1] = 100
    monkeypatch.setattr(module, "load_series", lambda *args: (volume, {"affineLps": np.eye(4).tolist(), "spacing": [1, 1, 1]}))
    monkeypatch.setattr(module, "series_path", lambda *args: tmp_path)
    monkeypatch.setattr(module, "remote", lambda *args, **kwargs: (_ for _ in ()).throw(AssertionError("local demo must not call remote")))
    headers = {"Authorization": "Bearer " + "x" * 32}
    client = TestClient(module.app)
    detected = client.post("/detect", headers=headers,
                           json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True})
    assert detected.status_code == 200
    assert detected.json()["executionMode"] == "LOCAL_CPU_DEMO"
    assert detected.json()["demoOnly"] is True
    health = client.get("/health", headers=headers).json()
    assert health["executionMode"] == "LOCAL_CPU_DEMO"
    assert health["remoteGpuHostStatus"] == "UNAVAILABLE"
    assert health["demoOnly"] is True


def test_local_cpu_demo_retrieval_is_safe_review_required(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_EXECUTION_MODE", "local")
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module, "load_series", lambda *args: (
        np.zeros((32, 32, 4), dtype=np.float32), {"spacing": [1, 1, 1], "affineLps": np.eye(4).tolist()}))
    monkeypatch.setattr(module, "remote", lambda *args, **kwargs: (_ for _ in ()).throw(AssertionError("demo must not call remote")))
    response = TestClient(module.app).post(
        "/retrieve", headers={"Authorization": "Bearer " + "x" * 32},
        json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True,
              "lesions": [{"lesionId": "L1", "box": [4, 4, 1, 12, 12, 3], "origin": "DETECTOR",
                           "confidence": .9}]})
    assert response.status_code == 200
    payload = response.json()
    assert payload["demoOnly"] is True
    assert payload["retrievalExecutionLocation"] == "LOCAL_CPU_DEMO"
    assert payload["status"] == "REVIEW_REQUIRED"
    assert payload["matches"][0]["retrievalStatus"] == "REVIEW_REQUIRED"
    assert all(case["demoOnly"] for case in payload["matches"][0]["cases"])


def test_remote_retrieval_strips_patient_and_free_text_fields(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_EXECUTION_MODE", "remote")
    monkeypatch.setenv("LESION_ALLOW_REMOTE_RETRIEVAL", "true")
    monkeypatch.setenv("LESION_GPU_URL", "http://127.0.0.1:8097")
    monkeypatch.setenv("LESION_GPU_TOKEN", "y" * 32)
    from lesion import app as module
    importlib.reload(module)
    monkeypatch.setattr(module, "load_series", lambda *args: (
        np.zeros((32, 32, 4), dtype=np.float32), {"spacing": [1, 1, 1], "affineLps": np.eye(4).tolist()}))
    captured = []

    def fake_remote(path, **kwargs):
        captured.append((path, kwargs))
        if path == "/gpu/encode":
            return {"vectors": [[0.1, 0.2]], "encoderVersion": "remote-v1"}
        return {"status": "MATCHED", "matches": [{"lesionId": "Q1", "cases": []}], "warnings": []}

    monkeypatch.setattr(module, "remote", fake_remote)
    response = TestClient(module.app).post(
        "/retrieve", headers={"Authorization": "Bearer " + "x" * 32},
        json={"batchId": "a" * 32, "seriesId": "b" * 32, "pixelsReviewed": True,
              "excludedSubjects": ["RAW-DICOM-PATIENT-ID"],
              "lesions": [{"lesionId": "L1", "box": [4, 4, 1, 12, 12, 3], "origin": "DOCTOR", "sizeMm": 5,
                           "description": "患者姓名与电话不应离开本机", "anatomy": "肺"}]})
    assert response.status_code == 200
    encode_payload = next(kwargs["data"] for path, kwargs in captured if path == "/gpu/encode")
    assert encode_payload["queries"][0]["lesionId"] == "Q1"
    retrieve_payload = next(kwargs["data"] for path, kwargs in captured if path == "/gpu/retrieve")
    assert "excludedSubjects" not in retrieve_payload
    assert retrieve_payload["lesions"] == [{"lesionId": "Q1", "box": [4.0, 4.0, 1.0, 12.0, 12.0, 3.0], "origin": "DOCTOR", "sizeMm": 5.0}]
    assert "description" not in json.dumps(retrieve_payload, ensure_ascii=False)
    assert "RAW-DICOM-PATIENT-ID" not in json.dumps(retrieve_payload, ensure_ascii=False)
    assert response.json()["matches"][0]["lesionId"] == "L1"
    assert response.json()["warnings"]


def test_remote_retrieval_endpoint_rejects_subject_identifiers(tmp_path, monkeypatch):
    monkeypatch.setenv("LESION_DATA_DIR", str(tmp_path))
    monkeypatch.setenv("LESION_ROLE", "gpu")
    monkeypatch.setenv("LESION_SERVICE_TOKEN", "x" * 32)
    monkeypatch.setenv("LESION_ALLOW_REMOTE_RETRIEVAL", "true")
    from lesion import app as module
    importlib.reload(module)
    response = TestClient(module.app).post(
        "/gpu/retrieve", headers={"Authorization": "Bearer " + "x" * 32},
        json={"lesions": [], "vectors": [], "excludedSubjects": ["patient-raw"], "encoderVersion": "unused"})
    assert response.status_code == 400
