# 实训教学（管理端监督）

> 管理端只监督，不出题。案例内容、答案键和作答细节只在医生工作站可见，本组接口不返回这些内容。

- **Token**：`adminToken`
- **权限点**：`admin:training:read`（GET）、`admin:training:manage`（所有方法），两者都覆盖 `regex:/api/admin/training(/.*)?`（V50）
- **角色**：`SUPER_ADMIN` 拥有全部权限；`TEACHING_ADMIN`（教学管理员）拥有 read、manage 和 `admin:overview:read`；`AUDIT_ADMIN` 只有 read
- **审计**：下线、邀请码新建/修改、学生启停和导出都会写入 `admin_operation_audit`，其中 `module = training`

## GET /api/admin/training/overview

教学总览的计数。

```json
{
  "casesByStatus": { "DRAFT": 2, "PUBLISHED": 3, "RETIRED": 1 },
  "casesByType": { "EXAM_FINDINGS": 4, "STAGED": 2 },
  "draftsAwaitingPrivacy": 1,
  "students": 3, "enabledStudents": 2,
  "attemptsStarted": 3, "attemptsSubmitted": 2, "submittedLast7Days": 2,
  "activeInvites": 1
}
```

| 字段 | 说明 |
|---|---|
| `draftsAwaitingPrivacy` | 还没有完成隐私确认的草稿数量 |
| `activeInvites` | 处于启用状态、未过期且名额未满的邀请码数量 |

## GET /api/admin/training/cases

返回案例元数据列表，按更新时间倒序，不包含题目内容和答案键。

字段如下：`id`、`caseCode`、`title`、`caseType`（`EXAM_FINDINGS` / `STAGED`）、`category`、`provenanceType`（`FICTIONAL` / `PUBLIC_DATASET` / `AUTHORIZED_DEIDENTIFIED`）、`status`（`DRAFT` / `PUBLISHED` / `RETIRED`）、`createdBy`、`createdByName`、`publishedAt`、`privacyConfirmedBy`、`privacyConfirmedByName`、`privacyConfirmedAt`、`startedCount`、`submittedCount`、`updatedAt`。

## POST /api/admin/training/cases/{caseId}/retire

把已发布的案例下线（改为 `RETIRED`）。下线后学生不能再开始这个案例，已有的作答记录会保留。

- **请求**：`{ "reason": "答案键有误" }`，`reason` 必填，长度 1–500 字
- **错误**：
  - 400 `请填写下线原因（最多 500 字）`
  - 400 `只有已发布的案例可以下线`
- **响应**：下线后的案例摘要

## GET /api/admin/training/invites

返回全部场次，包括带教医生创建的和管理端创建的。列表中 `code` 恒为 `null`。`creatorType` 为 `DOCTOR` 或 `ADMIN`。

## POST /api/admin/training/invites

- **请求**：`{ "label": "2026 秋季影像实训", "maxUses": 40, "expiresAt": "2026-10-31T23:59:00" }`
  - `maxUses` 取值 1–500
  - `expiresAt` 必须晚于当前时间
- **响应**：新建的场次，其中 `code` 是明文邀请码。明文只在这次响应中出现，库里只保存哈希。`creatorType` 为 `ADMIN`，`createdBy` 记录的是 admin_account 的 id。
- **学生注册链接**：管理端拿到本次响应中的 `code` 后，生成当前医生工作站地址 `/doctor/student-register?invite={encodeURIComponent(code)}`，再通过受控渠道发给本场学生。学生打开链接后注册页会自动填入邀请码，但不会自动注册或登录；学生仍需设置匿名登录账号和密码。邀请码仍由服务端在提交注册时校验，停用、过期或名额用尽时链接不可用。关闭创建提示后不能从列表接口再次取得明文邀请码。

## PUT /api/admin/training/invites/{inviteId}

- **请求**：`{ "label"?, "maxUses"?, "expiresAt"?, "enabled"? }`，字段都可选
- **校验**：`maxUses` 不能小于已用数，也不能超过 500
- **用途**：用于停用、启用、延期或扩容。响应中 `code` 为 `null`。

## GET /api/admin/training/export.csv

导出研究数据，返回 `text/csv;charset=UTF-8`（带 BOM），内容与医生工作站的导出一致。导出中只有学生学习昵称或用户名，不含真实身份。

## GET /api/admin/training/students

实训学生账号列表。数据来自 `doctor_account` 中 `role_id = student` 的记录。

```json
[{ "doctorAccountId": 11, "username": "team-blue", "enabled": true, "createdAt": "2026-09-28T09:59:14",
   "trainingInviteId": 1, "inviteLabel": "本地演示", "startedCount": 2, "submittedCount": 1 }]
```

## POST /api/admin/training/students/{doctorAccountId}/status

- **请求**：`{ "enabled": false }`
- **校验**：目标账号必须是学生，否则返回 404 `学生账号不存在`，这样教学管理员不能通过这个接口启停医生账号。
- **效果**：学生被禁用后，登录会返回 403。
