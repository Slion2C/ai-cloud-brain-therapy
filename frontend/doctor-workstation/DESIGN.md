---
name: AI 智慧云脑诊疗平台 · 医生工作站
description: 专业冷静的临床工作站设计系统，与患者端共享智慧青色彩语言
colors:
  primary: "oklch(54% 0.12 160)"
  primary-hover: "color-mix(in oklch, var(--accent) 85%, black)"
  primary-soft: "color-mix(in oklch, var(--accent) 14%, transparent)"
  primary-light: "color-mix(in oklch, var(--accent) 6%, var(--surface))"
  primary-bg: "color-mix(in oklch, var(--accent) 5%, var(--bg))"
  neutral-bg: "oklch(97.5% 0.006 160)"
  neutral-surface: "oklch(99% 0.004 160)"
  neutral-fg: "oklch(18% 0.015 160)"
  neutral-muted: "oklch(48% 0.01 160)"
  neutral-border: "oklch(89% 0.007 160)"
  neutral-fg-soft: "oklch(93% 0.008 160)"
  success: "oklch(54% 0.16 145)"
  warning: "oklch(60% 0.16 65)"
  danger: "oklch(54% 0.18 35)"
  info: "oklch(55% 0.10 200)"
  sidebar-bg: "oklch(19% 0.008 160)"
  sidebar-fg: "oklch(72% 0.008 160)"
typography:
  body:
    fontFamily: "'PingFang SC', 'Microsoft YaHei', -apple-system, BlinkMacSystemFont, system-ui, sans-serif"
    fontSize: "15px"
    fontWeight: 400
    lineHeight: 1.6
  display:
    fontFamily: "'PingFang SC', 'Microsoft YaHei', -apple-system, BlinkMacSystemFont, system-ui, sans-serif"
    fontSize: "20px"
    fontWeight: 700
    letterSpacing: "-0.01em"
  title:
    fontFamily: "'PingFang SC', 'Microsoft YaHei', -apple-system, BlinkMacSystemFont, system-ui, sans-serif"
    fontSize: "16px"
    fontWeight: 600
    letterSpacing: "-0.01em"
  label:
    fontFamily: "'PingFang SC', 'Microsoft YaHei', -apple-system, BlinkMacSystemFont, system-ui, sans-serif"
    fontSize: "12px"
    fontWeight: 500
  mono:
    fontFamily: "'JetBrains Mono', 'SF Mono', ui-monospace, Menlo, monospace"
    fontSize: "13px"
rounded:
  sm: "6px"
  md: "10px"
  lg: "16px"
spacing:
  section-gap: "20px"
  card-padding: "16px 20px 20px"
  row-gap: "14px"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "#ffffff"
    rounded: "{rounded.md}"
    padding: "8px 18px"
    typography: "{typography.label}"
  button-primary-hover:
    backgroundColor: "{colors.primary-hover}"
  button-secondary:
    backgroundColor: "{colors.neutral-surface}"
    textColor: "{colors.neutral-fg}"
    borderColor: "{colors.neutral-border}"
    rounded: "{rounded.md}"
    padding: "8px 18px"
  button-ghost:
    backgroundColor: "transparent"
    textColor: "{colors.neutral-muted}"
    rounded: "{rounded.md}"
    padding: "8px 18px"
  card-section:
    backgroundColor: "{colors.neutral-surface}"
    rounded: "{rounded.lg}"
    padding: "0"
    borderColor: "{colors.neutral-border}"
  card-body:
    padding: "16px 20px 20px"
  input:
    backgroundColor: "{colors.neutral-surface}"
    borderColor: "{colors.neutral-border}"
    rounded: "8px"
    padding: "8px 12px"
    typography: "{typography.label}"
  input-focus:
    borderColor: "{colors.primary}"
    boxShadow: "0 0 0 3px {colors.primary-soft}"
  badge-default:
    backgroundColor: "{colors.primary-soft}"
    textColor: "{colors.primary}"
    rounded: "999px"
    padding: "3px 10px"
    typography: "{typography.mono}"
---

# Design System: AI 智慧云脑诊疗平台 · 医生工作站

## 1. Overview

**Creative North Star: "沉静诊室"**

以患者端"清澈诊室"为底色，医生工作站围绕"沉静"展开。这里是一个让医生可以长时间专注工作的临床空间——不冷硬、不浮躁、不装饰过度。智慧青的主色调带来医疗场景中难得的温和镇定感，而高密度的信息布局和克制的用色确保每个像素都在服务临床决策。

