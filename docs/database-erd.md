# CloudBrain 数据库 ER 关系图

> 基于 `database.txt` 表结构逆向生成，并结合当前 Flyway 迁移脚本更新，共 39 张当前业务表，涵盖 10 个业务域。
> 生成日期：2026-06-23；更新日期：2026-06-27
> 本次保留原有 ER 图内容，在原业务分类中补入医生排班 Slot、药房批次库存、医疗设备管理等新增数据库结构。

---

```mermaid
erDiagram
    %% ========================
    %% 1. 科室与医生（组织架构）
    %% ========================
    department {
        bigint id PK
        varchar name UK
        varchar description
        bit enabled
        datetime created_at
    }
    doctor {
        bigint id PK
        varchar name
        varchar title
        varchar specialty
        bigint department_id FK
        bit enabled
        datetime created_at
    }
    doctor_account {
        bigint id PK
        varchar username UK
        varchar name
        varchar password_hash
        varchar role_id
        varchar role_name
        varchar title
        varchar department_name
        bigint linked_doctor_id FK
        bit enabled
        datetime created_at
        datetime updated_at
    }
    doctor_schedule {
        bigint id PK
        bigint doctor_id FK
        date schedule_date
        varchar time_slot
        varchar shift_type
        time start_time
        time end_time
        int total_quota
        int left_quota
        int max_visit_count
        int left_visit_count
        varchar status
        tinyint enabled
        datetime created_at
        datetime updated_at
    }
    doctor_schedule_slot {
        bigint id PK
        bigint schedule_id FK
        bigint doctor_id FK
        time slot_start_time
        time slot_end_time
        int max_visit_count
        int left_visit_count
        tinyint enabled
        datetime created_at
        datetime updated_at
    }
    admin_account {
        bigint id PK
        varchar username UK
        varchar name
        varchar password_hash
        varchar phone
        varchar role_name
        varchar role_id
        bit enabled
        datetime created_at
        datetime updated_at
    }

    %% ========================
    %% 2. 患者
    %% ========================
    patient {
        bigint id PK
        varchar username UK
        varchar name
        varchar password_hash
        varchar phone
        varchar gender
        int age
        varchar past_history
        varchar allergy_history
        varchar current_medication
        bit enabled
        datetime created_at
    }
    patient_health_trend {
        bigint id PK
        bigint patient_id FK
        date record_date
        varchar blood_pressure
        int heart_rate
        decimal blood_glucose
        decimal weight
        varchar summary
        datetime created_at
    }

    %% ========================
    %% 3. 挂号
    %% ========================
    registration {
        bigint id PK
        varchar registration_no UK
        varchar queue_no
        varchar status
        varchar time_slot
        date visit_date
        decimal fee_amount
        varchar payment_method
        varchar payment_status
        varchar symptom_description
        int estimated_wait_minutes
        int queue_ahead_count
        varchar floor
        varchar room
        bigint department_id FK
        bigint doctor_id FK
        bigint patient_id FK
        bigint schedule_id FK
        bigint slot_id FK
        datetime estimated_start_time
        datetime created_at
    }

    %% ========================
    %% 4. 问诊与病历（核心医疗）
    %% ========================
    consultation_record {
        bigint id PK
        bigint registration_id FK
        bigint patient_id FK
        bigint doctor_id FK
        bigint department_id FK
        varchar status
        varchar chief_complaint
        varchar present_illness
        varchar past_history
        varchar physical_exam
        varchar initial_diagnosis
        varchar note
        datetime created_at
    }
    medical_record {
        bigint id PK
        bigint registration_id FK
        bigint patient_id FK
        bigint doctor_id FK
        bigint department_id FK
        varchar chief_complaint
        varchar present_illness
        varchar past_history
        varchar physical_exam
        varchar diagnosis
        varchar treatment_advice
        bit ai_generated
        bit doctor_confirmed
        datetime visit_time
        datetime created_at
    }

    %% ========================
    %% 5. 检查 & 检验
    %% ========================
    exam_item {
        bigint id PK
        varchar name UK
        varchar category
        varchar body_part
        varchar description
        decimal price
        bit enabled
        datetime created_at
    }
    exam_order {
        bigint id PK
        varchar order_no UK
        varchar status
        varchar clinical_diagnosis
        varchar purpose
        varchar remark
        bigint department_id FK
        bigint doctor_id FK
        bigint patient_id FK
        bigint exam_item_id FK
        bigint registration_id FK
        datetime created_at
    }
    exam_result {
        bigint id PK
        varchar exam_no
        varchar exam_type
        varchar exam_item
        varchar abnormal_flags
        varchar summary
        varchar source
        varchar ai_interpretation
        varchar doctor_interpretation
        bigint patient_id FK
        bigint doctor_id FK
        bigint department_id FK
        bigint registration_id FK
        datetime exam_time
    }
    lab_item {
        bigint id PK
        varchar name UK
        varchar category
        varchar description
        varchar sample_type
        decimal price
        bit enabled
        datetime created_at
    }
    lab_order {
        bigint id PK
        varchar order_no UK
        varchar status
        varchar clinical_diagnosis
        varchar purpose
        varchar remark
        bigint department_id FK
        bigint doctor_id FK
        bigint patient_id FK
        bigint lab_item_id FK
        bigint registration_id FK
        datetime created_at
    }
    lab_result {
        bigint id PK
        varchar lab_no
        varchar lab_item_name
        varchar sample_type
        varchar abnormal_flags
        varchar result_summary
        varchar source
        varchar ai_interpretation
        varchar doctor_interpretation
        bigint patient_id FK
        bigint doctor_id FK
        bigint department_id FK
        bigint lab_order_id FK
        bigint registration_id FK
        datetime lab_time
    }
    medical_device_category {
        bigint id PK
        varchar category_code UK
        varchar category_name UK
        bit enabled
        varchar remark
        datetime created_at
        datetime updated_at
    }
    medical_device {
        bigint id PK
        varchar device_code UK
        varchar device_name
        bigint category_id FK
        bigint department_id FK
        varchar department_name
        varchar manufacturer
        varchar model
        varchar location
        varchar status
        date purchase_date
        varchar remark
        datetime created_at
        datetime updated_at
    }
    medical_device_maintenance {
        bigint id PK
        bigint device_id FK
        varchar maintenance_type
        varchar description
        varchar result
        varchar operator_name
        datetime maintenance_time
        date next_maintenance_date
        varchar remark
        datetime created_at
    }
    medical_device_usage_record {
        bigint id PK
        bigint device_id FK
        bigint exam_order_id
        varchar exam_order_no
        varchar patient_name
        varchar doctor_name
        datetime used_at
        varchar result_status
        datetime created_at
    }

    %% ========================
    %% 6. 处方 & 药房
    %% ========================
    prescription {
        bigint id PK
        varchar prescription_no
        varchar diagnosis
        varchar status
        varchar review_result
        varchar review_risk_level
        varchar review_suggestion
        bigint department_id FK
        bigint doctor_id FK
        bigint patient_id FK
        bigint registration_id FK
        datetime created_at
    }
    prescription_item {
        bigint id PK
        bigint prescription_id FK
        varchar drug_name
        varchar specification
        varchar dosage
        varchar frequency
        varchar usage_method
        varchar quantity
        varchar notes
    }
    pharmacy_inventory {
        bigint id PK
        varchar drug_name
        varchar specification
        int stock_quantity
        int warning_threshold
        bit enabled
        datetime created_at
    }
    pharmacy_inventory_batch {
        bigint id PK
        bigint inventory_id FK
        varchar batch_no
        varchar manufacturer
        date production_date
        date expire_date
        varchar package_unit
        varchar min_unit
        int conversion_rate
        int package_quantity
        int min_unit_quantity
        int locked_min_unit_quantity
        bit enabled
        varchar location
        datetime created_at
        datetime updated_at
    }
    pharmacy_transaction {
        bigint id PK
        varchar transaction_type
        varchar drug_name
        varchar specification
        int quantity
        int before_stock
        int after_stock
        bigint batch_id FK
        varchar batch_no
        varchar manufacturer
        date expire_date
        varchar package_unit
        varchar min_unit
        int conversion_rate
        int min_unit_quantity
        varchar remark
        bigint operator_account_id FK
        bigint patient_id FK
        bigint prescription_id FK
        datetime created_at
    }

    %% ========================
    %% 7. 智能分诊（AI Triage）
    %% ========================
    triage_session {
        bigint id PK
        varchar session_id UK
        varchar status
        bigint patient_id FK
        datetime started_at
        datetime created_at
    }
    triage_message {
        bigint id PK
        bigint session_id FK
        bigint patient_id FK
        varchar role
        varchar content
        varchar question_key
        datetime created_at
    }
    triage_result {
        bigint id PK
        bigint session_id FK
        bigint patient_id FK
        bigint recommended_department_id FK
        bigint recommended_doctor_id FK
        varchar symptom_description
        varchar duration
        int pain_level
        bit fever
        varchar gender
        int age
        varchar past_history
        varchar allergy_history
        varchar current_medication
        varchar risk_level
        varchar reason
        varchar suggestions_json
        varchar status
        bit mock_used
        bit model_used
        bit rag_used
        datetime created_at
    }

    %% ========================
    %% 8. AI / RAG 知识库
    %% ========================
    ai_provider_config {
        bigint id PK
        varchar config_type UK
        varchar base_url
        varchar api_key
        varchar model
        int timeout_seconds
        int top_k
        tinyint sync_on_startup
        varchar collection_name
        varchar enabled
        datetime created_at
    }
    ai_prompt_template {
        bigint id PK
        varchar scene UK
        varchar name
        varchar version
        tinytext template_content
        bit enabled
        datetime created_at
    }
    ai_call_log {
        bigint id PK
        varchar scene
        varchar model
        longtext request_summary
        longtext response_summary
        bigint duration_millis
        varchar error_message
        bit mock_used
        bit model_used
        bit rag_used
        datetime created_at
    }
    rag_document {
        bigint id PK
        varchar title UK
        varchar doc_type
        varchar source
        varchar version
        varchar original_filename
        bigint file_size
        varchar scene
        varchar status
        int chunk_count
        varchar vector_status
        bit enabled
        datetime created_at
    }
    rag_chunk {
        bigint id PK
        bigint document_id FK
        int chunk_index
        int start_offset
        int end_offset
        tinytext content
        varchar keywords
        varchar scene
        varchar vector_id
        tinyint vector_synced
        bit enabled
        datetime created_at
    }
    rag_knowledge {
        bigint id PK
        varchar title
        varchar content
        varchar scene
        varchar primary_keyword
        varchar department_name
        varchar synonyms_json
        varchar risk_level
        int priority
        varchar vector_id
        tinyint vector_synced
        tinyint enabled
        datetime created_at
    }

    %% ========================
    %% 9. 临床规则引擎
    %% ========================
    clinical_indicator_rule {
        bigint id PK
        varchar result_type
        varchar item_name
        varchar indicator_name
        varchar normal_range
        varchar abnormal_keywords
        varchar risk_level
        text explanation
        text suggestion
        tinyint enabled
        datetime created_at
    }
    disease_rule {
        bigint id PK
        varchar disease_name UK
        varchar aliases
        varchar department_name
        varchar symptom_keywords
        varchar risk_level
        text diet_advice
        text lifestyle_advice
        text exercise_advice
        text medication_notes
        text follow_up_reminder
        tinyint enabled
        datetime created_at
    }

    %% ========================
    %% 10. 通知系统
    %% ========================
    notification_template {
        bigint id PK
        varchar message_type
        varchar receiver_type
        varchar scene_name
        varchar title_template
        text content_template
        bit template_enabled
        bit websocket_enabled
        bit sse_enabled
        varchar remark
        datetime created_at
    }
    notification_message {
        bigint id PK
        varchar event_id UK
        varchar title
        longtext content
        varchar message_type
        varchar receiver_type
        bigint receiver_id
        varchar status
        varchar delivery_status
        int retry_count
        datetime read_at
        datetime delivered_at
        datetime acked_at
        varchar last_error
        datetime created_at
    }

    %% ========================================================================
    %% 关系定义
    %% ========================================================================

    %% --- 科室 -> 医生 ---
    department ||--o{ doctor : "拥有"
    department ||--o{ registration : "受理挂号"
    department ||--o{ consultation_record : "关联"
    department ||--o{ exam_order : "关联"
    department ||--o{ lab_order : "关联"
    department ||--o{ medical_record : "关联"
    department ||--o{ prescription : "关联"
    department ||--o{ triage_result : "推荐科室"
    department ||--o{ medical_device : "管理设备"

    %% --- 医生 ---
    doctor ||--o{ doctor_account : "关联账号"
    doctor ||--o{ doctor_schedule : "排班"
    doctor_schedule ||--o{ doctor_schedule_slot : "拆分30分钟号源"
    doctor_schedule ||--o{ registration : "绑定大排班"
    doctor_schedule_slot ||--o{ registration : "绑定小号源"
    doctor ||--o{ registration : "接诊"
    doctor ||--o{ consultation_record : "问诊"
    doctor ||--o{ exam_order : "开检查"
    doctor ||--o{ lab_order : "开检验"
    doctor ||--o{ medical_record : "书写病历"
    doctor ||--o{ prescription : "开处方"
    doctor ||--o{ triage_result : "推荐医生"

    %% --- 患者 ---
    patient ||--o{ patient_health_trend : "健康趋势"
    patient ||--o{ registration : "挂号"
    patient ||--o{ consultation_record : "问诊记录"
    patient ||--o{ exam_order : "检查"
    patient ||--o{ exam_result : "检查结果"
    patient ||--o{ lab_order : "检验"
    patient ||--o{ lab_result : "检验结果"
    patient ||--o{ medical_record : "病历"
    patient ||--o{ prescription : "处方"
    patient ||--o{ triage_session : "分诊会话"
    patient ||--o{ triage_message : "分诊消息"
    patient ||--o{ triage_result : "分诊结果"
    patient ||--o{ pharmacy_transaction : "药房交易"

    %% --- 挂号单 ---
    registration ||--o{ consultation_record : "引用"
    registration ||--o{ exam_order : "引用"
    registration ||--o{ exam_result : "引用"
    registration ||--o{ lab_order : "引用"
    registration ||--o{ lab_result : "引用"
    registration ||--o{ medical_record : "引用"
    registration ||--o{ prescription : "引用"

    %% --- 检查检验项目 ---
    exam_item ||--o{ exam_order : "被选为"

    lab_item ||--o{ lab_order : "被选为"

    %% --- 检验单 -> 检验结果 ---
    lab_order ||--o{ lab_result : "产出"

    %% --- 医疗设备 ---
    medical_device_category ||--o{ medical_device : "设备分类"
    medical_device ||--o{ medical_device_maintenance : "维护记录"
    medical_device ||--o{ medical_device_usage_record : "使用记录"
    exam_order ||--o{ medical_device_usage_record : "可关联使用"

    %% --- 处方 ---
    prescription ||--o{ prescription_item : "包含明细"
    prescription ||--o{ pharmacy_transaction : "发药记录"
    pharmacy_inventory ||--o{ pharmacy_inventory_batch : "批次库存"
    pharmacy_inventory_batch ||--o{ pharmacy_transaction : "批次流水"

    %% --- 药房操作员（医生账号） ---
    doctor_account ||--o{ pharmacy_transaction : "操作发药"

    %% --- 分诊 ---
    triage_session ||--o{ triage_message : "包含消息"
    triage_session ||--o{ triage_result : "产出结果"

    %% --- RAG ---
    rag_document ||--o{ rag_chunk : "拆分为块"
```

