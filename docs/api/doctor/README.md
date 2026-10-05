# Doctor API — Endpoint Reference

> All endpoints registered in `mockHandlers.ts`. Method, path, and brief description.

## 通用接口

| Method | Path | Description |
|--------|------|-------------|
| POST | `/api/doctor/login` | 医生登录，返回 token 和医生信息 |
| GET | `/api/doctor/workbench?roleId=` | 获取医生工作台数据（待处理统计、最近患者） |
| GET | `/api/doctor/today-statistics` | 今日统计数据（待处理、进行中、已完成数量） |
| GET | `/api/doctor/my-schedule` | 获取当前医生今日排班（时段、号源等信息） |

## 门诊医生

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/registration/doctor/list` | 获取分诊队列列表 |
| GET | `/api/registration/doctor/detail/:registrationId` | 获取患者详情（含分诊信息、就诊记录、处方） |
| POST | `/api/consultation/save` | 保存问诊记录 |
| POST | `/api/medical-record/generate` | AI 生成病历 |
| POST | `/api/medical-record/save` | 保存病历 |
| GET | `/api/medical-record/doctor/list?patientId=` | 获取患者病历列表 |
| GET | `/api/medical-record/doctor/detail/:recordId` | 获取病历详情 |
| POST | `/api/prescription/check` | AI 处方审核 |
| POST | `/api/prescription/create` | 创建处方 |
| GET | `/api/prescription/doctor/detail/:prescriptionId` | 获取处方详情 |
| GET | `/api/prescription/doctor/by-registration/:registrationId` | 按挂号 ID 查询已有处方 |
| GET | `/api/pharmacy/inventory/list` | 获取药品库存列表（医生可访问） |
| GET | `/api/exam-item/list` | 获取检查项目列表 |
| GET | `/api/lab-item/list` | 获取检验项目列表 |
| POST | `/api/exam-order/create` | 创建检查申请 |
| POST | `/api/lab-order/create` | 创建检验申请 |
| GET | `/api/exam-order/doctor/list` | 门诊医生查看检查单列表 |
| GET | `/api/lab-order/doctor/list` | 门诊医生查看检验单列表 |
| GET | `/api/exam-order/doctor/result-list` | 门诊医生查看检查结果列表 |
| GET | `/api/lab-order/doctor/result-list` | 门诊医生查看检验结果列表 |
| POST | `/api/registration/doctor/complete` | 完成门诊就诊 |
| POST | `/api/ai/function-call` | AI 工具调用（分诊建议等） |

## 检查医生

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/exam-order/exam-doctor/list?status=&keyword=` | 检查医生查看待处理检查单 |
| GET | `/api/exam-order/exam-doctor/detail/:orderId` | 检查医生查看检查单详情 |
| POST | `/api/exam-order/exam-doctor/start` | 开始检查 |
| POST | `/api/exam-order/exam-doctor/ai-interpret` | AI 影像辅助解读 |
| POST | `/api/exam-order/exam-doctor/complete` | 完成检查并录入结果 |

## 检验医生

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/lab-order/lab-doctor/list?status=&keyword=` | 检验医生查看待处理检验单 |
| GET | `/api/lab-order/lab-doctor/detail/:orderId` | 检验医生查看检验单详情 |
| POST | `/api/lab-order/lab-doctor/start` | 开始检验 |
| POST | `/api/lab-order/lab-doctor/ai-interpret` | AI 检验结果解读 |
| POST | `/api/lab-order/lab-doctor/complete` | 完成检验并录入结果 |

## 药房管理员

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/pharmacy/dispense/list?outpatientNo=&prescriptionNo=&patientName=` | 查询待发药处方列表 |
| POST | `/api/pharmacy/dispense/confirm` | 确认发药 |
| GET | `/api/pharmacy/return/list?outpatientNo=&prescriptionNo=&patientName=` | 查询可退药处方列表 |
| POST | `/api/pharmacy/return/confirm` | 确认退药 |
| GET | `/api/pharmacy/inventory/list` | 获取药品库存列表 |
| PUT | `/api/pharmacy/inventory/update` | 更新药品库存 |
| GET | `/api/pharmacy/transaction/list?transactionType=` | 获取交易记录列表 |

## 通知

| Method | Path | Description |
|--------|------|-------------|
| GET | `/api/notifications` | 获取通知列表（含未读计数） |
| POST | `/api/notifications/:id/read` | 标记通知为已读 |

---

See domain-specific files for detailed request/response structures:
- [roles.md](roles.md) — 角色说明
- [common.md](common.md) — 通用接口
- [outpatient.md](outpatient.md) — 门诊医生
- [exam.md](exam.md) — 检查医生
- [lab.md](lab.md) — 检验医生
- [pharmacy.md](pharmacy.md) — 药房管理员
- [training.md](training.md) — 实训模式（学生注册、作答、教师管理）
- [page-map.md](page-map.md) — 页面与接口对应关系
