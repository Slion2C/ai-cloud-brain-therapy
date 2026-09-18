# 医生声纹注册 · 说话人识别增强

> 日期：2026-09-14
> 关联：`feat-realtime-role-diarization`（问诊转写实时角色划分，已完成）
> 目标：在实时角色划分基础上引入医生声纹注册，用声学信号提升"医生 vs 患者"判定准确率

---

## 1. 背景

### 1.1 现状

`feat-realtime-role-diarization` 已上线，采用 LLM 文本分类做角色划分：

- 每段 ASR commit → 送 `SpeakerAttributionService` 打标
- 只有文本信号，无声学信号
- 经验准确率 60-90%（视对话内容而定）
- 典型误判场景：短应答（"嗯"、"好的"）、医生/患者用词相似、患者说话医学化

### 1.2 为什么加声纹

- **每个医生固定不变**：登录后 ASR 音频里"医生"的声音特征是稳定的
- **患者每次不同**：患者是变量，声纹注册意义不大
- **单向识别足够**：只判断"是不是这位医生"即可，另一说话人自动归为患者
- **登录已有身份**：doctor 已经登录，注册声纹是自然工作流的一部分

### 1.3 与现有 LLM 分类的关系

**不是替代，是补强**。两个信号融合：

- 声纹置信度高 → 直接采用声纹结果
- 声纹置信度低（噪声/重叠）→ 回退到 LLM 文本分类
- 两者都不确定 → 保持 `speaker: null`，UI 显"指定角色"chip 交医生手动定

---

## 2. 三种技术路线对比

| 路线 | 位置 | 准确率 | 依赖 | Bundle 影响 | 后端改动 | 工作量 |
|------|------|--------|------|-------------|----------|--------|
| **A. 后端声纹服务** | 后端 | 85-95% | ModelScope CAM++ 或 云 API | 无 | 新微服务 + DB 表 | 1-2 天 |
| **B. 前端 ONNX 模型** | 浏览器 | 80-90% | onnxruntime-web + 说话人 embedding 模型 | +15MB (INT8) | 存声纹到 DB（可选） | 1 天 |
| **C. Meyda.js 轻量方案** | 浏览器 | 65-75% | Meyda.js (MFCC/spectral) | +50KB | 存声纹到 localStorage | 半天 |

### 2.1 A：后端声纹服务（推荐正式生产）

**架构**：

```
前端                          后端
  │                             │
  │  [注册] POST /voiceprint/enroll (5s audio)
  │────────────────────────────▶│
  │                             │  提取 embedding (CAM++)
  │                             │  存 doctor_voiceprint 表
  │◀───────────────────────────│  { embeddingId, quality }
  │                             │
  │  [ASR 转写中]                │
  │  同时缓存 PCM 音频           │
  │                             │
  │  [段 commit] POST /voiceprint/verify (audio window)
  │────────────────────────────▶│
  │                             │  提取 embedding + cosine 比对
  │◀───────────────────────────│  { isDoctor, score }
  │  写入 msg.speaker           │
```

**关键点**：
- 后端可选 3 种实现：ModelScope CAM++（自建 Python 微服务）、Aliyun 智能语音交互-声纹识别（API）、腾讯云声纹（API）
- 前端在 ASR 录音时同步 buffer PCM（复用现有 `processor.onaudioprocess`），commit 时取该段时间窗
- DB 加 `doctor_voiceprint` 表：`(doctor_id, embedding_bytes, quality_score, created_at)`

**优点**：准确率最高、bundle 无变化、算力在服务器
**缺点**：新服务/表/接口、若用云 API 有额外费用

### 2.2 B：前端 ONNX 模型（推荐 MVP）

**架构**：全在浏览器内。加载一个 INT8 量化的说话人 embedding 模型（如 ECAPA-TDNN），用 `onnxruntime-web` 运行。

**候选模型**：
- ECAPA-TDNN INT8 量化 (~12-15MB)
- ResNet34-VoxCeleb 蒸馏版 (~8MB)
- CAM++ ONNX 导出（如可行）

**存储方案**：
- 声纹 embedding 存 backend DB（跨设备）+ localStorage 缓存
- 首次登录设备提示录 5s 声纹
- 后续每次登录从 backend 拉取，本地做比对

**优点**：完全前端、隐私好、无后端改动
**缺点**：+15MB bundle、老医院电脑 CPU 推理 300-500ms/次

### 2.3 C：Meyda.js（不推荐主判据，可作辅助）