设计师工作站的设计服务于效率，但不止于效率。它在专业医疗系统的严谨和现代工具的清爽之间找到了平衡：侧边栏的深绿灰沉稳有力，主内容区的微青底色柔和通透，语义色的使用克制而准确。每一次交互都经过深思，每一处视觉噪声都被消除。

**Key Characteristics:**
- 与患者端共享色彩 DNA（智慧青 h160），布局按医生工作流独立优化
- 扁平优先：默认无阴影，交互态才出现轻微提升感
- 信息密度高但不拥挤：留白节奏经过设计，数据密集区域 14px 间距，内容区域 20px
- 侧边栏深色 + 主区域浅色：提供持续的导航上下文
- 语义色体系完整统一：success/warning/danger/info 在所有组件中一致使用

**明确拒绝的传统医疗系统风格：** 冷硬蓝白 HIS 系统风格、过度装饰的消费级风格、SaaS 仪表盘的千篇一律数字卡片、嵌套卡片造成的信息层级混乱。

## 2. Colors

智慧青 h160 色相贯穿全系统，向绿色偏移但不过分饱和（chroma 0.12），在任何光线条件下都保持可读性与舒适感。

### Primary
- **智慧青** (`oklch(54% 0.12 160)`): 主强调色，用于主按钮、链接、活动状态指示器。在系统中的覆盖率控制在 10% 以下，让每一次出现都有分量。
- **智慧青柔** (`color-mix(in oklch, var(--accent) 14%, transparent)`): 背景着色版本，用于悬停态、轻提示、头像背景等需要暗示但不过分强调的场景。
- **智慧青光** (`color-mix(in oklch, var(--accent) 6%, var(--surface))`): 极淡的微染，用于表格行悬停、卡片强调区域的极轻背景。

### Success / Warning / Danger / Info
- **成功绿** (`oklch(54% 0.16 145)`): 已完成状态、低风险标识。配合 `--success-soft` 背景使用。
- **警示橙** (`oklch(60% 0.16 65)`): 待处理状态、中风险标识。不用于错误信息，仅用于提醒。
- **危险红** (`oklch(54% 0.18 35)`): 高风险标识、错误信息、删除操作。chroma 0.18 是色域内最高红饱和度，确保醒目但不刺眼。
- **信息蓝** (`oklch(55% 0.10 200)`): 信息提示、就诊中状态。带微蓝调的青色，与主智慧青协调。

### Neutral
- **微青素底** (`oklch(97.5% 0.006 160)`): 页面背景。chroma 0.006 的微染足以避免纯白/纯黄的单调感。
- **净白** (`oklch(99% 0.004 160)`): 表面色，用于卡片、表单、顶栏等容器。几乎纯白但有极微的青色倾向。
- **墨青** (`oklch(18% 0.015 160)`): 正文文字色。高对比度保证医疗信息的可读性。
- **灰青** (`oklch(48% 0.01 160)`): 辅助文字色。用于标注、说明、元信息。
- **淡青边** (`oklch(89% 0.007 160)`): 边框与分割线色。chroma 极低避免喧宾夺主。
- **极浅青** (`oklch(93% 0.008 160)`): 背景微色差区域，如搜索框背景、hover 基色。

### Sidebar
- **深青侧栏** (`oklch(19% 0.008 160)`): 侧边栏底色。chroma 0.008 的微青色向避免纯黑死黑感。
- **侧栏文字** (`oklch(72% 0.008 160)`): 侧边栏默认文字色。低对比度设计让导航不抢夺内容注意力。

### Named Rules

**The Single Hue Rule.** 全系统只有一个色相轴：h160 智慧青。语义色（成功绿、警示橙、危险红、信息蓝）各自独立色相，但中性色全部向 h160 微染。禁止引入第二个品牌色相。

**The 10% Rule.** 主强调色在任何页面上的覆盖率不超过 10%。它的稀有性就是它的力量。按钮、链接、活动指示器之外不使用强调色。

## 3. Typography

**系统字族优先。** 医生工作站使用与患者端相同的字族栈：PingFang SC → Microsoft YaHei → system-ui。不在产品 UI 中使用衬线或装饰字体。

**等宽字体：** JetBrains Mono，用于数值、标签、代码片段。医疗场景中大量数字信息（血压、心率、检验值）使用等宽字体保证对齐可读性。

