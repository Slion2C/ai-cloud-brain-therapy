---
name: AI 智慧云脑诊疗
description: AI 驱动的智能诊疗患者端 — 简洁、现代、可信赖
colors:
  primary: "oklch(54% 0.12 160)"
  neutral-bg: "oklch(97.5% 0.006 160)"
  neutral-surface: "oklch(99% 0.004 160)"
  neutral-fg: "oklch(18% 0.015 160)"
  neutral-muted: "oklch(48% 0.01 160)"
  neutral-border: "oklch(89% 0.007 160)"
  neutral-soft: "oklch(93% 0.008 160)"
  success: "oklch(54% 0.16 145)"
  warning: "oklch(60% 0.16 65)"
  danger: "oklch(54% 0.18 35)"
typography:
  display:
    fontFamily: "'PingFang SC','Microsoft YaHei',-apple-system,system-ui,sans-serif"
    fontSize: "clamp(34px,4.2vw,48px)"
    fontWeight: 700
    lineHeight: 1.2
    letterSpacing: -0.02
  headline:
    fontFamily: "'PingFang SC','Microsoft YaHei',-apple-system,system-ui,sans-serif"
    fontSize: "clamp(26px,3vw,36px)"
    fontWeight: 700
    lineHeight: 1.25
    letterSpacing: -0.01
  title:
    fontFamily: "'PingFang SC','Microsoft YaHei',-apple-system,system-ui,sans-serif"
    fontSize: 19px
    fontWeight: 600
    lineHeight: 1.4
    letterSpacing: -0.005
  body:
    fontFamily: "'PingFang SC','Microsoft YaHei',-apple-system,system-ui,sans-serif"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 1.6
  label:
    fontFamily: "'PingFang SC','Microsoft YaHei',-apple-system,system-ui,sans-serif"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 1.4
    letterSpacing: 0.06
rounded:
  sm: 10px
  md: 16px
  lg: 22px
spacing:
  xs: 6px
  sm: 10px
  md: 16px
  lg: 28px
  xl: 44px
  xxl: 72px
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "oklch(100% 0 0)"
    rounded: "{rounded.sm}"
    padding: "10px 22px"
  button-primary-hover:
    backgroundColor: "oklch(49% 0.13 160)"
  button-primary-lg:
    backgroundColor: "{colors.primary}"
    textColor: "oklch(100% 0 0)"
    rounded: "{rounded.sm}"
    padding: "14px 32px"
  button-secondary:
    backgroundColor: "{colors.neutral-surface}"
    textColor: "{colors.neutral-fg}"
    rounded: "{rounded.sm}"
    padding: "10px 22px"
    border: "1px solid {colors.neutral-border}"
  button-secondary-hover:
    border: "1px solid {colors.neutral-muted}"
  button-ghost:
    backgroundColor: transparent
    textColor: "{colors.neutral-muted}"
    rounded: "{rounded.sm}"
    padding: "6px 14px"
  button-ghost-hover:
    backgroundColor: "{colors.neutral-soft}"
    textColor: "{colors.neutral-fg}"
  button-outline:
    backgroundColor: transparent
    textColor: "{colors.primary}"
    rounded: "{rounded.sm}"
    padding: "10px 22px"
    border: "1px solid {colors.primary}"
  card-default:
    backgroundColor: "{colors.neutral-surface}"
    textColor: "{colors.neutral-fg}"
    rounded: "{rounded.md}"
    padding: "24px"
    border: "1px solid {colors.neutral-border}"
---

# Design System: AI 智慧云脑诊疗

## 1. Overview

**Creative North Star: "清澈诊室"**

一间光线充足、安静整洁的现代诊室。每一个工具都摆在它该在的位置，墙面素净，光线柔和精确。这里没有刺眼的白炽灯管，没有杂乱堆叠的纸质病历。患者走进来感到安心，不是因为色彩缤纷，而是因为一切井然有序。

这个系统选用简净的设计语言：留白充分的中性色底、单一智慧青强调色、精确克制的字体层级。它明确拒绝传统医院系统的密集感——没有大面积的蓝色块、没有拥挤的数据表格、没有多余的装饰线条。扁平为主、交互时有轻微抬升，动效只有状态反馈，不编排队形。

