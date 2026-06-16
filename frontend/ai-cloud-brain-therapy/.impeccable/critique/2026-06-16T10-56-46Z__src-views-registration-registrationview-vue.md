---
target: 预约挂号页面
total_score: 22
p0_count: 2
p1_count: 3
timestamp: 2026-06-16T10-56-46Z
slug: src-views-registration-registrationview-vue
---
## Design Health Score

| # | Heuristic | Score | Key Issue |
|---|-----------|-------|-----------|
| 1 | Visibility of System Status | 3 | Step indicator works，但没有数据加载态 |
| 2 | Match System / Real World | 3 | 挂号流程符合认知，但科室分类可能让患者困惑 |
| 3 | User Control and Freedom | 3 | 上一步可用，但无法直接从 step 3 修改 step 1 |
| 4 | Consistency and Standards | 2 | 与首页/分诊页不一致：无 v-animate、无同一响应式体系、大量 inline style |
| 5 | Error Prevention | 2 | 过去日期禁用，但提交无二次确认 |
| 6 | Recognition Rather Than Recall | 3 | 标签清晰，但切换周次后医生选择丢失 |
| 7 | Flexibility and Efficiency | 1 | 无快捷键、无快速选择、刚性的 3 步流程 |
| 8 | Aesthetic and Minimalist Design | 2 | 干净但通用——彻头彻尾的医院门户模板 |
| 9 | Error Recovery | 2 | 可后退，但无提交失败的错误处理 |
| 10 | Help and Documentation | 1 | 无任何上下文帮助 |
| **Total** | | **22/40** | **Acceptable** |

## Anti-Patterns Verdict

**LLM assessment**: 这个页面高度命中"AI 生成"的典型特征——具体来说是训练数据中那个千篇一律的医院挂号模板。带数字的圆形步骤指示器、分类科室网格里的同尺寸卡片、周历选择器、医生列表（头像首字母 + 姓名 + 职称 + 标签 + 评分），全是标准健康科技模板。

特定 AI 痕迹：
1. **同尺寸卡片网格** — 科室项全是 name/sub/count 的相同卡片
2. **英雄指标模板** — 排队预览区：大号数字 + 小标签 × 3
3. **步骤指示器** — 带连接线的编号圆圈
4. **通用支付选择器** — 4 个选项只有边框切换

## Overall Impression

注册页功能完整，3 步流程逻辑清晰。但视觉上完全没有承接首页和分诊页的设计品质——像一个独立的旧版页面混进了新版应用。

## Priority Issues

### [P0] 同尺寸科室卡片网格
- Why: DESIGN.md 明令禁止的 identical card grids 模式
- Fix: 差异化布局——热门科室大入口，专科用小标签，推荐高亮

### [P0] 缺少响应式断点
- Why: 只有 1 个 600px 媒体查询。其他页面使用 1280/960/640/400 体系
- Fix: 接入统一断点体系。周历移动端改横向滚动

### [P1] 无可访问性（键盘不可操作）
- Why: 科室/时间段/支付选项全部用 div + @click，无 role/tabindex
- Fix: 改为 button 或添加 ARIA + 键盘事件

### [P1] 无加载/错误状态
- Why: 无 loading/error ref。RegistrationDetailView 反而有完整状态
- Fix: 添加骨架屏、错误态、重试

### [P1] 未与 AI 分诊流程连接
- Why: 分诊推荐科室后，用户需重新搜索选择
- Fix: 接受 route query，预选分诊推荐的科室/医生

### [P2] 步骤指示器过于传统
- Why: 1-2-3 编号圆圈 + 绿色完成态，违背不模仿传统医院系统的原则
- Fix: 改用更简洁的表达——面包屑风格或纯 checkmark

### [P2] 大量内联样式
- Why: 散布 style=，与 class-based 体系不一致
- Fix: 提取 CSS 类

### [P2] 英雄指标模板
- Why: 排队预览区大号数字 + 小标签 × 3，正是 hero-metric 禁令
- Fix: 改用时间线或进度条布局

## Cognitive Load

| 检查项 | 结果 |
|--------|:----:|
| 单一焦点 | ✅ |
| 信息分块 | ❌ Step 1 呈现 16 个科室 |
| 分组 | ✅ |
| 视觉层级 | ❌ 所有科室等权 |
| 一次一件事 | ✅ |
| 最少选择 | ❌ Step 1: 16+ 选项 |
| 工作记忆 | ❌ 需记住症状跨步骤传递 |
| 渐进披露 | ❌ 无 AI 推荐优先 |

**4 项失败 = 高认知负荷**

## Persona Red Flags

**Alex（效率型用户）**: 无快捷键。3 步流程最少 3 次点击 + 滚动。周次只能点 ← 上周 / 下周 →。

**Jordan（新手用户）**: Step 1 展示 16 科室，患者可能不知道症状归哪个科。无"不知道该挂哪个科"的引导。

**Sam（无障碍用户）**: 所有交互点都是不可键盘操作的 div/span。屏幕阅读器只能读到无标签圆圈。

**Casey（移动端分心用户）**: 仅一个 600px 媒体查询。时间段 chips 的 max-width:200px 会在小屏溢出。

## Minor Observations
- SelectDoctorView.vue 是废弃跳转页，建议删除路由
- 搜索框 placeholder 使用中文省略号，与其他页面不一致
- 步骤切换无过渡动画
- getTimeSlots/Remaining 每次重估返回不同随机值

## Questions to Consider
1. 如果 AI 分诊已推荐科室，为什么让用户再搜一遍？
2. 把 3 步合并成 2 步会怎样？
3. 挂号是否该在分诊结果后以内联 form 呈现？