**Character:** 克制的单字族策略。一个经过良好调校的无衬线字体族承载了从标题到数据标签的全部角色。层次通过字重和字号对比实现，而非字族切换。

### Hierarchy
- **Display** (700/20px/1.3, `-0.01em`): 内容区域二级标题。仅用于页内标题，不做展示性排版。
- **Title** (600/16px/1, `-0.01em`): 页面标题、卡片标题、弹窗标题。
- **Section Title** (600/14px/1): 卡片分节标题、侧边栏导航文字。
- **Body** (400/15px/1.6): 正文、表格内容、表单输入。正文行宽控制在 65-75ch。
- **Lead** (400/13px/1.5, `var(--muted)`): 辅助说明文字、元信息。
- **Label** (500/12px/1): 表单标签、按钮文字。小字号配合中等字重保证可读性。
- **Meta** (400/11px/1): 最小信息层级。时间戳、辅助标签。仅在空间极度受限时使用。
- **Numeric** (400/13px/1.4, 等宽字体): 所有临床数值（血压、心率、实验室指标）。`font-variant-numeric: tabular-nums` 保证数字对齐。

### Named Rules

**The Single Family Rule.** 全系统使用一个字族。展示和正文之间不区分字族。字重对比（400/500/600/700）承担所有层级区分任务。

**The Fixed Scale Rule.** 不使用 `clamp()` 流体字号。医生在固定 DPI 的屏幕上工作，流体缩放在侧边栏中反而显得不协调。层级间距比固定在 1.2-1.25 之间。

## 4. Elevation

扁平优先。系统默认状态下所有表面都是平的——没有 `box-shadow`、没有内阴影、没有渐变底色。深度仅通过以下方式表达：

1. **交互反馈提升**：按钮 `:active` 时 `translateY(1px)`，卡片 hover 时出现微阴影。
2. **模态分层**：弹窗使用 `var(--shadow-lg)` 表示最高层级，覆盖层使用半透明黑色。
3. **侧边栏独立平面**：通过暗色背景 + 右侧投影 (`1px 0 12px rgba(0,0,0,0.12)`) 与主内容区形成平面区分。

### Shadow Vocabulary
- **卡片交互阴影** (`0 1px 4px rgba(0,0,0,0.05)`): 卡片默认状态下的极微阴影，几乎不可见但定义了表面边界。
- **提升阴影** (`0 6px 20px rgba(0,0,0,0.06)`): hover 或 focus 时的卡片提升感。
- **模态阴影** (`0 12px 32px rgba(0,0,0,0.08)`): 弹窗、抽屉等浮动元素的高层级阴影。

### Named Rules

**The Flat-by-Default Rule.** 表面在静止状态下是平的。阴影仅响应状态（hover、focus、active、modal）。禁止在静止的卡片、面板或容器上使用超过 `--shadow-sm` 的阴影。

## 5. Components

### Buttons
- **Shape:** 圆角 `--radius-md`（10px），无边框（primary）或 1px 实线边框（secondary）。
- **Primary（智慧青）:** 填充背景 `var(--accent)`，白色文字，`8px 18px` 内边距。hover → 变暗 15%，active → 下移 1px。禁用态 → opacity 0.5。
- **Secondary:** 白色填充，`var(--border)` 边框，正文色文字。hover → 边框加深至 `var(--muted)`。
- **Ghost:** 透明背景，灰色文字。hover → 极浅灰背景。用于表格内操作链接。
- **Danger:** 危险红填充，白色文字。仅用于删除/作废等不可逆操作。
- **尺寸:** 默认 13px 字号，`sm` 12px（`5px 12px`），`lg` 15px（`12px 28px`）。

### Inputs & Fields
- **Style:** 白色背景，1px `var(--border)` 边框，8px 圆角。13px 字号保证在表单中信息密度适中。
- **Focus:** 边框切换为 `var(--accent)` 并伴随 3px `var(--accent-soft)` 光晕。不使用 outline 方式，避免双边框。
- **Select:** 自定义下拉箭头 SVG，右内边距 36px 为箭头留出空间。
- **Error / Disabled:** 禁用态使用 opacity 0.5。错误态通过表单校验类实现，不在此组件中预置。
- **Placeholder:** 浅灰青色 (`oklch(72% 0.008 160)`) ，保证与输入值的视觉区分但不刺眼。

