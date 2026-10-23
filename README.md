# 智慧云脑诊疗

面向“AI + 医学”的诊疗与临床教学平台。患者分诊、门诊接诊、影像解读和学生实训共用一条流程；各 AI 环节调用真实大模型，再由证据门控决定结论能否进入正式记录。

本仓库内容与线上演示环境（Azure VM，`https://20.205.126.0/`）运行的版本一致。

## 目录

| 目录 | 内容 |
|---|---|
| `backend/` | Spring Cloud 微服务：网关、认证、AI、挂号、门诊、处方、检查检验与实训、管理、通知、配置与注册中心 |
| `frontend/ai-cloud-brain-therapy/` | 患者端（Vue 3）：智能分诊、预约挂号、诊疗记录、健康副驾 |
| `frontend/doctor-workstation/` | 医生端（Vue 3）：门诊工作台与 AI 接诊副驾、处方与审核、检查工作台、学生实训 |
| `frontend/admin-management/` | 管理端（Vue 3）：排班、知识库、AI 配置与调用日志、教学管理、权限 |
| `frontend/landing-page/` | 平台入口页 |
| `services/lesion-imaging/` | 影像病灶检索服务（Python）：结构化融合检索 |
| `deploy/` | Docker Compose 部署、Nginx 与 HTTPS 配置、实训病例种子（`training-library/`） |
| `scripts/` | 评测、复现与运维脚本 |
| `docs/` | 仅保留代码运行需要的知识源与评测数据 |

## 运行

需要 Docker 与 Docker Compose，详见 `deploy/README.md`。

```bash
cd deploy
cp .env.example .env      # 填写 LLM_API_KEY、SILICONFLOW_API_KEY、VISION_API_KEY 与内部鉴权密钥
docker compose --env-file .env up -d --build
```

前端单独开发：在各前端目录执行 `npm ci && npm run dev`。

## AI 配置

在 `deploy/.env` 中设置（仓库不含任何密钥）：

- 语言模型：`LLM_ENABLED`、`LLM_BASE_URL`、`LLM_MODEL`、`LLM_API_KEY`
- 视觉模型：`VISION_BASE_URL`、`VISION_MODEL`、`VISION_API_KEY`
- 向量检索：`SILICONFLOW_API_KEY`、`SILICONFLOW_EMBEDDING_MODEL`
- 检查附件预览：`MINIO_PUBLIC_ENDPOINT` 设为对外的 HTTPS 地址

演示环境使用 DeepSeek-V4-Flash（语言）与 Qwen3-VL-32B-Instruct（视觉）。

## 演示账号

| 角色 | 账号 | 密码 |
|---|---|---|
| 患者 | patient001 | 123456 |
| 门诊医生 | doctor001 | 123456 |
| 影像科医生 | exam001 | 123456 |
| 检验医生 | lab001 | 123456 |
| 管理员 | admin | admin123 |

学生账号通过管理端邀请码注册。演示数据均为合成病例。

## 第三方资源

模型与数据来源见 `services/lesion-imaging/MODEL-SOURCES.md`，三维模型署名见 `frontend/ai-cloud-brain-therapy/public/models/ATTRIBUTION.md`。
