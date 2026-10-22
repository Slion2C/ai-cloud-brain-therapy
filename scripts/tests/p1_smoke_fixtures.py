"""Synthetic sources and probes for smoke regressions; no clinical data."""
import datetime as dt

from aic_p0.core import digest, file_sha, write
from aic_p1.smoke_probe import EXPECTED_ENDPOINT_SHA256


def adapter_fixture(root, run, cohort):
    sources, rois = [], []
    for index, query in enumerate(cohort["queries"]):
        records, images = [], []
        for n in range(3 - index):
            image = root / f"image-{index}-{n}.png"
            image.write_bytes(b"\x89PNG\r\n\x1a\n" + f"fixture-{index}-{n}".encode())
            sha = file_sha(image)
            records.append({"tightPath": str(image), "contextPath": str(image),
                            "tightSHA256": sha, "contextSHA256": sha})
            images.append({"tight": image.name, "context": image.name,
                           "tightSha256": sha, "contextSha256": sha})
        source = {k: query[k] for k in ("caseId", "subjectId", "partition")}
        source.update(evidenceId=f"evidence-{index}", pipeline="pipeline", images=records)
        query.update(evidenceId=source["evidenceId"], sourceSha256=digest(source))
        name = f"input-{index}.json"
        write(root / name, {"sourceSha256": digest(source), "preprocessing": "pipeline",
                            "modelRevision": "revision", "images": images})
        sources.append(source)
        rois.append({"caseId": query["caseId"], "sourceSha256": query["sourceSha256"],
                     "input": name, "inputSha256": file_sha(root / name)})
    write(root / "source.json", sources)
    write(root / "cohort.json", cohort)
    run["cohortSha256"] = digest(cohort)
    run.pop("bindingSha256")
    run["bindingSha256"] = digest(run)
    write(root / "run.json", run)
    (root / "adapter").write_bytes(b"test adapter")
    config = {"schema": "aic-p1-gpu-adapter-v2", "bindingSha256": run["bindingSha256"],
              "verifiedGpu": True, "tokenVerified": True, "modelRevision": "revision", "preprocessing": "pipeline",
              "executable": "adapter", "executableSha256": file_sha(root / "adapter"), "rois": rois,
              "sourceManifest": "source.json", "sourceManifestSha256": file_sha(root / "source.json"),
              "endpoint": "http://127.0.0.1:18097/gpu/encode"}
    path = root / "adapter.json"
    write(path, config)
    probe = {"schema": "aic-p1-gpu-probe-v2", "runId": run["runId"], "bindingSha256": run["bindingSha256"],
             "adapterSha256": file_sha(path), "createdAt": dt.datetime.now(dt.timezone.utc).isoformat(),
             "hostIdentityVerified": True, "hostIdentityVerificationRelaxed": False, "endpointMatches": True,
             "endpointSha256": EXPECTED_ENDPOINT_SHA256, "tunnelStatus": "running", "status": "READY_FOR_SMOKE",
             "gateway": {"httpStatus": 200, "executionMode": "REMOTE_GPU", "runtimeAvailable": True},
             "gpu": {"httpStatus": 200, "encodeEnabled": True, "modelRevision": "revision",
                     "runtimeEvidenceContract": "aic-p1-cuda-runtime-v1",
                     "preprocessing": "pipeline", "weightsVerified": True, "manifestSha256": "b" * 64},
             "productionAssetCoverage": {"complete": True, "modelFiles": 2, "indexFiles": 2},
             "dispatchNetworkNamespaceSha256": "c" * 64}
    write(root / "probe.json", probe)
    return path, root / "probe.json"