### Cards
- **标准卡片 (`.section-card`):** 白色背景，1px `var(--border)` 边框，`--radius-lg`（16px）圆角。内部标题栏 14px/600 字重，下边框分隔。正文区 `16px 20px 20px` 内边距。
- **统计卡片 (`.stat-card`):** 同上圆角和边框，但内边距缩紧为 `16px 20px`。图标 36px 方形，随语义色变化（accent/success/warning/danger）。
- **规则：** 禁止卡片嵌套。一个卡片内不可再出现完整卡片。

### Badges & Tags
- **Shape:** 999px 胶囊形状，`3px 10px` 内边距，11px 字号。
- **语义规则：** `badge-danger` → 危险红；`badge-warning` → 警示橙；`badge-success` → 成功绿；`badge-accent` → 智慧青；`badge-neutral` → 灰青。
- **状态标签 (`.status-tag`):** 用于表格中"待诊/就诊中/已完成"状态列。形状同 badge，但语义对应：wait→警示橙，treating→信息蓝，done→成功绿。

### Navigation (Sidebar)
- **布局：** 固定宽度 240px，深青底色。Logo + 标题在上方，导航项居中，个人中心在底部自动撑开。
- **文字：** 13px/500，默认侧栏文字色（72% 亮度白色），活动态纯白（100% 亮度）。
- **交互：** hover → 微白底（`rgba(255,255,255,0.07)`），active/target → 更明显的白底（`rgba(255,255,255,0.1)`）。
- **徽标计数：** 危险红胶囊，白色 10px 粗体数字。用于待办数量提示。
- **响应式：** 1024px 以下折叠为 64px 图标栏，hover 展开。导航分组标签在折叠态隐藏。

### Top Header
- **布局：** 固定高度 56px，毛玻璃背景（`backdrop-filter: blur(12px)`），与患者端顶栏处理方式一致。
- **内容：** 页面标题（左）+ 面包屑 + 弹性空间 + 通知按钮 + 医生信息（右）。

### Alerts
- **Shape:** 8px 圆角，`10px 14px` 内边距，12px 字号。使用对应语义色的 `-soft` 背景 + 语义色文字。
- **位置：** 内嵌于内容流中，非悬浮或固定定位。仅用于上下文相关的提示信息。

## 6. Do's and Don'ts

### Do:
- **Do** 使用智慧青 h160 作为唯一品牌色相。所有中性色向 h160 微染（chroma 0.005-0.01）。
- **Do** 使用系统字族（PingFang SC → system-ui），不使用 Noto Sans SC 或 Web 衬线字体。
- **Do** 保持默认状态下表面扁平无阴影。
- **Do** 语义色一致性：danger 仅用于高风险/删除/错误，warning 仅用于待处理/中风险，success 仅用于已完成/低风险。
- **Do** 卡片圆角 16px，按钮圆角 10px，输入框圆角 8px。保持层级一致性：容器 > 交互 > 内部。
- **Do** 在页面标题中使用 `--font-display` 700 字重，正文使用 400 字重，表单标签使用 500 字重。
- **Do** 在展示临床数值（血压、心率、检验值）时使用等宽字体（`font-family: var(--font-mono)`）和 `font-variant-numeric: tabular-nums`。
- **Do** 为每一个交互组件定义 hover、focus、active、disabled 状态。

### Don't:
- **Don't** 使用任何侧条纹边框（`border-left` > 1px 作为彩色强调）。用全边框、背景着色或无代替。
- **Don't** 使用渐变文字（`background-clip: text` + gradient）。始终使用单一实色。
- **Don't** 将毛玻璃效果用于卡片或装饰性表面。毛玻璃仅限顶栏。
- **Don't** 做英雄指标模板。统计卡片应扁平克制，不加渐变和大幅数字特效。
- **Don't** 嵌套卡片。一个卡片内部不应出现另一个完整卡片。
- **Don't** 使用传统医疗系统的冷硬蓝白配色（His 系统风格）。
- **Don't** 引入第二个品牌色相。全系统只有一个智慧青。
- **Don't** 在表格中使用侧条纹颜色标记行。改用背景着色或独立状态列。
- **Don't** 在模态框之外的场景使用非标准交互控件。保持表单控件、按钮、导航词汇在全系统一致。
- **Don't** 使用超过 `--shadow-sm` 的阴影作为卡片默认态。
