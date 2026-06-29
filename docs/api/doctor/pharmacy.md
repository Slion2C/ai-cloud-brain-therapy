# 药房管理员

> Extracted from doctor-api.md

## 药房管理员接口（roleId=pharmacy）

### GET /api/pharmacy/dispense/list

- **用途**：药房待发药处方查询。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **Query 参数**：`outpatientNo`（可选）、`prescriptionNo`（可选）、`patientName`（可选）
- **响应字段 `data`**：

```json
[
  {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "patientName": "王小明",
    "diagnosis": "胸闷待查",
    "doctorName": "张明远",
    "status": "PENDING_DISPENSE",
    "items": [
      {
        "drugName": "阿司匹林肠溶片",
        "specification": "100mg*30片",
        "quantity": "1",
        "stockEnough": true
      }
    ]
  }
]
```

### POST /api/pharmacy/dispense/confirm

- **用途**：确认整张处方发药。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **请求字段**：

```json
{
  "prescriptionId": 1,
  "reason": "确认整张处方发药"
}
```

- **响应字段 `data`**：

```json
{
  "prescriptionId": 1,
  "status": "DISPENSED",
  "statusText": "已发药"
}
```

### GET /api/pharmacy/return/list

- **用途**：药房可退药处方查询。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **Query 参数**：`outpatientNo`（可选）、`prescriptionNo`（可选）、`patientName`（可选）
- **响应字段 `data`**：

```json
[
  {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "patientName": "王小明",
    "status": "DISPENSED",
    "items": []
  }
]
```

### POST /api/pharmacy/return/confirm

- **用途**：确认整张处方退药。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **请求字段**：

```json
{
  "prescriptionId": 1,
  "reason": "患者申请退药"
}
```

- **响应字段 `data`**：

```json
{
  "prescriptionId": 1,
  "status": "RETURNED",
  "statusText": "已退药"
}
```

### GET /api/pharmacy/inventory/list

- **用途**：药房库存列表。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **响应字段 `data`**：

```json
[
  {
    "inventoryId": 1,
    "drugName": "阿司匹林肠溶片",
    "specification": "100mg*30片",
    "stockQuantity": 100,
    "warningThreshold": 10,
    "enabled": true,
    "warning": false
  }
]
```

### PUT /api/pharmacy/inventory/update

- **用途**：药房库存手工调整。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **请求字段**：

```json
{
  "inventoryId": 1,
  "stockQuantity": 100,
  "warningThreshold": 10,
  "remark": "手工调整库存"
}
```

- **响应字段 `data`**：

```json
{
  "inventoryId": 1,
  "drugName": "阿司匹林肠溶片",
  "stockQuantity": 100,
  "warningThreshold": 10,
  "enabled": true
}
```

### GET /api/pharmacy/transaction/list

- **用途**：药房交易流水。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **Query 参数**：`transactionType`（可选，DISPENSE / RETURN / ADJUST）
- **响应字段 `data`**：

```json
[
  {
    "transactionId": 1,
    "transactionType": "DISPENSE",
    "prescriptionId": 1,
    "patientName": "王小明",
    "drugName": "阿司匹林肠溶片",
    "specification": "100mg*30片",
    "quantity": 1,
    "beforeStock": 100,
    "afterStock": 99,
    "operatorName": "药房管理员",
    "createdAt": "2026-06-23 12:00"
  }
]
```

---