**局限**：
- MFCC + cosine 只能区分明显不同的声音
- 男女声容易区分（~85%），同性别中同龄段（如两位中年女医生）区分弱
- 噪声环境下退化严重

**唯一合理用法**：作为 LLM 分类的辅助信号，当 LLM 置信度低时用 Meyda 结果做 tie-breaker。不作为主判据。

---

## 3. 推荐路径

**分两步走**：

**Step 1（MVP，1 天）**：走路线 B
- 前端 onnxruntime-web + 一个开源说话人 embedding 模型
- 声纹存 localStorage（先不跨设备）
- 上线跑一周收集实际准确率
- 医生工作站加"录制声纹"入口（登录后一次性/每次开机可重录）

**Step 2（生产化，视 Step 1 效果）**：升级路线 A
- 如果 B 的准确率 ≥ 85%，就地固化即可
- 如果不够，把 embedding 提取迁到后端，改用更大的模型 + 云 API

---

## 4. 与现有代码的集成点

### 4.1 前端

- `views/OutpatientWorkbench.vue`
  - 新增 `voiceprintEmbedding` 状态（登录后拉取）
  - `classifyNewSegment` 融合声纹结果 + LLM 结果
- `components/consultation/ChatPanel.vue`
  - 录音时同步 buffer PCM（新增 audio buffer 管理）
  - segment 上加"声纹置信度"tooltip
- `views/LoginView.vue` 或 `AppShell.vue`
  - 加"声纹录制"入口（首次登录引导 / 头像下拉菜单）
- 新建 `composables/useVoiceprint.ts`
  - `enrollVoiceprint(pcm: Float32Array): Promise<Embedding>`
  - `verifySegment(pcm: Float32Array): Promise<{ isDoctor: boolean, score: number }>`

### 4.2 后端（仅路线 A 需要）

- 新建 `voiceprint-service` 微服务（Python + FastAPI + ModelScope）或加到现有 `ai-service`
- DB 迁移：`doctor_voiceprint` 表
- API：
  - `POST /api/voiceprint/enroll`  — 上传音频，返回声纹 ID
  - `POST /api/voiceprint/verify`  — 上传音频，返回是否匹配当前医生

---

## 5. 依赖与前置

- **前端**：`onnxruntime-web`（路线 B）或 `meyda`（路线 C）
- **模型文件**：说话人 embedding ONNX 模型（需先选型 + 量化）
- **音频缓冲**：`ChatPanel.vue` 需扩展 PCM buffer 管理（保留最近 30 秒滑窗）
- **UI**：声纹录制引导界面 + 复录入口
- **权限**：麦克风权限已有（ASR 已用）

---

## 6. 风险与考量

| 风险 | 影响 | 缓解 |
|------|------|------|
| 医生感冒/咽炎时声音变化 | 声纹匹配失败 | 提供"重录声纹"入口；分类失败自动回退 LLM |
| 多个医生共用工作站 | 声纹混淆 | 登录切换时清理 localStorage 声纹缓存；从 backend 拉当前医生的 |
| ONNX 模型 15MB 首次加载慢 | 首屏体验差 | 懒加载，登录后台加载；首次登录时预热 |
| 短语音（<1s）声纹不稳 | 低置信度频繁 | 只对 ≥1.5s 的段跑声纹；短段回退 LLM |
| 患者声音刚好接近医生 | 误判 | 融合逻辑：声纹分数需超过阈值才采用，否则用 LLM |

---

## 7. 验收标准

- [ ] 医生首次登录看到"录制声纹"引导
- [ ] 5 秒录音可完成注册，声纹存储成功
- [ ] 问诊过程中每段 commit 后 UI 显示声纹置信度（可 tooltip）
- [ ] 与既有 LLM 分类融合，最终准确率 ≥ 85%（相比纯 LLM 的 ~75% 提升）
- [ ] 声纹匹配失败时优雅回退到 LLM 分类，无功能中断
- [ ] `npm run build` 通过；`vue-tsc` 无新增错误
- [ ] 医生工作站加载首屏时间不因声纹模型加载而超过 3 秒

---

## 8. 未决问题

1. **路线选型**：先做 B（MVP）还是直接上 A？取决于是否有资源起 Python 微服务。
2. **模型选型**：如果走 B，用哪个开源 embedding 模型？需实测中文场景准确率。
3. **声纹存储**：localStorage 是否够用？跨设备场景（医生换电脑）如何处理？
4. **重录策略**：定期强制重录（如每 30 天）还是只在匹配率下降时提示？
5. **患者声纹**：本方案只做医生声纹。如果未来需要多说话人（如陪同家属），架构需扩展。
