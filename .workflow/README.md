# Gitee Go 流水线

本目录的 `ci.yml` 是 Gitee Go 自动 CI 配置，替换旧的失效 `MasterPipeline.yml` / `PRPipeline.yml`。

## 启用方式

1. 登录 Gitee，进入仓库首页，点击顶部 **流水线**。
2. 首次使用按提示开通 **Gitee Go**（账号需绑定手机号；个人仓库有免费构建额度）。
3. 开通后 Gitee Go 会识别 `.workflow/ci.yml` 为流水线 `CloudBrain CI`；无需额外创建环境变量或密钥。
4. 推送到 `master` 分支，或向任意分支提交 PR 时自动触发。

> PR 触发时 Gitee Go 读取源分支最新 commit 中的 `.workflow/ci.yml`，并自动预合并目标分支代码。
> 如果仓库中仍保留 Gitee Go 页面生成的旧流水线文件，需要确保 `.workflow/` 下只有当前配置，避免重复触发。
>
> 默认分支已统一为 `master`；旧的 `merge-mirror-20260927`、`refactor/*` 分支已清理。

## 流水线内容

| 步骤 | 插件 | 命令 | 说明 |
|---|---|---|---|
| `static_governance` | `build@nodejs` | `verify-aic-p0.mjs`、`validate-aic-schemas.mjs`、前端/评测 node 单测 | AIC 静态门禁与 schema |
| `frontend_ci` | `build@nodejs` | `bash init.sh` | 4 个前端应用 `npm ci` + type-check + test + build |
| `backend_ci` | `build@maven` | `cd backend && mvn -B test` | JDK 17 / Maven 3.6.3 后端单测 |
| `deploy_ci` | `build@python` | `python3 -m unittest discover -s deploy/tests -v` | 部署脚本回归测试 |

四个步骤位于同一阶段，互不依赖，并行执行。`strategy.blocking: true` 保证同一流水线上一次构建未结束时下一次排队等待；单步超时 60 分钟。

## 本地等价验证

```bash
node scripts/verify-aic-p0.mjs
node scripts/validate-aic-schemas.mjs
node --test scripts/tests/evaluate-aic-platform.test.mjs scripts/tests/aic-clinical-metrics.test.mjs scripts/tests/validate-aic-schemas.test.mjs
bash init.sh
cd backend && mvn -B test
python3 -m unittest discover -s deploy/tests -v
```

## CD 说明

当前 Gitee Go 流水线负责自动 CI 校验，不自动执行生产部署。生产发布仍通过 `deploy/release.sh` 在目标 VM 上顺序构建和发布；如需接入 Gitee Go 自动部署，需要先在 Gitee Go 中创建主机组并配置 Docker 构建凭据/主机 Agent，再增加 `deploy@agent` 或镜像构建阶段。
