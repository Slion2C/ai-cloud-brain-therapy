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


def main():
    p = argparse.ArgumentParser(description="下载固定版本的研究模型并记录本地权重摘要")
    p.add_argument("--root", required=True)
    p.add_argument("--reviewed-by", required=True)
    p.add_argument("--encoder-terms-source", required=True, help="核验的上游权重条款出处；不能仅填写社区仓库MIT标记")
    p.add_argument("--accept-research-terms", action="store_true", required=True)
    args = p.parse_args()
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
                h = hashlib.sha256()
                with path.open("rb") as stream:
                    while chunk := stream.read(8*1024*1024):h.update(chunk)
                files[path.relative_to(directory).as_posix()] = h.hexdigest()
        result[name] = {"directory":str(directory),"repository":repo,"revision":revision,"sha256":files,
                        "termsReviewedBy":args.reviewed_by,"termsSource":args.encoder_terms_source if name=="encoder" else f"https://huggingface.co/{repo}"}
    (root/"manifest.json").write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding="utf-8")
    print("模型清单已保存；仍需执行真实序列 smoke test，不代表模型效果已验证。")


if __name__ == "__main__":main()
