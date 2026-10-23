#!/usr/bin/env bash
set -euo pipefail
# Run from the extracted lesion-imaging directory. Environments live on the system disk;
# weights/cases/indexes live on the data disk and are NOT included in AutoDL saved images.
cd "$(dirname "$0")/.."
if ! command -v conda >/dev/null 2>&1; then
  echo '请使用 AutoDL Miniconda 基础镜像，或先安装 Miniconda。' >&2
  exit 1
fi
eval "$(conda shell.bash hook)"
if ! conda env list | awk '{print $1}' | grep -qx 'cloudbrain-lesion'; then
  conda create -y -n cloudbrain-lesion python=3.11
fi
conda activate cloudbrain-lesion
python -m pip install --upgrade pip
python -m pip install torch==2.4.0 torchvision==0.19.0 --index-url "${LESION_TORCH_INDEX_URL:-https://download.pytorch.org/whl/cu121}"
python -m pip install -r requirements-gpu.txt
python -m pip install einops==0.8.0 ftfy==6.2.3 fvcore==0.1.5.post20221221 mup==1.0.0 timm==1.0.9 sentencepiece==0.2.0 pandas==2.2.3 pyyaml==6.0.2
mkdir -p /root/autodl-tmp/cloudbrain-lesion/models /root/autodl-tmp/cloudbrain-lesion/data
python -m pytest -q
python -c 'import torch; print("CUDA:",torch.cuda.is_available()); print(torch.cuda.get_device_name(0) if torch.cuda.is_available() else "没有检测到GPU，请检查实例")'
echo '依赖安装完成。接下来核验模型条款、获取权重、配置服务令牌并启动工作节点。'
