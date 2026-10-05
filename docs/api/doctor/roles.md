# 角色说明

> Extracted from doctor-api.md

## 角色说明

| roleId | 角色 | 页面范围 |
|---|---|---|
| `doctor` | 门诊医生 | 工作台、患者队列、问诊、病历、处方、检查/检验开单、门诊确认 |
| `exam` | 检查医生 | 检查申请处理、检查结果录入 |
| `lab` | 检验医生 | 检验申请处理、检验结果录入 |
| `pharmacy` | 药房管理员 | 发药、退药、库存、流水 |
| `student` | 实训学生 | 仅实训案例列表与作答（`/training`）。凭邀请码自助注册，网关只放行 `/api/training/**`（不含 teacher）和通知，见 [training.md](training.md) |

`doctor`、`exam`、`lab` 角色同时是实训教师，可进入"实训管理"（`/training-manage`），从一次挂号创建并发布分阶段病例。

---