---

## 表清单

| # | 表名 | 业务域 | 说明 |
|---|------|--------|------|
| 1 | `admin_account` | 系统管理 | 后台管理员账号 |
| 2 | `department` | 科室医生 | 科室 |
| 3 | `doctor` | 科室医生 | 医生基本信息 |
| 4 | `doctor_account` | 科室医生 | 医生登录账号（关联 doctor） |
| 5 | `doctor_schedule` | 科室医生 | 医生排班与号源配额 |
| 6 | `doctor_schedule_slot` | 科室医生 | 医生排班下的 30 分钟小号源 |
| 7 | `patient` | 患者 | 患者基本信息 |
| 8 | `patient_health_trend` | 患者 | 患者健康趋势记录 |
| 9 | `registration` | 挂号 | 挂号单与排队信息，绑定大排班和具体 slot |
| 10 | `consultation_record` | 问诊病历 | 问诊记录（主诉/现病史/诊断） |
| 11 | `medical_record` | 问诊病历 | 病历（含 AI 生成标记） |
| 12 | `exam_item` | 检查检验 | 检查项目目录 |
| 13 | `exam_order` | 检查检验 | 检查单 |
| 14 | `exam_result` | 检查检验 | 检查结果（含 AI 解读） |
| 15 | `lab_item` | 检查检验 | 检验项目目录 |
| 16 | `lab_order` | 检查检验 | 检验单 |
| 17 | `lab_result` | 检查检验 | 检验结果（含 AI 解读） |
| 18 | `medical_device_category` | 检查检验 | 医疗设备分类 |
| 19 | `medical_device` | 检查检验 | 医疗设备主档 |
| 20 | `medical_device_maintenance` | 检查检验 | 医疗设备维修/维护记录 |
| 21 | `medical_device_usage_record` | 检查检验 | 医疗设备使用记录 |
| 22 | `prescription` | 处方药房 | 处方（含 AI 审方） |
| 23 | `prescription_item` | 处方药房 | 处方明细 |
| 24 | `pharmacy_inventory` | 处方药房 | 药品汇总库存 |
| 25 | `pharmacy_inventory_batch` | 处方药房 | 药品批次库存，记录批号、厂家、效期和拆零单位 |
| 26 | `pharmacy_transaction` | 处方药房 | 药品出入库流水，扩展批次扣减/回补信息 |
| 27 | `triage_session` | 智能分诊 | 分诊会话 |
| 28 | `triage_message` | 智能分诊 | 分诊对话消息 |
| 29 | `triage_result` | 智能分诊 | 分诊结果（含推荐科室/医生） |
| 30 | `ai_provider_config` | AI/RAG | AI 供应商配置 |
| 31 | `ai_prompt_template` | AI/RAG | AI 提示词模板 |
| 32 | `ai_call_log` | AI/RAG | AI 调用日志 |
| 33 | `rag_document` | AI/RAG | RAG 知识文档 |
| 34 | `rag_chunk` | AI/RAG | RAG 文档分块 |
| 35 | `rag_knowledge` | AI/RAG | RAG 知识条目 |
| 36 | `clinical_indicator_rule` | 规则引擎 | 检验指标异常规则 |
| 37 | `disease_rule` | 规则引擎 | 疾病知识规则 |
| 38 | `notification_template` | 通知系统 | 消息通知模板 |
| 39 | `notification_message` | 通知系统 | 消息通知记录 |
| 40 | `flyway_schema_history` | 系统管理 | Flyway 数据库版本迁移记录 |