设计在为 AI 诊疗服务，但不是用"科技感"符号来炫示，而是用清晰的界面建立信任。患者不需要理解 AI 如何工作，只需要通过界面感到安全。

**Key Characteristics:**
- 低信息密度：每个页面只承载患者最需要知道的 3–5 件事
- 单一强调色：智慧青使用面积 ≤10%，保持稀缺感
- 扁平优先：阴影仅用于交互反馈，不作为默认装饰
- 精密排版：清晰的层级对比，克制的大标题使用
- 有温度的精确：中性色向智慧青方向偏转，避免纯白纯黑的冰冷

## 2. Colors

中性色均以 h160（青绿方向）微染，与强调色智慧青形成和谐的同类色系关系，而非冲突的冷暖对立。

### Primary
- **智慧青** (`oklch(54% 0.12 160)`): 主强调色。用于主要按钮、链接、活跃指示器、徽章。使用面积不超过页面的 10%，稀缺感是其力量来源。

### Neutral
- **背景白** (`oklch(97.5% 0.006 160)`): 页面背景色。极浅的青绿微染，几乎不可察觉，避免纯白的刺眼。
- **表面白** (`oklch(99% 0.004 160)`): 卡片、导航栏、面板表面色。比背景稍亮，形成微妙的层次。
- **软灰色** (`oklch(93% 0.008 160)`): 悬停背景、禁用状态底色、分割线辅助区。
- **边界线** (`oklch(89% 0.007 160)`): 边框、分割线。细而柔和，不抢眼。
- **柔和文字** (`oklch(48% 0.01 160)`): 辅助文本、占位符、功能图标。
- **正文色** (`oklch(18% 0.015 160)`): 主要文字色。不是纯黑，是深灰带轻微青绿。

### Semantic
- **成功绿** (`oklch(54% 0.16 145)`): 确认、已完成、正常。
- **警示橙** (`oklch(60% 0.16 65)`): 待处理、注意、警告。
- **危险红** (`oklch(54% 0.18 35)`): 错误、紧急、异常指标。

### Named Rules
**The 10% Rule.** 智慧青在任何单一页面上的覆盖面积不超过 10%。越稀缺，越有引导力。大面积使用会使界面从"精密"变成"低龄医疗品牌"。

## 3. Typography

**Display & Body Font:** PingFang SC, Microsoft YaHei, -apple-system, system-ui, sans-serif

单一无衬线字族。在中文医疗场景中，使用两套字族会产生不必要的复杂度。通过字重和字号对比建立层级，而非切换字体。

**字符感:** 清朗、开放、不拥挤。中宫放松的字面让长段落也容易阅读。没有装饰性连笔或极端的字距。

### Hierarchy
- **Display** (700, `clamp(34px, 4.2vw, 48px)`, 1.2): Hero 标题、大区段标题。字母间距 -2%。仅在首屏或独立大区段使用，不重复堆叠。
- **Headline** (700, `clamp(26px, 3vw, 36px)`, 1.25): 区段主标题。字母间距 -1%。
- **Title** (600, 19px, 1.4): 卡片标题、表单分组名。字母间距 -0.5%。
- **Body** (400, 15px, 1.6): 正文、描述、列表项。行宽控制在 65–75ch。
- **Label** (500, 12px, 1.4): 辅助文字、徽章、说明。字母间距 +6%，小写易读。

### Named Rules
**The One-Family Rule.** 全部文字使用同一无衬线字族。层级仅通过字重和字号区分，不混入衬线或黑体以外的字族。

## 4. Elevation

系统采用**扁平优先**策略。深度不通过阴影模拟物理堆叠，而通过背景色的明度层次实现。阴影仅出现在用户交互的时候，作为反馈信号。

页面背景是 `neutral-bg`，表面（卡片、导航栏）是 `neutral-surface`，两者间 1.5% 的明度差足以建立层次而不依赖阴影。

### Shadow Vocabulary
- **shadow-sm** (`0 1px 4px rgba(0,0,0,0.05)`): 卡片的默认状态。只增加纸上质感，不制造深度。
- **shadow-md** (`0 6px 20px rgba(0,0,0,0.06)`): 交互性卡片的悬停状态。提升感温和，不拖长尾。
- **shadow-lg** (`0 12px 32px rgba(0,0,0,0.08)`): 模态、下拉菜单、弹出面板。唯一制造显著深度的层级。

