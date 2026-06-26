# 统计图表（EXT-ACHART）

> Extracted from admin-api.md



### EXT-ACHART1 GET /api/admin/statistics/charts/visit-trend

- 用途：门诊量趋势折线图。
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
  "title": "门诊量趋势",
  "chartType": "LINE",
  "unit": "人次",
  "labels": ["2026-06-20", "2026-06-21"],
  "series": [
    {
      "name": "挂号量",
      "data": [30, 42]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

### EXT-ACHART2 GET /api/admin/statistics/charts/department-distribution

- 用途：科室业务分布饼图或柱状图。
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
  "title": "科室分布",
  "chartType": "PIE",
  "unit": "人次",
  "labels": ["呼吸内科", "心内科"],
  "series": [
    {
      "name": "挂号量",
      "data": [50, 40]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

### EXT-ACHART3 GET /api/admin/statistics/charts/doctor-ranking

- 用途：医生接诊量排行图。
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
| limit | number | 否 | 前 N 名，默认 10 |

- 响应字段 `data`：

```json
{
  "title": "医生接诊排行",
  "chartType": "BAR",
  "unit": "人次",
  "labels": ["张医生", "李医生"],
  "series": [
    {
      "name": "接诊量",
      "data": [32, 28]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

### EXT-ACHART4 GET /api/admin/statistics/charts/prescription-risk

- 用途：处方风险分布图。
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
  "title": "处方风险分布",
  "chartType": "PIE",
  "unit": "张",
  "labels": ["低风险", "中风险", "高风险"],
  "series": [
    {
      "name": "处方数量",
      "data": [60, 15, 5]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

### EXT-ACHART5 GET /api/admin/statistics/charts/device-usage

- 用途：设备使用量图表。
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
| categoryId | number | 否 | 设备分类 ID |

- 响应字段 `data`：

```json
{
  "title": "设备使用量",
  "chartType": "BAR",
  "unit": "次",
  "labels": ["胸部 CT", "彩超"],
  "series": [
    {
      "name": "使用次数",
      "data": [128, 96]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

