# 云脑管理 · 浅色医疗管理设计系统

## Product
中文医疗平台「云脑诊疗」的管理后台。使用者为医院运营、药事、排班和系统管理员。
核心体验：发现问题 → 查看依据 → 生成建议 → 创建任务 → 追踪结果。
全部业务数据、人物、机构、编号均为虚构原型示例。

## Visual system
- Desktop 1440×1000. White navigation 232px wide; top bar 64px; content padding 24px.
- Primary #078760, background #F3F7F5, panels #FFFFFF, text #182B24, muted #64756C, border #DFE8E2.
- Chinese font Noto Sans SC / PingFang SC / Microsoft YaHei. Body 14px, auxiliary >=12px, page title 24px. Tabular numerals.
- Card radius 12px; light borders; minimal shadows; clean line icons. No photos, marketing hero, dark sidebar, gradients, glowing effects or oversized empty KPI cards.
- Dense but readable operational tables, consistent filter bars, dates, status chips, primary/secondary buttons, drawers and dialogs.
- AI insight panels have a subtle mint background, explicit AI label, source/time, evidence and action. Risks use semantic color plus text.
- Main content is scrollable; calendar/grid headers and drawer actions remain usable. Navigation groups expand/collapse to avoid an overlong menu.

## Navigation
品牌「云脑诊疗」，副标题「管理工作台」。分组和顺序固定：
1. 工作台：运营概览、AI建议与任务。
2. 业务管理：患者管理、医生管理、科室管理、排班管理。
3. 医疗资源：药品管理、检查项目、检验项目、设备分类、设备管理、维保记录、使用记录。
4. 运营分析：门诊量趋势、科室分布、医生排行、处方风险。
5. AI管理：知识库管理、AI运行监控、AI应用配置、AI成效看板。
6. 系统管理：管理员账号、通知模板、通知审计、角色管理、菜单管理、权限点、系统配置。
展开当前所在分组以及工作台，其余分组可折叠。保持每页顺序一致。
顶栏：面包屑、日期环境信息、AI管理助手文字按钮、通知、管理员「周示例」。
全局AI助手为右侧440px抽屉，可展开为宽面板，底部输入框固定。

## Shared demo data
日期2026-09-21。科室：全科医学科、呼吸内科、神经内科。人员：周示例（管理员）、陈示例（医生）、林示例（患者）、赵示例（药事负责人）。
运营：今日挂号120，已完成96，完成率80%；处方80，高风险5，低库存3，近效期2批，AI建议12，待处理任务8。
过去7天门诊：100、108、112、98、125、136、120。预测必须明确标注为预测，不能宣称真实因果。
示例药品仅用于库存演示，不展示临床用药建议；药品A库存60盒，平均每日净消耗10盒，采购提前期7天、安全库存30盒，库存可支持6天，建议补货40盒（10×7＋30－60）。
建议SUG-DEMO-001「核查药品A补货需求」，任务TASK-DEMO-001，负责人赵示例，截止2026-09-22。
知识：医学文档「呼吸系统规范（示例）」v1.1→v1.2，待审核；管理文档「门诊排班操作流程（示例）」v2.0→v2.1，通过校验可自动发布。
AI成效：建议20，已采纳12、已驳回3、待决定5，采纳率80%（12/15）；任务12，已完成9，完成率75%。

## States and boundaries
AI生成中、失败重试、数据不足、空列表、只读权限使用不同状态。不要把这些互斥状态同时堆在主画面中。
医学知识审核前不生效；管理知识通过校验才自动发布；混合文档按医学知识处理。同步失败保留旧版。
AI助手查询并生成草案，用户确认后才创建任务或发布业务变更。
费用缺少供应商用量时显示「未统计」，节省工时没有基线时显示「待建立基线」。
所有页面页脚：「设计原型 · 数据均为虚构示例」。业务流程里不写API、数据库、Mock等开发说明。
