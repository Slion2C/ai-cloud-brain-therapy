# P1.1 离线影像审核交接

该流程只处理固定 Top-50 候选池的相关性审核。审核结果用于技术复评，临床状态仍为
`UNSCORABLE`，不得写入业务数据库、学生成绩、生产索引或排行榜。

## 交接前

1. 在新的私有子运行上执行 `asset-audit`，确认 `runId`、`bindingSha256`、query/gallery/pool
   哈希来自父运行 `aic-p1-20261017-v3`。
2. 为每个 query-candidate pair 准备必要的 query/candidate 预览，并生成符合
   `p1-preview-manifest-v1` 的清单。清单必须绑定当前子运行；5,000 对完整清单的
   `pairCount` 必须为 5,000。缺少预览时任务仍可保存，但状态保持
   `PENDING_PREVIEW_ASSETS`。
3. 运行 `python scripts/run_aic_p1.py review-export --root RUN --preview-manifest MANIFEST`，
   再运行 `python scripts/run_aic_p1.py verify-handoff --root RUN`，确认
   `readyToHandoff=true`。只有 JSON 结构通过不代表图片已齐备。
4. 使用登记且已核验的真人放射科审核者。凭据文件和登记表留在私有目录，不放入交接目录。

## 审核者收到的内容

审核者只获得自己角色的 `reviews/p1-delivery/A/`、`B/` 或 `C/` 目录中的文件。A/B 包隐藏
方法、排名、分数、模型判断和另一审核者答案；C 包只在 A/B 出现分歧后生成，并包含必要的
独立答案与理由。不得发送完整运行目录、审核 key、凭据、令牌、Prompt、模型响应或其他角色的包。

A/B 导出目录各自包含 `review.json` 和完整的相对路径预览。协调者在交接前重新校验实际副本，
不得只发送 JSON 或指向完整运行目录的图片路径。本轮交接归档另提供 `CHECKSUMS.sha256`，
可在自己的目录运行 `sha256sum -c CHECKSUMS.sha256`；归档 SHA-256 见公开聚合回执。

每个任务填写相关性 `0/1/2`、简短理由、带时区的实际标注时间，并将 `confirmed` 设为 `true`。
未完成任务可以保留空答案，导入后会计入待处理状态；不得用空值、零值或猜测替代缺失判断。

## 回收与仲裁

```text
python scripts/run_aic_p1.py review-import --root RUN \
  --submission RETURNED.json --registry REVIEWERS.json
python scripts/run_aic_p1.py review-status --root RUN
```

导入会校验提交包哈希、运行绑定、任务全集、来源引用、角色、凭据哈希、审核时间和理由。
相同提交哈希重复导入是幂等操作；内容不同的提交保留为独立冲突版本。A/B 对同一 pair
的不同答案自动生成 C 仲裁包。仲裁完成前该 pair 不进入标签集合，指标保持 `null`。

完成首轮审核后，使用 `review-repeat --role A` 或 `--role B` 生成固定种子 42 的 30 对延迟
复标任务。复标必须由原审核者完成，且与原标注至少间隔 7 天；不足 7 天时命令保持等待状态。

## 失败原因与状态

| 状态/错误 | 处理 |
|---|---|
| `PENDING_PREVIEW_ASSETS` | 补齐合法预览后重新导出新运行；不补造影像 |
| `INVALID_REVIEWER` / `PROFESSIONAL_ROLE_MISMATCH` | 由登记管理员核验真人和放射科资质 |
| `P1_REVIEW_BINDING_MISMATCH` | 停止回收，确认返回包来自当前子运行 |
| `P1_REVIEW_TASK_TAMPERED` | 丢弃该返回包并保留审计，不覆盖原包 |
| `REVIEW_CONFIRMATION_REQUIRED` | 退回审核者补充理由和确认记录 |
| `REPEAT_INTERVAL_UNDER_SEVEN_DAYS` | 等待达到 7 天，不修改原标注时间 |
| `DISPUTED` | 只交给 C 仲裁；未仲裁不得评分 |

## 私有边界

病例引用、预览、向量、排名、审核内容、身份映射和凭据只保留在 VM 私有目录。公开聚合包
不得包含病例 ID、患者 ID、影像、向量、方法排名、模型响应、Prompt、令牌或凭据。
