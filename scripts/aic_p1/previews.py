"""Source-checked, lossless preview sheets for private fixed-pool review."""
from pathlib import Path

from aic_p0.core import digest, file_sha, read, within, write


def prepare(root, source_manifest, source_root, output):
    from PIL import Image, ImageDraw
    from .workflow import load, source_allowed

    run, cohort = load(root)
    source_root, output = Path(source_root).resolve(), Path(output)
    if output.exists():
        raise ValueError("NEW_PREVIEW_DIRECTORY_REQUIRED")
    source_records = read(source_manifest)
    sources = {r["caseId"]: r for r in source_records}
    if len(sources) != len(source_records):
        raise ValueError("PREVIEW_DUPLICATE_SOURCE_CASE")
    required = {q["caseId"]: q for q in cohort["queries"]}
    candidates = {c for q in cohort["queries"] for c in q["pool"]}
    required.update({r["caseId"]: r for r in cohort["gallery"] if r["caseId"] in candidates})
    verified = {}
    # Verify the entire source set before creating deliverable previews.
    for case_id, row in required.items():
        source = sources.get(case_id)
        if (not source or not source_allowed(row) or source.get("revoked", False) is not False
                or digest(source) != row["sourceSha256"]
                or any(source.get(k) != row.get(k) for k in ("subjectId", "partition", "evidenceId"))
                or source.get("pipeline") != run["versions"]["preprocessing"]):
            raise ValueError("PREVIEW_SOURCE_BINDING_INVALID")
        images = source.get("images", [])
        if not 1 <= len(images) <= 3:
            raise ValueError("PREVIEW_REPRESENTATIVE_IMAGES_MISSING")
        for image in images:
            for scale in ("tight", "context"):
                path = within(source_root, image[scale + "Path"])
                if file_sha(path) != image[scale + "SHA256"]:
                    raise ValueError("PREVIEW_SOURCE_IMAGE_TAMPERED")
        verified[case_id] = source
    output.mkdir(parents=True, mode=0o700)
    previews = {}
    for case_id, source in verified.items():
        rows = []
        for item in source["images"]:
            images = []
            for scale in ("tight", "context"):
                with Image.open(within(source_root, item[scale + "Path"])) as image:
                    images.append(image.convert("RGB"))
            rows.append(images)
        widths = [max(images[n].width for images in rows) for n in (0, 1)]
        height = sum(max(image.height for image in images) + 24 for images in rows)
        sheet = Image.new("RGB", (sum(widths), height), "black")
        draw, y = ImageDraw.Draw(sheet), 0
        for n, images in enumerate(rows):
            for column, image in enumerate(images):
                x = 0 if column == 0 else widths[0]
                draw.text((x + 5, y + 5), f"Slice {n + 1} / {'tight' if column == 0 else 'context'}", fill="white")
                sheet.paste(image, (x, y + 24))
            y += max(image.height for image in images) + 24
        name = "previews/" + digest([run["bindingSha256"], source["caseId"]]) + ".png"
        target = within(output, name)
        target.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        sheet.save(target, format="PNG")
        target.chmod(0o600)
        previews[case_id] = {"path": name, "sha256": file_sha(target), "sourceSha256": required[case_id]["sourceSha256"]}
    pairs = [{"queryId": q["queryId"], "candidateId": c, "query": previews[q["caseId"]], "candidate": previews[c]}
             for q in cohort["queries"] for c in q["pool"]]
    write(output / "preview-manifest.json", {"schema": "aic-p1-preview-manifest-v1", "runId": run["runId"],
          "bindingSha256": run["bindingSha256"], "scope": "fixed_pool", "pairCount": len(pairs), "pairs": pairs}, immutable=True)
    write(output / "preview-provenance.json", {"runId": run["runId"], "sourceManifestSha256": file_sha(source_manifest),
          "manifestSha256": file_sha(output / "preview-manifest.json"), "uniqueSources": len(verified),
          "lossless": True, "resized": False, "pngMetadataCopied": False}, immutable=True)
    return {"status": "PREVIEWS_PREPARED", "pairCount": len(pairs), "uniquePreviews": len(previews),
            "clinicalStatus": "UNSCORABLE"}
