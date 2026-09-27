import importlib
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
