---
target: 选择医生页面
total_score: 17
p0_count: 0
p1_count: 0
timestamp: 2026-06-16T11-07-00Z
slug: src-views-registration-selectdoctorview-vue
---
## Critique: SelectDoctorView.vue

### Design Health Score: 17/40 (Poor)

| # | Heuristic | Score | Key Issue |
|---|-----------|-------|-----------|
| 1 | Visibility of System Status | 2 | 有文字说明但无导航上下文 |
| 2 | Match System / Real World | 2 | 清楚但用户不知如何到此 |
| 3 | User Control and Freedom | 2 | 仅一个出口，无返回/首页 |
| 4 | Consistency and Standards | 1 | inline style，无 section/container/v-animate |
| 5 | Error Prevention | 3 | 简单到不易出错 |
| 6 | Recognition Rather Than Recall | 2 | 用户可能不记得“挂号流程”指什么 |
| 7 | Flexibility and Efficiency | 1 | 唯一路径 |
| 8 | Aesthetic and Minimalist Design | 1 | 空页面+一行文字+链接，无设计 |
| 9 | Error Recovery | 2 | 有前进方向但无解释 |
| 10 | Help and Documentation | 1 | 无帮助 |
| **Total** | | **17/40** | **Poor** |

### Verdict

废弃页面。医生选择功能已整合进 RegistrationView，此路由/文件再无必要。

### Action

已删除文件 + 改为 redirect → /registration