### Named Rules
**The Flat-By-Default Rule.** 表面在静态时是平的。阴影仅作为状态变化的反馈出现（悬停、聚焦、弹出）。永远不要给静态卡片叠加阴影。

## 5. Components

### Buttons
- **Shape:** 温和的直角 (radius 10px)。不尖锐也不过分圆润。
- **Primary:** 智慧青底色 + 白色文字。填充 10px 22px（lg 为 14px 32px）。悬停时加深 5% (`oklch(49% 0.13 160)`)。
- **Secondary:** 白色表面 + 1px 边界线。悬停时边线加深为柔和文字色。
- **Ghost:** 透明底 + 柔和文字色。悬停时浮现软灰色背景。
- **Outline:** 透明底 + 1px 智慧青边线。纯框架式，用于次要但需要引导的场景。
- **状态:** 所有按钮点击时下沉 1px (`transform: translateY(1px)`)。聚焦时有 2px 智慧青外轮廓。

### Cards
- **形状:** 明显圆角 (16px radius)。比按钮更柔和，暗示这是一个容器而非常规控件。
- **背景:** 白色表面 (`neutral-surface`)，不设默认阴影。
- **边界:** 1px 边界线。
- **内边距:** 24px（一致，不随内容变化）。
- **交互状态 (可点击卡片):** 悬停出现 shadow-md，`translateY(-2px)` 微提升。参照健康指标卡片和病历卡片。

### Chips / Badges
- **形状:** 全圆 (999px pill)。
- **智慧青:** 软青底 + 智慧青文字。用于"AI 生成"、"新功能"等中性标注。
- **警示橙:** 软橙底 + 橙色文字。用于"待取药"、"有异常"等需注意状态。
- **成功绿:** 软绿底 + 绿色文字。用于"已确认"、"已完成"。
- **危险红:** 软红底 + 红色文字。用于紧急标记。
- **中性灰:** 软灰底 + 柔和文字。用于不可交互的状态标记。

### Navigation (Topnav)
- **布局:** 左右结构，logo + 链接区 + 用户菜单。粘性定位，带 16px backdrop blur。
- **Logo:** 智慧青图标 + 粗体名称。
- **链接:** 柔和文字色，12–14px。悬停变为正文色 + 软灰背景。活跃项加粗。
- **用户徽章:** 圆形头像占位 + 名称。悬停指向个人中心。

### Inputs / Fields
- **样式:** 白色表面 (`neutral-surface`)，1px 边界线，10px 圆角。
- **聚焦:** 边界线变为智慧青。不增加发光效果。
- **禁用:** 背景降为软灰色。

## 6. Do's and Don'ts

### Do:
- **Do** 保持智慧青使用面积 ≤10%。它越少见，点击率越高。
- **Do** 使用 `neutral-bg` 和 `neutral-surface` 的两层背景来建立页面层次，而非阴影。
- **Do** 给可交互卡片添加悬停上浮效果（shadow-md + translateY(-2px)）。
- **Do** 保持全站同一种无衬线字族，只用字重字号区分层级。
- **Do** 让留白成为导航工具。信息块之间的间距大于块内间距，自然形成视觉分组。

### Don't:
- **Don't** 使用彩虹色或第二种强调色。智慧青是唯一的色调出口。语义色仅限红/橙/绿。
- **Don't** 在静态卡片上叠加阴影。卡片默认为扁平，阴影仅出现在交互态。
- **Don't** 使用 em dashes。用逗号、句号或括号代替。
- **Don't** 堆叠同尺寸的图标+标题+描述的卡片网格——这是 SaaS 仪表盘的陈词滥调。
- **Don't** 使用渐变文字 (`background-clip: text`) 或玻璃拟态作为默认装饰。
- **Don't** 使用 `border-left` 或 `border-right` 超过 1px 作为彩色侧条纹。改用完整的背景色或边框。
- **Don't** 模仿传统医院系统：避免大面积蓝色、密集数据表格、拥挤的信息布局。
- **Don't** 在首页展示超过 5 个信息区块。超出部分放入导航页面。
