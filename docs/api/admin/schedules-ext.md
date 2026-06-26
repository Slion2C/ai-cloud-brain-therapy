# 排班管理增强（EXT-ASCH）

> Extracted from admin-api.md



### EXT-ASCH1 GET /api/admin/schedules

- 用途：管理端排班管理页面查询医生大排班和 30 分钟小号源段。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| doctorId | number | 否 | 医生 ID，不传则查询全部医生排班 |
| dateFrom | string | 否 | 开始日期，格式 `yyyy-MM-dd` |
| dateTo | string | 否 | 结束日期，格式 `yyyy-MM-dd` |

- 响应字段 `data`：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 2,
    "doctorName": "张医生",
    "departmentId": null,
    "departmentName": "呼吸内科",
    "scheduleDate": "2026-06-24",
    "timeSlot": "08:00-12:00",
    "shiftType": "AM",
    "startTime": "08:00:00",
    "endTime": "12:00:00",
    "totalQuota": 30,
    "leftQuota": 28,
    "maxVisitCount": 30,
    "leftVisitCount": 28,
    "status": "OPEN",
    "enabled": true,
    "slots": [
      {
        "slotId": 101,
        "timeSlot": "08:00:00-08:30:00",
        "slotStartTime": "08:00:00",
        "slotEndTime": "08:30:00",
        "maxVisitCount": 4,
        "leftVisitCount": 3,
        "enabled": true
      }
    ],
    "updatedAt": null
  }
]
```

- 前端处理说明：
  - 排班列表按 `scheduleDate`、`startTime` 展示。
  - `enabled=false` 或 `status=STOPPED` 显示停用状态。
  - `leftVisitCount=0` 或 `status=FULL` 显示已满，不允许患者端继续预约。

### EXT-ASCH2 POST /api/admin/schedule/save

- 用途：管理端新增或编辑医生某天上午/下午大排班，并可维护该排班下的 30 分钟小号源段。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：

```json
{
  "scheduleId": null,
  "doctorId": 2,
  "scheduleDate": "2026-06-24",
  "timeSlot": "08:00-12:00",
  "shiftType": "AM",
  "startTime": "08:00:00",
  "endTime": "12:00:00",
  "totalQuota": 30,
  "leftQuota": 30,
  "maxVisitCount": 30,
  "leftVisitCount": 30,
  "enabled": true,
  "slots": [
    {
      "slotId": null,
      "slotStartTime": "08:00:00",
      "slotEndTime": "08:30:00",
      "maxVisitCount": 4,
      "leftVisitCount": 4,
      "enabled": true
    },
    {
      "slotId": null,
      "slotStartTime": "08:30:00",
      "slotEndTime": "09:00:00",
      "maxVisitCount": 4,
      "leftVisitCount": 4,
      "enabled": true
    }
  ]
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "scheduleId": 1,
  "doctorId": 2,
  "doctorName": "张医生",
  "departmentId": null,
  "departmentName": "呼吸内科",
  "scheduleDate": "2026-06-24",
  "timeSlot": "08:00-12:00",
  "shiftType": "AM",
  "startTime": "08:00:00",
  "endTime": "12:00:00",
  "totalQuota": 30,
  "leftQuota": 30,
  "maxVisitCount": 30,
  "leftVisitCount": 30,
  "status": "OPEN",
  "enabled": true,
  "slots": [
    {
      "slotId": 101,
      "timeSlot": "08:00:00-08:30:00",
      "slotStartTime": "08:00:00",
      "slotEndTime": "08:30:00",
      "maxVisitCount": 4,
      "leftVisitCount": 4,
      "enabled": true
    }
  ],
  "updatedAt": null
}
```

- 前端处理说明：
  - 新增时 `scheduleId` 传 `null`，编辑时传已有 `scheduleId`。
  - `shiftType` 只支持 `AM / PM`；如果不传，后端会根据 `startTime` 推断。
  - 不传 `slots` 时，后端会按 30 分钟自动生成小号源段。
  - `slots.maxVisitCount` 总和不能超过大排班 `maxVisitCount`，否则后端返回业务错误。
  - 同一医生、同一天、同一 `shiftType` 重复新增时，后端返回 `400`，提示排班已存在。

### EXT-ASCH3 POST /api/admin/schedule/status

- 用途：管理端启用或停用某个大排班；停用大排班时，其下小号源段同步停用。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：

```json
{
  "scheduleId": 1,
  "enabled": false
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "scheduleId": 1,
  "doctorId": 2,
  "doctorName": "张医生",
  "departmentId": null,
  "departmentName": "呼吸内科",
  "scheduleDate": "2026-06-24",
  "timeSlot": "08:00-12:00",
  "shiftType": "AM",
  "startTime": "08:00:00",
  "endTime": "12:00:00",
  "totalQuota": 30,
  "leftQuota": 28,
  "maxVisitCount": 30,
  "leftVisitCount": 28,
  "status": "OPEN",
  "enabled": false,
  "slots": [
    {
      "slotId": 101,
      "timeSlot": "08:00:00-08:30:00",
      "slotStartTime": "08:00:00",
      "slotEndTime": "08:30:00",
      "maxVisitCount": 4,
      "leftVisitCount": 3,
      "enabled": false
    }
  ],
  "updatedAt": null
}
```

- 前端处理说明：
  - 停用成功后刷新排班列表。
  - 停用排班不删除历史挂号记录。
  - 已被患者占用的号源不应在前端直接清零，数量以接口返回为准。

### EXT-ASCH4 POST /api/admin/schedule/ai-generate

- 用途：管理端按医生、起始日期和天数批量生成排班。当前真实实现为规则生成，不依赖真实 AI 模型。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：

```json
{
  "doctorId": 2,
  "startDate": "2026-06-24",
  "days": 7,
  "totalQuota": 30,
  "timeSlots": ["08:00-12:00", "14:00-17:00"]
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 2,
    "doctorName": "张医生",
    "departmentId": null,
    "departmentName": "呼吸内科",
    "scheduleDate": "2026-06-24",
    "timeSlot": "08:00-12:00",
    "shiftType": "AM",
    "startTime": "08:00:00",
    "endTime": "12:00:00",
    "totalQuota": 30,
    "leftQuota": 30,
    "maxVisitCount": 30,
    "leftVisitCount": 30,
    "status": "OPEN",
    "enabled": true,
    "slots": [
      {
        "slotId": 101,
        "timeSlot": "08:00:00-08:30:00",
        "slotStartTime": "08:00:00",
        "slotEndTime": "08:30:00",
        "maxVisitCount": 4,
        "leftVisitCount": 4,
        "enabled": true
      }
    ],
    "updatedAt": null
  }
]
```

- 前端处理说明：
  - `days` 支持 1 到 31。
  - 不传 `timeSlots` 时默认生成 `08:00-12:00` 和 `14:00-17:00`。
  - 已存在的同医生、同日期、同班次排班不会重复创建。

