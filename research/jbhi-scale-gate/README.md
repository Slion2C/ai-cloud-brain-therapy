# JBHI SCALE-Gate 研究包

本目录是 IEEE JBHI / LUNA25 的离线研究代码，与肺结节生产网关 `services/lesion-imaging` 分开维护。生产镜像、AIC P0 校验路径和默认影像测试都不包含这里的算法与实验脚本。

## 与生产代码的边界

研究包单向复用生产侧仍保留的 4 个影像脚本：

- `scripts.compare_crop_pipelines`
- `scripts.evaluate_froc`
- `scripts.evaluate_sr_proxy_ranking`
- `scripts.train_encoder_adapter`

`jbhi` 与 `experiments` 只从本目录解析。`lesion` 与 `scripts` 只从 `services/lesion-imaging` 解析。研究脚本之间的互调使用 `experiments.*`，避免与生产 `scripts` 包同名遮蔽。

生产网关不导入本包。本包的临床输出不能当作已复核结论；缺标签或仅有 CPU 演示时维持 `UNSCORABLE` / `DEMO_ONLY`。

## 安装

```bash
pip install -r research/jbhi-scale-gate/requirements-jbhi.txt
```

不要把这些依赖装进 `services/lesion-imaging/artifacts/aic-p1-tooling-venv`。该环境对齐 CI，只有 `requirements.txt` 和 CPU 版 torch，没有 scipy。

## 测试

在仓库根目录执行：

```bash
pytest research/jbhi-scale-gate/tests -q
```

`pytest.ini` 把研究包根目录放进 `pythonpath`，四个数学不变性测试只依赖 `jbhi`。

## 运行实验脚本

Linux / macOS / Git Bash：

```bash
PYTHONPATH=research/jbhi-scale-gate:services/lesion-imaging python research/jbhi-scale-gate/experiments/run_jbhi_benchmark.py
```

Windows PowerShell：

```powershell
$env:PYTHONPATH = "research/jbhi-scale-gate;services/lesion-imaging"
python research/jbhi-scale-gate/experiments/run_jbhi_benchmark.py
```

`run_luna25_v3e_benign_mass.py` 与 `run_luna25_v3e_grad_scale_match.py` 用当前文件定位研究包根目录，计算自身、`experiments/run_luna25_v3e_nca_extensions.py` 和 `jbhi/visual_only_v3.py` 的 SHA-256。需要改根目录时设置 `JBHI_CODE_DIR`。训练数据与产物仍使用脚本内的服务器绝对路径。

按上面的方式直接运行脚本文件。不要在仓库根目录用 `python -c` 或交互解释器同时把当前目录留在 `sys.path` 里，否则仓库顶层的 `scripts/` 会和 `services/lesion-imaging/scripts` 合成同一个命名空间包。