---

## 核心业务流

```mermaid
flowchart LR
    P[患者] -->|注册/登录| R[挂号]
    R -->|AI 分诊| TS[分诊会话]
    TS --> TR[分诊结果]
    TR -->|推荐科室/医生| C[问诊]
    C -->|医生操作| E[检查/检验]
    C -->|医生操作| RX[开处方]
    E -->|AI 解读| ER[检查/检验结果]
    RX --> PT[药房发药]
    C -->|整理| MR[病历]

    subgraph AI能力
        AIP[AI Provider]
        RAG[RAG 知识库]
        CR[临床规则引擎]
        DR[疾病规则]
    end

    C -.->|辅助| AI能力
    E -.->|AI 解读| AI能力
    RX -.->|AI 审方| AI能力
```

## 关键设计说明

1. **挂号单（registration）是核心枢纽** — 问诊、检查、检验、处方、病历都通过 `registration_id` 关联到同一就诊事件
2. **AI 深度嵌入** — 分诊（triage）、检查检验解读（exam_result/lab_result 的 `ai_interpretation`）、病历生成（medical_record 的 `ai_generated`）、处方审核（review_result）均有 AI 参与
3. **RAG 知识库** — `rag_document` → `rag_chunk` 分块存储，`rag_knowledge` 为结构化知识条目，均支持向量同步（vector_synced）
4. **通知系统支持多通道** — WebSocket、SSE 双通道推送，支持重试机制（retry_count、next_retry_at）
5. **药房出入库审计** — `pharmacy_transaction` 记录每次操作的 before/after 库存，可追溯；新增 `pharmacy_inventory_batch` 后，流水可追溯到批号、厂家、效期和最小单位数量
6. **医生排班分层** — `doctor_schedule` 表示上午/下午大排班，`doctor_schedule_slot` 表示 30 分钟小号源，`registration` 同时绑定 schedule 与 slot
7. **医疗设备管理** — 医疗设备分类、设备主档、维护记录和使用记录归入检查检验领域，后续可与检查申请执行流程进一步绑定
8. **统计与可视化不单独建表** — 诊疗数据统计和图表展示基于挂号、处方、检查检验、药房、设备等业务表实时聚合
