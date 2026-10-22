# 模型来源与固定版本

以下记录来自 AutoDL 上 `models/manifest.json` 的实际部署清单。模型权重没有随仓库迁移；
启动 GPU 服务前必须重新核对文件摘要和条款。

| 组件 | 固定版本 | 来源与条款入口 |
| --- | --- | --- |
| MONAI lung nodule detector | `9d6622fda0e52be0a4155fed2e0afb9c17bcd80b` | [MONAI/lung_nodule_ct_detection](https://huggingface.co/MONAI/lung_nodule_ct_detection) |
| MedImageInsight encoder adapter | `8b332dbcc542ca6b84b955269e547533960ab197` | [Azure ML model spec](https://github.com/Azure/azureml-assets/blob/72891e189a88b204fc7a8714f49bd6087360baf5/assets/models/system/medimageinsight/spec.yaml) |
| BGE reranker | `953dc6f6f85a1b2dbfca4c34a2796e7dde08d41e` | [BAAI/bge-reranker-v2-m3](https://huggingface.co/BAAI/bge-reranker-v2-m3) |
| P1 self-supervision initialization | `microsoft/rad-dino` revision `110cbc18d5133582e320b43d53bf5c44e410c936`; weight SHA-256 `dbfb9f54459c38773505de64a6ab7807bdcb392610fe1e697166342e43fb91ae` | [Pinned model source](../../docs/evaluation/aic/p1-selfsup-model-source.json), MIT; initialization only, training membership unknown |

AutoDL 清单的条款核验字段为 `termsReviewedBy=Codex-source-verification-2026-09-22-research-deployment`。
这只是部署审计记录，不是临床、监管或许可证替代。社区打包的 MedImageInsight 权重还需在
实际发布前复核上游权利人与用途条款。

模型目录、SHA-256 摘要和 `manifest.json` 应通过受控部署渠道提供；不要把服务令牌、SSH
私钥或 `.env` 复制到仓库和交接文本。

