# 统计概览（EXT-ASTAT）

> Extracted from admin-api.md



### EXT-ASTAT1 GET /api/admin/statistics/overview

- 用途：管理端首页概览统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

- 响应字段 `data`：

```json
{
  "visitCount": 120,
  "completedVisitCount": 96,
  "prescriptionCount": 80,
  "examOrderCount": 30,
  "labOrderCount": 45,
  "pharmacyDispenseCount": 70,
  "deviceUsageCount": 28,
  "highRiskCount": 5
}
```

- 前端处理说明：
  - 用于统计卡片。
  - 无数据时显示 0。

### EXT-ASTAT2 GET /api/admin/statistics/visits/trend

- 用途：查询门诊量趋势。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |
| granularity | string | 否 | `DAY / WEEK / MONTH` |

- 响应字段 `data`：

```json
{
  "unit": "人次",
  "labels": ["2026-06-20", "2026-06-21"],
  "series": [
    {
      "name": "挂号量",
      "data": [30, 42]
    },
    {
      "name": "完成门诊量",
      "data": [24, 36]
    }
  ]
}
```

- 前端处理说明：
  - 用折线图展示。
  - 无数据展示空图表。

### EXT-ASTAT3 GET /api/admin/statistics/departments

- 用途：按科室统计门诊、检查、处方等业务量。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "departmentId": 1,
      "departmentName": "呼吸内科",
      "visitCount": 50,
      "completedVisitCount": 42,
      "prescriptionCount": 35,
      "examOrderCount": 10,
      "labOrderCount": 18
    }
  ]
}
```

- 前端处理说明：
  - 用于科室统计表格和柱状图。

### EXT-ASTAT4 GET /api/admin/statistics/doctors

- 用途：医生接诊量、完成率、处方量排行。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "doctorId": 2,
      "doctorName": "张医生",
      "departmentName": "呼吸内科",
      "visitCount": 32,
      "completedVisitCount": 28,
      "completionRate": 0.875,
      "prescriptionCount": 22,
      "highRiskPrescriptionCount": 2
    }
  ]
}
```

- 前端处理说明：
  - 用于医生排行表。

### EXT-ASTAT5 GET /api/admin/statistics/prescriptions

- 用途：处方量、高风险处方、药品使用统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

- 响应字段 `data`：

```json
{
  "prescriptionCount": 80,
  "approvedCount": 70,
  "rejectedCount": 3,
  "highRiskCount": 5,
  "topDrugs": [
    {
      "drugId": 10,
      "drugName": "阿莫西林胶囊",
      "quantity": 120,
      "unit": "盒"
    }
  ]
}
```

- 前端处理说明：
  - 用于处方统计卡片和药品排行。

### EXT-ASTAT6 GET /api/admin/statistics/inspection

- 用途：检查/检验申请、完成率、异常率统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

- 响应字段 `data`：

```json
{
  "examOrderCount": 30,
  "examCompletedCount": 24,
  "labOrderCount": 45,
  "labCompletedCount": 38,
  "abnormalResultCount": 8,
  "completionRate": 0.8267
}
```

- 前端处理说明：
  - 用于检查检验统计卡片。

### EXT-ASTAT7 GET /api/admin/statistics/pharmacy

- 用途：药房发药、退药、库存预警统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

- 响应字段 `data`：

```json
{
  "dispenseCount": 70,
  "returnCount": 4,
  "inventoryWarningCount": 6,
  "nearExpireBatchCount": 3,
  "expiredBatchCount": 1
}
```

- 前端处理说明：
  - 库存预警字段可跳转药品库存页面。

### EXT-ASTAT8 GET /api/admin/statistics/devices

- 用途：设备使用率、异常率、维护次数统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

- 响应字段 `data`：

```json
{
  "totalDevices": 20,
  "usageCount": 128,
  "maintenanceCount": 12,
  "abnormalCount": 3,
  "usageRate": 0.76
}
```

- 前端处理说明：
  - 与设备管理统计卡片共用。

