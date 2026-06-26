# 设备管理（EXT-ADEV）

> Extracted from admin-api.md



### EXT-ADEV1 GET /api/admin/devices/categories

- 用途：设备管理页面加载设备分类下拉和分类列表。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| enabled | boolean | 否 | 是否只查询启用分类 |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "categoryId": 1,
      "categoryName": "影像设备",
      "categoryCode": "IMG",
      "enabled": true,
      "deviceCount": 8,
      "remark": "CT、超声等"
    }
  ]
}
```

- 前端处理说明：
  - 用于分类表格和设备保存弹窗下拉。
  - 空数据展示“暂无设备分类”。

### EXT-ADEV2 POST /api/admin/devices/category/save

- 用途：新增或编辑设备分类。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "categoryId": 1,
  "categoryName": "影像设备",
  "categoryCode": "IMG",
  "enabled": true,
  "remark": "CT、超声等"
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
  "categoryId": 1,
  "categoryName": "影像设备",
  "categoryCode": "IMG",
  "enabled": true,
  "updatedAt": "2026-06-24T11:00:00"
}
```

- 前端处理说明：
  - 保存成功后关闭弹窗并刷新分类列表。
  - 分类编码重复时显示业务错误。

### EXT-ADEV3 POST /api/admin/devices/category/status

- 用途：启用或停用设备分类。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "categoryId": 1,
  "enabled": false,
  "remark": "暂不使用"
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
  "categoryId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T11:05:00"
}
```

- 前端处理说明：
  - 停用分类后新增设备不可选择该分类。

### EXT-ADEV4 GET /api/admin/devices

- 用途：设备管理页面查询设备列表。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| keyword | string | 否 | 设备编号、名称、型号关键词 |
| categoryId | number | 否 | 分类 ID |
| departmentId | number | 否 | 科室 ID |
| status | string | 否 | `ENABLED / STOPPED / MAINTENANCE / ABNORMAL` |
| page | number | 否 | 页码 |
| pageSize | number | 否 | 每页数量 |

- 响应字段 `data`：

```json
{
  "total": 1,
  "items": [
    {
      "deviceId": 1,
      "deviceCode": "CT-001",
      "deviceName": "胸部 CT",
      "categoryId": 1,
      "categoryName": "影像设备",
      "departmentId": 3,
      "departmentName": "影像科",
      "manufacturer": "示例厂家",
      "model": "CT-X100",
      "location": "门诊楼 3 层 CT 室",
      "status": "ENABLED",
      "purchaseDate": "2025-01-01",
      "lastMaintenanceAt": "2026-06-20T10:00:00",
      "usageCount": 128,
      "maintenanceCount": 3,
      "abnormalCount": 1
    }
  ]
}
```

- 前端处理说明：
  - 用于设备列表或编辑弹窗回显。
  - 404 时展示“设备不存在或已删除”。

### EXT-ADEV5 GET /api/admin/devices/{deviceId}

- 用途：设备详情页或编辑弹窗按设备 ID 查询完整设备信息。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| deviceId | number | 是 | 设备 ID |

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "deviceId": 1,
  "deviceCode": "CT-001",
  "deviceName": "胸部 CT",
  "categoryId": 1,
  "categoryName": "影像设备",
  "departmentId": 3,
  "departmentName": "影像科",
  "manufacturer": "示例厂家",
  "model": "CT-X100",
  "location": "门诊楼 3 层 CT 室",
  "status": "ENABLED",
  "purchaseDate": "2025-01-01",
  "lastMaintenanceAt": "2026-06-20T10:00:00",
  "usageCount": 128,
  "maintenanceCount": 3,
  "abnormalCount": 1,
  "remark": "常规检查设备",
  "createdAt": "2026-06-20T09:00:00",
  "updatedAt": "2026-06-24T11:10:00"
}
```

- 前端处理说明：
  - 用于设备详情页展示和编辑弹窗回填。
  - 404 时展示“设备不存在或已删除”。

### EXT-ADEV6 POST /api/admin/devices/save

- 用途：新增或编辑医疗设备。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "deviceId": 1,
  "deviceCode": "CT-001",
  "deviceName": "胸部 CT",
  "categoryId": 1,
  "departmentId": 3,
  "manufacturer": "示例厂家",
  "model": "CT-X100",
  "location": "门诊楼 3 层 CT 室",
  "status": "ENABLED",
  "purchaseDate": "2025-01-01",
  "remark": "常规检查设备"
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
  "deviceId": 1,
  "deviceCode": "CT-001",
  "deviceName": "胸部 CT",
  "categoryName": "影像设备",
  "departmentName": "影像科",
  "status": "ENABLED",
  "updatedAt": "2026-06-24T11:15:00"
}
```

- 前端处理说明：
  - 保存成功后刷新设备列表。
  - 设备编号重复时展示业务错误。

### EXT-ADEV7 POST /api/admin/devices/status

- 用途：变更设备启用、停用、维修、异常状态。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "deviceId": 1,
  "status": "MAINTENANCE",
  "remark": "例行维护"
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
  "deviceId": 1,
  "status": "MAINTENANCE",
  "updatedAt": "2026-06-24T11:20:00"
}
```

- 前端处理说明：
  - 维修或停用状态设备不可被检查申请自动分配。

### EXT-ADEV8 POST /api/admin/devices/maintenance/save

- 用途：登记设备维修、保养、异常处理记录。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "maintenanceId": 1,
  "deviceId": 1,
  "maintenanceType": "REPAIR",
  "description": "设备启动异常",
  "result": "更换电源模块后恢复",
  "operatorName": "设备管理员",
  "maintenanceTime": "2026-06-24T11:30:00",
  "nextMaintenanceDate": "2026-09-24",
  "remark": "已恢复使用"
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
  "maintenanceId": 1,
  "deviceId": 1,
  "deviceName": "胸部 CT",
  "maintenanceType": "REPAIR",
  "result": "更换电源模块后恢复",
  "maintenanceTime": "2026-06-24T11:30:00",
  "deviceStatus": "ENABLED"
}
```

- 前端处理说明：
  - 保存后刷新设备详情中的维护记录。

### EXT-ADEV9 GET /api/admin/devices/usage-records

- 用途：查询设备使用记录，支持追溯检查申请关联。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| deviceId | number | 否 | 设备 ID |
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| patientName | string | 否 | 患者姓名 |
| page | number | 否 | 页码 |
| pageSize | number | 否 | 每页数量 |

- 响应字段 `data`：

```json
{
  "total": 1,
  "items": [
    {
      "usageId": 1,
      "deviceId": 1,
      "deviceName": "胸部 CT",
      "examOrderId": 88,
      "examOrderNo": "EXO202606240001",
      "patientName": "王小明",
      "doctorName": "张医生",
      "usedAt": "2026-06-24T12:00:00",
      "resultStatus": "COMPLETED"
    }
  ]
}
```

- 前端处理说明：
  - 用于设备详情页和使用记录页。

### EXT-ADEV10 GET /api/admin/devices/statistics

- 用途：设备异常统计、使用率统计和维护统计。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| categoryId | number | 否 | 分类 ID |

- 响应字段 `data`：

```json
{
  "totalDevices": 20,
  "enabledDevices": 16,
  "maintenanceDevices": 2,
  "abnormalDevices": 2,
  "usageRate": 0.76,
  "maintenanceCount": 12,
  "abnormalCount": 3,
  "topDevices": [
    {
      "deviceId": 1,
      "deviceName": "胸部 CT",
      "usageCount": 128
    }
  ]
}
```

- 前端处理说明：
  - 用于设备管理首页统计卡片。

