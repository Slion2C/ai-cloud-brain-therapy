"""Explicit operator command; no model downloads occur during API requests or startup."""
import argparse
import hashlib
import json
from pathlib import Path

MODELS = {
    "detector": ("MONAI/lung_nodule_ct_detection", "9d6622fda0e52be0a4155fed2e0afb9c17bcd80b"),
    "encoder": ("lion-ai/MedImageInsights", "8b332dbcc542ca6b84b955269e547533960ab197"),
    "reranker": ("BAAI/bge-reranker-v2-m3", "953dc6f6f85a1b2dbfca4c34a2796e7dde08d41e"),
}


# TotalSegmentator `total` task only (Apache-2.0); licensed subtasks are never used.
SEGMENTER_REVISION = "TotalSegmentator-2.18.0/v2.0.0-weights"
SEGMENTER_DATASETS = ("Dataset291_TotalSegmentator_part1_organs_1559subj",
                      "Dataset293_TotalSegmentator_part3_cardiac_1559subj",
                      "Dataset297_TotalSegmentator_total_3mm_1559subj")
SEGMENTER_TERMS = "https://github.com/wasserth/TotalSegmentator/blob/v2.18.0/LICENSE"


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        while chunk := stream.read(8*1024*1024):
            h.update(chunk)
    return h.hexdigest()


def segmenter_entry(directory, reviewed_by):
    """Hash already-extracted weights under ``directory/nnunet/results``; AppleDouble files are ignored."""
    directory = Path(directory).resolve()
    files = {}
    for dataset in SEGMENTER_DATASETS:
        base = directory/"nnunet/results"/dataset
        if not base.is_dir():
            raise SystemExit(f"缺少分割权重目录 {base}；请先从 v2.0.0-weights 发布页下载并核对 SHA256SUMS")
        for path in sorted(base.rglob("*")):
            if path.is_file() and not path.name.startswith("._") and path.suffix in {".pth", ".json"}:
                files[path.relative_to(directory).as_posix()] = digest(path)
    if sum(name.endswith("checkpoint_final.pth") for name in files) != len(SEGMENTER_DATASETS):
        raise SystemExit("分割权重不完整")
    return {"directory": str(directory), "repository": "wasserth/TotalSegmentator", "revision": SEGMENTER_REVISION,
            "task": "total", "sha256": files, "termsReviewedBy": reviewed_by, "termsSource": SEGMENTER_TERMS}


def register_segmenter(manifest_path, directory, reviewed_by):
    path = Path(manifest_path)
    data = json.loads(path.read_text(encoding="utf-8"))
    data["segmenter"] = segmenter_entry(directory, reviewed_by)
    temporary = path.with_suffix(".json.tmp")
    temporary.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    temporary.replace(path)
    print(f"已登记解剖分割模型 {len(data['segmenter']['sha256'])} 个文件摘要；原有模型条目未改动。")


def main():
    p = argparse.ArgumentParser(description="下载固定版本的研究模型并记录本地权重摘要")
    p.add_argument("--root", required=True)
    p.add_argument("--reviewed-by", required=True)
    p.add_argument("--encoder-terms-source", help="核验的上游权重条款出处；不能仅填写社区仓库MIT标记")
    p.add_argument("--accept-research-terms", action="store_true", required=True)
    p.add_argument("--register-segmenter", metavar="DIR",
                   help="只把已下载的 TotalSegmentator 权重登记到 ROOT/manifest.json，不下载、不改动其他条目")
    args = p.parse_args()
    if args.register_segmenter:
        register_segmenter(Path(args.root).resolve()/"manifest.json", args.register_segmenter, args.reviewed_by)
        return
    if not args.encoder_terms_source:
        p.error("下载模型时必须提供 --encoder-terms-source")
    from huggingface_hub import snapshot_download
    root = Path(args.root).resolve()
    result = {}
    for name, (repo, revision) in MODELS.items():
        directory = root/name
        snapshot_download(repo, revision=revision, local_dir=directory, max_workers=4,
                          ignore_patterns=["*.onnx", "*.ts", ".git/*", ".idea/*", ".gitattributes",
                                           ".gitignore", ".python-version", "uv.lock", "*.h5"])
        files = {}
        for path in directory.rglob("*"):
            if path.is_file() and ".cache" not in path.parts and path.suffix in {".pt", ".pth", ".bin", ".safetensors", ".py", ".json", ".yaml"}:
                files[path.relative_to(directory).as_posix()] = digest(path)
        result[name] = {"directory":str(directory),"repository":repo,"revision":revision,"sha256":files,
                        "termsReviewedBy":args.reviewed_by,"termsSource":args.encoder_terms_source if name=="encoder" else f"https://huggingface.co/{repo}"}
    (root/"manifest.json").write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding="utf-8")
    print("模型清单已保存；仍需执行真实序列 smoke test，不代表模型效果已验证。")


if __name__ == "__main__":main()
