# AI 智慧云脑诊疗平台 操作分支图

这版按“操作分支 / 功能树”组织，不表示页面先后流程。

## 1. 总操作分支图

```mermaid
mindmap
  root((AI智慧云脑诊疗平台))
    主页
      门户入口
    患者端
      认证分支
      首页入口
      问诊分诊
      挂号操作
      结果查询
      健康管理
    医生端
      认证与工作台
      接诊分支
      AI辅助
      历史查看
      教学评估
    管理员端
      认证与首页
      基础数据
      AI与知识
      配置监控
```

## 2. 大类代表页面链接

- **主页**：
- **患者端**：[medical_guide/MedicalService_OutpatientNotice.html](D:/爬取html/medical_guide/MedicalService_OutpatientNotice.html), [medical_guide/index.html](D:/爬取html/medical_guide/index.html), [public/MedicalService_OutpatientNotice.html](D:/爬取html/public/MedicalService_OutpatientNotice.html)
- **医生端**：[staff/staff_db.html](D:/爬取html/staff/staff_db.html), [staff/index.html](D:/爬取html/staff/index.html), [staff/Science_platform.html](D:/爬取html/staff/Science_platform.html)
- **管理员端**：[staff/staff_db.html](D:/爬取html/staff/staff_db.html), [staff/Science_platform.html](D:/爬取html/staff/Science_platform.html), [medical_guide/Science_platform.html](D:/爬取html/medical_guide/Science_platform.html)

### 主页

#### 操作分支图

```mermaid
mindmap
  root((主页))
    门户入口
      平台首页
      统一角色入口页
      异常/加载状态页
```

#### 分支页面与链接

- **门户入口**
  - **平台首页**：`/`；参考：无直接参考页；匹配强度：`high`。
  - **统一角色入口页**：`/portal`；参考：无直接参考页；匹配强度：`medium`。
  - **异常/加载状态页**：`component`；参考：无直接参考页；匹配强度：`medium`。

### 患者端

#### 操作分支图

```mermaid
mindmap
  root((患者端))
    认证分支
      患者注册页
      患者登录页
    首页入口
      患者首页
    问诊分诊
      智能问诊页
      分诊结果页
      科室/医生推荐页
    挂号操作
      在线挂号页
      挂号详情页
      我的挂号记录页
    结果查询
      我的电子病历页
      我的处方记录页
      检查结果页
    健康管理
      生活与 Diet 推荐页
      个人中心与健康变化页
```

#### 分支页面与链接

- **认证分支**
  - **患者注册页**：`/patient/register`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；[medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html)；匹配强度：`medium`。
  - **患者登录页**：`/patient/login`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；[medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html)；匹配强度：`medium`。
- **首页入口**
  - **患者首页**：`/patient/home`；参考：[medical_guide/MedicalService_OutpatientNotice.html](D:/爬取html/medical_guide/MedicalService_OutpatientNotice.html)；[medical_guide/index.html](D:/爬取html/medical_guide/index.html)；[public/MedicalService_OutpatientNotice.html](D:/爬取html/public/MedicalService_OutpatientNotice.html)；匹配强度：`high`。
- **问诊分诊**
  - **智能问诊页**：`/patient/triage`；参考：[medical_guide/Content_205360719.html](D:/爬取html/medical_guide/Content_205360719.html)；[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；匹配强度：`high`。
  - **分诊结果页**：`/patient/triage/result`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[staff/DeptNav_Index_type_patient.html](D:/爬取html/staff/DeptNav_Index_type_patient.html)；[medical_guide/DeptNav_Index.html](D:/爬取html/medical_guide/DeptNav_Index.html)；匹配强度：`medium`。
  - **科室/医生推荐页**：`/patient/recommendation`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[staff/DeptNav_Index_type_patient.html](D:/爬取html/staff/DeptNav_Index_type_patient.html)；[medical_guide/DeptNav_Index.html](D:/爬取html/medical_guide/DeptNav_Index.html)；匹配强度：`high`。
- **挂号操作**
  - **在线挂号页**：`/patient/registration/create`；参考：[medical_guide/MedicalService_guide_type_patient.html](D:/爬取html/medical_guide/MedicalService_guide_type_patient.html)；[staff/MedicalService_guide_type_patient.html](D:/爬取html/staff/MedicalService_guide_type_patient.html)；[medical_guide/MedicalService_guide.html](D:/爬取html/medical_guide/MedicalService_guide.html)；匹配强度：`high`。
  - **挂号详情页**：`/patient/registration/detail`；参考：[medical_guide/MedicalService_OutpatientNotice.html](D:/爬取html/medical_guide/MedicalService_OutpatientNotice.html)；[public/MedicalService_OutpatientNotice.html](D:/爬取html/public/MedicalService_OutpatientNotice.html)；[staff/MedicalService_OutpatientNotice.html](D:/爬取html/staff/MedicalService_OutpatientNotice.html)；匹配强度：`medium`。
  - **我的挂号记录页**：`/patient/registration/list`；参考：[medical_guide/MedicalService_guide_type_patient.html](D:/爬取html/medical_guide/MedicalService_guide_type_patient.html)；[staff/MedicalService_guide_type_patient.html](D:/爬取html/staff/MedicalService_guide_type_patient.html)；[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；匹配强度：`medium`。
- **结果查询**
  - **我的电子病历页**：`/patient/medical-record/list`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；[medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html)；匹配强度：`low`。
  - **我的处方记录页**：`/patient/prescription/list`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；[medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html)；匹配强度：`low`。
  - **检查结果页**：`/patient/exam-result/list`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；[medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html)；匹配强度：`low`。
- **健康管理**
  - **生活与 Diet 推荐页**：`/patient/health-advice`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；[medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html)；匹配强度：`medium`。
  - **个人中心与健康变化页**：`/patient/profile`；参考：[medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html)；[medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html)；[medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html)；匹配强度：`medium`。

### 医生端

#### 操作分支图

```mermaid
mindmap
  root((医生端))
    认证与工作台
      医生登录页
      医生工作台首页
    接诊分支
      今日挂号患者列表页
      患者详情页
      问诊记录录入页
    AI辅助
      AI 病历生成页
      处方开具页
      AI 处方审核结果页
    历史查看
      历史病历查看页
    教学评估
      实习生/规培生评估页
```

#### 分支页面与链接

- **认证与工作台**
  - **医生登录页**：`/doctor/login`；参考：[staff/index.html](D:/爬取html/staff/index.html)；[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；匹配强度：`medium`。
  - **医生工作台首页**：`/doctor/workbench`；参考：[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/index.html](D:/爬取html/staff/index.html)；[staff/Science_platform.html](D:/爬取html/staff/Science_platform.html)；匹配强度：`high`。
- **接诊分支**
  - **今日挂号患者列表页**：`/doctor/registration/today`；参考：[staff/MedicalService_guide.html](D:/爬取html/staff/MedicalService_guide.html)；[staff/MedicalService_guide_type_patient.html](D:/爬取html/staff/MedicalService_guide_type_patient.html)；[staff/Tutor_TutorList.html](D:/爬取html/staff/Tutor_TutorList.html)；匹配强度：`medium`。
  - **患者详情页**：`/doctor/patient/detail`；参考：[staff/History_Cultural.html](D:/爬取html/staff/History_Cultural.html)；[staff/History_Cultural_type_patient.html](D:/爬取html/staff/History_Cultural_type_patient.html)；[staff/MedicalGuide_DeptNav.html](D:/爬取html/staff/MedicalGuide_DeptNav.html)；匹配强度：`high`。
  - **问诊记录录入页**：`/doctor/consultation/edit`；参考：[staff/Content_205360719.html](D:/爬取html/staff/Content_205360719.html)；[staff/index.html](D:/爬取html/staff/index.html)；[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；匹配强度：`low`。
- **AI辅助**
  - **AI 病历生成页**：`/doctor/medical-record/generate`；参考：[staff/Notice_20260205_57804.html](D:/爬取html/staff/Notice_20260205_57804.html)；[staff/index.html](D:/爬取html/staff/index.html)；[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；匹配强度：`low`。
  - **处方开具页**：`/doctor/prescription/create`；参考：[staff/MedicalService_selfmedicine.html](D:/爬取html/staff/MedicalService_selfmedicine.html)；[staff/index.html](D:/爬取html/staff/index.html)；[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；匹配强度：`low`。
  - **AI 处方审核结果页**：`/doctor/prescription/check-result`；参考：[staff/Notice_20260205_57804.html](D:/爬取html/staff/Notice_20260205_57804.html)；[staff/index.html](D:/爬取html/staff/index.html)；[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；匹配强度：`low`。
- **历史查看**
  - **历史病历查看页**：`/doctor/medical-record/history`；参考：[staff/index.html](D:/爬取html/staff/index.html)；[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/2020_celebrate.html](D:/爬取html/staff/2020_celebrate.html)；匹配强度：`low`。
- **教学评估**
  - **实习生/规培生评估页**：`/doctor/trainee/evaluation`；参考：[staff/index.html](D:/爬取html/staff/index.html)；[staff/Edu_Index_type_patient.html](D:/爬取html/staff/Edu_Index_type_patient.html)；[staff/TjhNews_20260615_58557.html](D:/爬取html/staff/TjhNews_20260615_58557.html)；匹配强度：`low`。

### 管理员端

#### 操作分支图

```mermaid
mindmap
  root((管理员端))
    认证与首页
      管理员登录页
      管理端首页
    基础数据
      用户管理页
      医生管理页
      科室管理页
      排班管理页
      药品管理页
    AI与知识
      知识库管理页
      AI 分诊台页
      AI 调用日志页
    配置监控
      系统配置页
      系统监控页
```

#### 分支页面与链接

- **认证与首页**
  - **管理员登录页**：`/admin/login`；参考：[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/index.html](D:/爬取html/staff/index.html)；匹配强度：`medium`。
  - **管理端首页**：`/admin/home`；参考：[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/Science_platform.html](D:/爬取html/staff/Science_platform.html)；[medical_guide/Science_platform.html](D:/爬取html/medical_guide/Science_platform.html)；匹配强度：`high`。
- **基础数据**
  - **用户管理页**：`/admin/user`；参考：[staff/Tutor_TutorList.html](D:/爬取html/staff/Tutor_TutorList.html)；[staff/channels_208.html](D:/爬取html/staff/channels_208.html)；[staff/channels_299.html](D:/爬取html/staff/channels_299.html)；匹配强度：`low`。
  - **医生管理页**：`/admin/doctor`；参考：[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/MedicalGuide_DeptNav.html](D:/爬取html/staff/MedicalGuide_DeptNav.html)；[staff/Tutor_TutorList.html](D:/爬取html/staff/Tutor_TutorList.html)；匹配强度：`medium`。
  - **科室管理页**：`/admin/department`；参考：[staff/DeptNav_Index.html](D:/爬取html/staff/DeptNav_Index.html)；[staff/DeptNav_Index_type_patient.html](D:/爬取html/staff/DeptNav_Index_type_patient.html)；[medical_guide/DeptNav_Index.html](D:/爬取html/medical_guide/DeptNav_Index.html)；匹配强度：`high`。
  - **排班管理页**：`/admin/schedule`；参考：[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/MedicalService_guide.html](D:/爬取html/staff/MedicalService_guide.html)；[staff/MedicalService_guide_type_patient.html](D:/爬取html/staff/MedicalService_guide_type_patient.html)；匹配强度：`medium`。
  - **药品管理页**：`/admin/medicine`；参考：[staff/MedicalService_selfmedicine.html](D:/爬取html/staff/MedicalService_selfmedicine.html)；[medical_guide/MedicalService_selfmedicine.html](D:/爬取html/medical_guide/MedicalService_selfmedicine.html)；[public/MedicalService_selfmedicine.html](D:/爬取html/public/MedicalService_selfmedicine.html)；匹配强度：`high`。
- **AI与知识**
  - **知识库管理页**：`/admin/rag`；参考：[staff/MedicalService_Science.html](D:/爬取html/staff/MedicalService_Science.html)；[medical_guide/MedicalService_Science.html](D:/爬取html/medical_guide/MedicalService_Science.html)；[public/MedicalService_Science.html](D:/爬取html/public/MedicalService_Science.html)；匹配强度：`medium`。
  - **AI 分诊台页**：`/admin/triage-console`；参考：[staff/DeptNav_Index_type_patient.html](D:/爬取html/staff/DeptNav_Index_type_patient.html)；[staff/MedicalGuide_DeptNav.html](D:/爬取html/staff/MedicalGuide_DeptNav.html)；[staff/MedicalService_guide_type_patient.html](D:/爬取html/staff/MedicalService_guide_type_patient.html)；匹配强度：`medium`。
  - **AI 调用日志页**：`/admin/ai-log`；参考：[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/2020_celebrate.html](D:/爬取html/staff/2020_celebrate.html)；[staff/Content_205360719.html](D:/爬取html/staff/Content_205360719.html)；匹配强度：`low`。
- **配置监控**
  - **系统配置页**：`/admin/system-config`；参考：[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[staff/2020_celebrate.html](D:/爬取html/staff/2020_celebrate.html)；[staff/Content_205360719.html](D:/爬取html/staff/Content_205360719.html)；匹配强度：`low`。
  - **系统监控页**：`/admin/monitor`；参考：[staff/TjhNews_Notice.html](D:/爬取html/staff/TjhNews_Notice.html)；[staff/staff_db.html](D:/爬取html/staff/staff_db.html)；[medical_guide/TjhNews_Notice.html](D:/爬取html/medical_guide/TjhNews_Notice.html)；匹配强度：`medium`。

## 3. 说明

- 根节点下面按操作分支展开，不表示时间先后。
- 每个页面条目后都附了参考 HTML 链接，默认取匹配结果前三项。
- 匹配强度为 `low` 的页面表示 TJH 只能提供布局参考，业务交互需要自行设计。

## 4. HTML 标签索引

下面是剩余中文 HTML 的用途标签，按“文件 -> 适合放在哪些页面模块里”整理。

### public

| HTML 文件 | 用途标签 | 对应页面 | 标签来源 |
|---|---|---|---|
| [public/channels_1002.html](D:/爬取html/public/channels_1002.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1008.html](D:/爬取html/public/channels_1008.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1014.html](D:/爬取html/public/channels_1014.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1020.html](D:/爬取html/public/channels_1020.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1026.html](D:/爬取html/public/channels_1026.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1032.html](D:/爬取html/public/channels_1032.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1038.html](D:/爬取html/public/channels_1038.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1044.html](D:/爬取html/public/channels_1044.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_105.html](D:/爬取html/public/channels_105.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1050.html](D:/爬取html/public/channels_1050.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1056.html](D:/爬取html/public/channels_1056.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1062.html](D:/爬取html/public/channels_1062.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1068.html](D:/爬取html/public/channels_1068.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1074.html](D:/爬取html/public/channels_1074.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1080.html](D:/爬取html/public/channels_1080.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1212.html](D:/爬取html/public/channels_1212.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1251.html](D:/爬取html/public/channels_1251.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1258.html](D:/爬取html/public/channels_1258.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1264.html](D:/爬取html/public/channels_1264.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1270.html](D:/爬取html/public/channels_1270.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1286.html](D:/爬取html/public/channels_1286.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1287.html](D:/爬取html/public/channels_1287.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1288.html](D:/爬取html/public/channels_1288.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1289.html](D:/爬取html/public/channels_1289.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1290.html](D:/爬取html/public/channels_1290.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1291.html](D:/爬取html/public/channels_1291.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1292.html](D:/爬取html/public/channels_1292.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1368.html](D:/爬取html/public/channels_1368.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1385.html](D:/爬取html/public/channels_1385.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1512.html](D:/爬取html/public/channels_1512.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1648.html](D:/爬取html/public/channels_1648.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_1721.html](D:/爬取html/public/channels_1721.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_190.html](D:/爬取html/public/channels_190.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_191.html](D:/爬取html/public/channels_191.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_192.html](D:/爬取html/public/channels_192.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_193.html](D:/爬取html/public/channels_193.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_194.html](D:/爬取html/public/channels_194.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_195.html](D:/爬取html/public/channels_195.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_196.html](D:/爬取html/public/channels_196.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_197.html](D:/爬取html/public/channels_197.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_198.html](D:/爬取html/public/channels_198.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_199.html](D:/爬取html/public/channels_199.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_200.html](D:/爬取html/public/channels_200.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_201.html](D:/爬取html/public/channels_201.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_203.html](D:/爬取html/public/channels_203.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_204.html](D:/爬取html/public/channels_204.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_205.html](D:/爬取html/public/channels_205.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_206.html](D:/爬取html/public/channels_206.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_207.html](D:/爬取html/public/channels_207.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_208.html](D:/爬取html/public/channels_208.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_209.html](D:/爬取html/public/channels_209.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_210.html](D:/爬取html/public/channels_210.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_213.html](D:/爬取html/public/channels_213.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_216.html](D:/爬取html/public/channels_216.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_217.html](D:/爬取html/public/channels_217.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_218.html](D:/爬取html/public/channels_218.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_220.html](D:/爬取html/public/channels_220.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_440.html](D:/爬取html/public/channels_440.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_454.html](D:/爬取html/public/channels_454.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_466.html](D:/爬取html/public/channels_466.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_942.html](D:/爬取html/public/channels_942.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_948.html](D:/爬取html/public/channels_948.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_954.html](D:/爬取html/public/channels_954.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_960.html](D:/爬取html/public/channels_960.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_966.html](D:/爬取html/public/channels_966.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_972.html](D:/爬取html/public/channels_972.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_978.html](D:/爬取html/public/channels_978.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_984.html](D:/爬取html/public/channels_984.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_990.html](D:/爬取html/public/channels_990.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/channels_996.html](D:/爬取html/public/channels_996.html) | 患者端-问诊分诊、患者端-健康管理、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [public/Content_205360719.html](D:/爬取html/public/Content_205360719.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_139_58124.html](D:/爬取html/public/contents_139_58124.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_1423_50696.html](D:/爬取html/public/contents_1423_50696.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_934_27291.html](D:/爬取html/public/contents_934_27291.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_934_27294.html](D:/爬取html/public/contents_934_27294.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_934_27295.html](D:/爬取html/public/contents_934_27295.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_934_27297.html](D:/爬取html/public/contents_934_27297.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_934_27299.html](D:/爬取html/public/contents_934_27299.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/contents_934_27300.html](D:/爬取html/public/contents_934_27300.html) | 患者端-结果查询、患者端-健康管理 | 扩展参考 | 推断用途 |
| [public/DeptNav_Index.html](D:/爬取html/public/DeptNav_Index.html) | 患者端-问诊分诊、管理员端-基础数据 | 分诊结果页、科室/医生推荐页、科室管理页 | 直接匹配 |
| [public/History_Cultural.html](D:/爬取html/public/History_Cultural.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/HospitalOverview_index.html](D:/爬取html/public/HospitalOverview_index.html) | 患者端-首页 | 扩展参考 | 推断用途 |
| [public/index.html](D:/爬取html/public/index.html) | 主页-门户入口 | 扩展参考 | 推断用途 |
| [public/index_2.html](D:/爬取html/public/index_2.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/MedicalCenter_InsuranceService.html](D:/爬取html/public/MedicalCenter_InsuranceService.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/MedicalGuide_DeptNav.html](D:/爬取html/public/MedicalGuide_DeptNav.html) | 患者端-挂号 | 扩展参考 | 推断用途 |
| [public/MedicalServi_HospitalNav.Html](D:/爬取html/public/MedicalServi_HospitalNav.Html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/MedicalService_Center.html](D:/爬取html/public/MedicalService_Center.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/MedicalService_guide.html](D:/爬取html/public/MedicalService_guide.html) | 患者端-挂号 | 在线挂号页 | 直接匹配 |
| [public/MedicalService_HospitalizationNotice.html](D:/爬取html/public/MedicalService_HospitalizationNotice.html) | 患者端-住院服务 | 扩展参考 | 推断用途 |
| [public/MedicalService_OutpatientNotice.html](D:/爬取html/public/MedicalService_OutpatientNotice.html) | 患者端-首页、患者端-挂号 | 患者首页、挂号详情页 | 直接匹配 |
| [public/MedicalService_Rule.html](D:/爬取html/public/MedicalService_Rule.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/MedicalService_Science.html](D:/爬取html/public/MedicalService_Science.html) | 管理员端-AI与知识 | 知识库管理页 | 直接匹配 |
| [public/MedicalService_selfmedicine.html](D:/爬取html/public/MedicalService_selfmedicine.html) | 管理员端-基础数据 | 药品管理页 | 直接匹配 |
| [public/MedicalService_Volunteer_.html](D:/爬取html/public/MedicalService_Volunteer_.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/Notice_20250826_58007.html](D:/爬取html/public/Notice_20250826_58007.html) | 管理员端-配置监控 | 扩展参考 | 推断用途 |
| [public/Notice_20260120_57748.html](D:/爬取html/public/Notice_20260120_57748.html) | 管理员端-配置监控 | 扩展参考 | 推断用途 |
| [public/Notice_20260205_57804.html](D:/爬取html/public/Notice_20260205_57804.html) | 管理员端-配置监控 | 扩展参考 | 推断用途 |
| [public/Notice_20260608_58504.html](D:/爬取html/public/Notice_20260608_58504.html) | 管理员端-配置监控 | 扩展参考 | 推断用途 |
| [public/pivot.html](D:/爬取html/public/pivot.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/root.html](D:/爬取html/public/root.html) | 主页-门户入口 | 扩展参考 | 推断用途 |
| [public/Science_index.html](D:/爬取html/public/Science_index.html) | 管理员端-AI与知识 | 扩展参考 | 推断用途 |
| [public/staff.html](D:/爬取html/public/staff.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/tj2025_index.html](D:/爬取html/public/tj2025_index.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/TjhNews_20260613_58553.html](D:/爬取html/public/TjhNews_20260613_58553.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/TjhNews_20260615_58555.html](D:/爬取html/public/TjhNews_20260615_58555.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/TjhNews_20260615_58556.html](D:/爬取html/public/TjhNews_20260615_58556.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/TjhNews_20260615_58557.html](D:/爬取html/public/TjhNews_20260615_58557.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/TjhNews_index.html](D:/爬取html/public/TjhNews_index.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/TjhNews_MediaFocus.html](D:/爬取html/public/TjhNews_MediaFocus.html) | 公共参考 | 扩展参考 | 推断用途 |
| [public/TjhNews_Notice.html](D:/爬取html/public/TjhNews_Notice.html) | 管理员端-配置监控 | 系统监控页 | 直接匹配 |

### medical_guide

| HTML 文件 | 用途标签 | 对应页面 | 标签来源 |
|---|---|---|---|
| [medical_guide/2020_celebrate.html](D:/爬取html/medical_guide/2020_celebrate.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1002.html](D:/爬取html/medical_guide/channels_1002.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1008.html](D:/爬取html/medical_guide/channels_1008.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1014.html](D:/爬取html/medical_guide/channels_1014.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1020.html](D:/爬取html/medical_guide/channels_1020.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1026.html](D:/爬取html/medical_guide/channels_1026.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1032.html](D:/爬取html/medical_guide/channels_1032.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1038.html](D:/爬取html/medical_guide/channels_1038.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1044.html](D:/爬取html/medical_guide/channels_1044.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_105.html](D:/爬取html/medical_guide/channels_105.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1050.html](D:/爬取html/medical_guide/channels_1050.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1056.html](D:/爬取html/medical_guide/channels_1056.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1062.html](D:/爬取html/medical_guide/channels_1062.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1068.html](D:/爬取html/medical_guide/channels_1068.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1074.html](D:/爬取html/medical_guide/channels_1074.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1080.html](D:/爬取html/medical_guide/channels_1080.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1212.html](D:/爬取html/medical_guide/channels_1212.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1251.html](D:/爬取html/medical_guide/channels_1251.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1258.html](D:/爬取html/medical_guide/channels_1258.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1258_type_patient.html](D:/爬取html/medical_guide/channels_1258_type_patient.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1264.html](D:/爬取html/medical_guide/channels_1264.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1270.html](D:/爬取html/medical_guide/channels_1270.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1286.html](D:/爬取html/medical_guide/channels_1286.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1287.html](D:/爬取html/medical_guide/channels_1287.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1288.html](D:/爬取html/medical_guide/channels_1288.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1289.html](D:/爬取html/medical_guide/channels_1289.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1290.html](D:/爬取html/medical_guide/channels_1290.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1291.html](D:/爬取html/medical_guide/channels_1291.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1292.html](D:/爬取html/medical_guide/channels_1292.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1368.html](D:/爬取html/medical_guide/channels_1368.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_139.html](D:/爬取html/medical_guide/channels_139.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1512.html](D:/爬取html/medical_guide/channels_1512.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1648.html](D:/爬取html/medical_guide/channels_1648.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_1656.html](D:/爬取html/medical_guide/channels_1656.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_190.html](D:/爬取html/medical_guide/channels_190.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_191.html](D:/爬取html/medical_guide/channels_191.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_192.html](D:/爬取html/medical_guide/channels_192.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_193.html](D:/爬取html/medical_guide/channels_193.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_194.html](D:/爬取html/medical_guide/channels_194.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_195.html](D:/爬取html/medical_guide/channels_195.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_196.html](D:/爬取html/medical_guide/channels_196.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_197.html](D:/爬取html/medical_guide/channels_197.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_198.html](D:/爬取html/medical_guide/channels_198.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_199.html](D:/爬取html/medical_guide/channels_199.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_200.html](D:/爬取html/medical_guide/channels_200.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_201.html](D:/爬取html/medical_guide/channels_201.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_203.html](D:/爬取html/medical_guide/channels_203.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_204.html](D:/爬取html/medical_guide/channels_204.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_205.html](D:/爬取html/medical_guide/channels_205.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_206.html](D:/爬取html/medical_guide/channels_206.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_207.html](D:/爬取html/medical_guide/channels_207.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_208.html](D:/爬取html/medical_guide/channels_208.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_209.html](D:/爬取html/medical_guide/channels_209.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_210.html](D:/爬取html/medical_guide/channels_210.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_213.html](D:/爬取html/medical_guide/channels_213.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_216.html](D:/爬取html/medical_guide/channels_216.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_217.html](D:/爬取html/medical_guide/channels_217.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_218.html](D:/爬取html/medical_guide/channels_218.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_220.html](D:/爬取html/medical_guide/channels_220.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_233.html](D:/爬取html/medical_guide/channels_233.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_290.html](D:/爬取html/medical_guide/channels_290.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_291.html](D:/爬取html/medical_guide/channels_291.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_293.html](D:/爬取html/medical_guide/channels_293.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_294.html](D:/爬取html/medical_guide/channels_294.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_296.html](D:/爬取html/medical_guide/channels_296.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_297.html](D:/爬取html/medical_guide/channels_297.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_298.html](D:/爬取html/medical_guide/channels_298.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_299.html](D:/爬取html/medical_guide/channels_299.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_300.html](D:/爬取html/medical_guide/channels_300.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_302.html](D:/爬取html/medical_guide/channels_302.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_307.html](D:/爬取html/medical_guide/channels_307.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_313.html](D:/爬取html/medical_guide/channels_313.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_440.html](D:/爬取html/medical_guide/channels_440.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_454.html](D:/爬取html/medical_guide/channels_454.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_466.html](D:/爬取html/medical_guide/channels_466.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_469.html](D:/爬取html/medical_guide/channels_469.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_485.html](D:/爬取html/medical_guide/channels_485.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_486.html](D:/爬取html/medical_guide/channels_486.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_490.html](D:/爬取html/medical_guide/channels_490.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_557.html](D:/爬取html/medical_guide/channels_557.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_563.html](D:/爬取html/medical_guide/channels_563.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_586.html](D:/爬取html/medical_guide/channels_586.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_934.html](D:/爬取html/medical_guide/channels_934.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_942.html](D:/爬取html/medical_guide/channels_942.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_948.html](D:/爬取html/medical_guide/channels_948.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_954.html](D:/爬取html/medical_guide/channels_954.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_960.html](D:/爬取html/medical_guide/channels_960.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_966.html](D:/爬取html/medical_guide/channels_966.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_972.html](D:/爬取html/medical_guide/channels_972.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_978.html](D:/爬取html/medical_guide/channels_978.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_984.html](D:/爬取html/medical_guide/channels_984.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_990.html](D:/爬取html/medical_guide/channels_990.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/channels_996.html](D:/爬取html/medical_guide/channels_996.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/Content_205360719.html](D:/爬取html/medical_guide/Content_205360719.html) | 患者端-问诊分诊 | 智能问诊页 | 直接匹配 |
| [medical_guide/contents_109_9156.html](D:/爬取html/medical_guide/contents_109_9156.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_138_17617.html](D:/爬取html/medical_guide/contents_138_17617.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_1423_50696.html](D:/爬取html/medical_guide/contents_1423_50696.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_333_10137.html](D:/爬取html/medical_guide/contents_333_10137.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_456_41910.html](D:/爬取html/medical_guide/contents_456_41910.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_934_27291.html](D:/爬取html/medical_guide/contents_934_27291.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_934_27294.html](D:/爬取html/medical_guide/contents_934_27294.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_934_27295.html](D:/爬取html/medical_guide/contents_934_27295.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_934_27297.html](D:/爬取html/medical_guide/contents_934_27297.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_934_27299.html](D:/爬取html/medical_guide/contents_934_27299.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/contents_934_27300.html](D:/爬取html/medical_guide/contents_934_27300.html) | 患者端-结果查询 | 扩展参考 | 推断用途 |
| [medical_guide/DeptNav_Index.html](D:/爬取html/medical_guide/DeptNav_Index.html) | 患者端-问诊分诊、管理员端-基础数据 | 分诊结果页、科室/医生推荐页、科室管理页 | 直接匹配 |
| [medical_guide/DeptNav_Index_type_patient.html](D:/爬取html/medical_guide/DeptNav_Index_type_patient.html) | 患者端-认证、患者端-首页、患者端-问诊分诊、患者端-挂号、患者端-结果查询、患者端-健康管理、管理员端-基础数据、管理员端-AI与知识 | 患者注册页、患者登录页、患者首页、智能问诊页、分诊结果页、科室/医生推荐页、挂号详情页、我的挂号记录页、我的电子病历页、我的处方记录页、检查结果页、生活与 Diet 推荐页、个人中心与健康变化页、科室管理页、AI 分诊台页 | 直接匹配 |
| [medical_guide/Edu_Index_type_patient.html](D:/爬取html/medical_guide/Edu_Index_type_patient.html) | 患者端-认证、患者端-问诊分诊、患者端-挂号、患者端-结果查询、患者端-健康管理 | 患者注册页、患者登录页、智能问诊页、挂号详情页、我的挂号记录页、我的电子病历页、我的处方记录页、检查结果页、生活与 Diet 推荐页、个人中心与健康变化页 | 直接匹配 |
| [medical_guide/History_Cultural.html](D:/爬取html/medical_guide/History_Cultural.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/History_Cultural_type_patient.html](D:/爬取html/medical_guide/History_Cultural_type_patient.html) | 患者端-认证、患者端-问诊分诊、患者端-挂号、患者端-结果查询、患者端-健康管理 | 患者注册页、患者登录页、智能问诊页、我的挂号记录页、我的电子病历页、我的处方记录页、检查结果页、生活与 Diet 推荐页、个人中心与健康变化页 | 直接匹配 |
| [medical_guide/HospitalOverview_index.html](D:/爬取html/medical_guide/HospitalOverview_index.html) | 患者端-首页 | 扩展参考 | 推断用途 |
| [medical_guide/HospitalOverview_index_type_patient.html](D:/爬取html/medical_guide/HospitalOverview_index_type_patient.html) | 患者端-认证、患者端-问诊分诊、患者端-结果查询、患者端-健康管理 | 患者注册页、患者登录页、智能问诊页、我的电子病历页、我的处方记录页、检查结果页、生活与 Diet 推荐页、个人中心与健康变化页 | 直接匹配 |
| [medical_guide/index.html](D:/爬取html/medical_guide/index.html) | 患者端-首页 | 患者首页 | 直接匹配 |
| [medical_guide/index_2.html](D:/爬取html/medical_guide/index_2.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/MedicalCenter_InsuranceService.html](D:/爬取html/medical_guide/MedicalCenter_InsuranceService.html) | 患者端-健康管理 | 个人中心与健康变化页 | 直接匹配 |
| [medical_guide/MedicalGuide_DeptNav.html](D:/爬取html/medical_guide/MedicalGuide_DeptNav.html) | 患者端-问诊分诊、管理员端-AI与知识 | 分诊结果页、科室/医生推荐页、AI 分诊台页 | 直接匹配 |
| [medical_guide/MedicalServi_HospitalNav.Html](D:/爬取html/medical_guide/MedicalServi_HospitalNav.Html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/MedicalService_Center.html](D:/爬取html/medical_guide/MedicalService_Center.html) | 患者端-结果查询 | 检查结果页 | 直接匹配 |
| [medical_guide/MedicalService_guide.html](D:/爬取html/medical_guide/MedicalService_guide.html) | 患者端-挂号、管理员端-基础数据 | 在线挂号页、排班管理页 | 直接匹配 |
| [medical_guide/MedicalService_guide_type_patient.html](D:/爬取html/medical_guide/MedicalService_guide_type_patient.html) | 患者端-挂号、管理员端-基础数据 | 在线挂号页、我的挂号记录页、排班管理页 | 直接匹配 |
| [medical_guide/MedicalService_HospitalizationNotice.html](D:/爬取html/medical_guide/MedicalService_HospitalizationNotice.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/MedicalService_OutpatientNotice.html](D:/爬取html/medical_guide/MedicalService_OutpatientNotice.html) | 患者端-认证、患者端-首页、患者端-挂号、患者端-结果查询、患者端-健康管理 | 患者注册页、患者登录页、患者首页、挂号详情页、我的电子病历页、我的处方记录页、生活与 Diet 推荐页 | 直接匹配 |
| [medical_guide/MedicalService_Rule.html](D:/爬取html/medical_guide/MedicalService_Rule.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/MedicalService_Science.html](D:/爬取html/medical_guide/MedicalService_Science.html) | 管理员端-AI与知识 | 知识库管理页 | 直接匹配 |
| [medical_guide/MedicalService_selfmedicine.html](D:/爬取html/medical_guide/MedicalService_selfmedicine.html) | 管理员端-基础数据 | 药品管理页 | 直接匹配 |
| [medical_guide/MedicalService_Volunteer_.html](D:/爬取html/medical_guide/MedicalService_Volunteer_.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/public.html](D:/爬取html/medical_guide/public.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/Science_index.html](D:/爬取html/medical_guide/Science_index.html) | 管理员端-AI与知识 | 扩展参考 | 推断用途 |
| [medical_guide/Science_index_type_patient.html](D:/爬取html/medical_guide/Science_index_type_patient.html) | 管理员端-AI与知识 | 扩展参考 | 推断用途 |
| [medical_guide/science_major.html](D:/爬取html/medical_guide/science_major.html) | 管理员端-AI与知识 | 扩展参考 | 推断用途 |
| [medical_guide/Science_platform.html](D:/爬取html/medical_guide/Science_platform.html) | 管理员端-首页 | 管理端首页 | 直接匹配 |
| [medical_guide/staff.html](D:/爬取html/medical_guide/staff.html) | 医生端-认证、管理员端-认证 | 医生登录页、管理员登录页 | 直接匹配 |
| [medical_guide/TjhNews_index.html](D:/爬取html/medical_guide/TjhNews_index.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/TjhNews_index_type_patient.html](D:/爬取html/medical_guide/TjhNews_index_type_patient.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/TjhNews_MediaFocus.html](D:/爬取html/medical_guide/TjhNews_MediaFocus.html) | 患者端参考 | 扩展参考 | 推断用途 |
| [medical_guide/TjhNews_Notice.html](D:/爬取html/medical_guide/TjhNews_Notice.html) | 管理员端-配置监控 | 系统监控页 | 直接匹配 |
| [medical_guide/Tutor_TutorList.html](D:/爬取html/medical_guide/Tutor_TutorList.html) | 管理员端-基础数据 | 用户管理页 | 直接匹配 |
| [medical_guide/Volunteer_Join.html](D:/爬取html/medical_guide/Volunteer_Join.html) | 患者端参考 | 扩展参考 | 推断用途 |

### staff

| HTML 文件 | 用途标签 | 对应页面 | 标签来源 |
|---|---|---|---|
| [staff/2020_celebrate.html](D:/爬取html/staff/2020_celebrate.html) | 医生端-接诊、医生端-AI辅助、医生端-历史查看、管理员端-首页、管理员端-基础数据、管理员端-AI与知识、管理员端-配置监控 | 问诊记录录入页、AI 病历生成页、处方开具页、AI 处方审核结果页、历史病历查看页、管理端首页、药品管理页、AI 调用日志页、系统配置页 | 直接匹配 |
| [staff/channels_1002.html](D:/爬取html/staff/channels_1002.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1008.html](D:/爬取html/staff/channels_1008.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1014.html](D:/爬取html/staff/channels_1014.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1020.html](D:/爬取html/staff/channels_1020.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1026.html](D:/爬取html/staff/channels_1026.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1032.html](D:/爬取html/staff/channels_1032.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1038.html](D:/爬取html/staff/channels_1038.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1044.html](D:/爬取html/staff/channels_1044.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_105.html](D:/爬取html/staff/channels_105.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1050.html](D:/爬取html/staff/channels_1050.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1056.html](D:/爬取html/staff/channels_1056.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1062.html](D:/爬取html/staff/channels_1062.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1068.html](D:/爬取html/staff/channels_1068.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1074.html](D:/爬取html/staff/channels_1074.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1080.html](D:/爬取html/staff/channels_1080.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1212.html](D:/爬取html/staff/channels_1212.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1251.html](D:/爬取html/staff/channels_1251.html) | 医生端-接诊 | 今日挂号患者列表页 | 直接匹配 |
| [staff/channels_1252.html](D:/爬取html/staff/channels_1252.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1258.html](D:/爬取html/staff/channels_1258.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1258_type_patient.html](D:/爬取html/staff/channels_1258_type_patient.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1264.html](D:/爬取html/staff/channels_1264.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1286.html](D:/爬取html/staff/channels_1286.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1287.html](D:/爬取html/staff/channels_1287.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1288.html](D:/爬取html/staff/channels_1288.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1289.html](D:/爬取html/staff/channels_1289.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1290.html](D:/爬取html/staff/channels_1290.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1291.html](D:/爬取html/staff/channels_1291.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1292.html](D:/爬取html/staff/channels_1292.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1368.html](D:/爬取html/staff/channels_1368.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_139.html](D:/爬取html/staff/channels_139.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1648.html](D:/爬取html/staff/channels_1648.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1656.html](D:/爬取html/staff/channels_1656.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_1721.html](D:/爬取html/staff/channels_1721.html) | 医生端-教学评估 | 实习生/规培生评估页 | 直接匹配 |
| [staff/channels_190.html](D:/爬取html/staff/channels_190.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_191.html](D:/爬取html/staff/channels_191.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_192.html](D:/爬取html/staff/channels_192.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_193.html](D:/爬取html/staff/channels_193.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_194.html](D:/爬取html/staff/channels_194.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_195.html](D:/爬取html/staff/channels_195.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_196.html](D:/爬取html/staff/channels_196.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_197.html](D:/爬取html/staff/channels_197.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_198.html](D:/爬取html/staff/channels_198.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_199.html](D:/爬取html/staff/channels_199.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_200.html](D:/爬取html/staff/channels_200.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_201.html](D:/爬取html/staff/channels_201.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_203.html](D:/爬取html/staff/channels_203.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_204.html](D:/爬取html/staff/channels_204.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_205.html](D:/爬取html/staff/channels_205.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_206.html](D:/爬取html/staff/channels_206.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_207.html](D:/爬取html/staff/channels_207.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_208.html](D:/爬取html/staff/channels_208.html) | 管理员端-基础数据 | 用户管理页 | 直接匹配 |
| [staff/channels_209.html](D:/爬取html/staff/channels_209.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_210.html](D:/爬取html/staff/channels_210.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_213.html](D:/爬取html/staff/channels_213.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_216.html](D:/爬取html/staff/channels_216.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_217.html](D:/爬取html/staff/channels_217.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_218.html](D:/爬取html/staff/channels_218.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_220.html](D:/爬取html/staff/channels_220.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_233.html](D:/爬取html/staff/channels_233.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_290.html](D:/爬取html/staff/channels_290.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_291.html](D:/爬取html/staff/channels_291.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_293.html](D:/爬取html/staff/channels_293.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_294.html](D:/爬取html/staff/channels_294.html) | 医生端-教学评估 | 实习生/规培生评估页 | 直接匹配 |
| [staff/channels_296.html](D:/爬取html/staff/channels_296.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_297.html](D:/爬取html/staff/channels_297.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_298.html](D:/爬取html/staff/channels_298.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_299.html](D:/爬取html/staff/channels_299.html) | 管理员端-基础数据 | 用户管理页 | 直接匹配 |
| [staff/channels_300.html](D:/爬取html/staff/channels_300.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_302.html](D:/爬取html/staff/channels_302.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_307.html](D:/爬取html/staff/channels_307.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_313.html](D:/爬取html/staff/channels_313.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_440.html](D:/爬取html/staff/channels_440.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_454.html](D:/爬取html/staff/channels_454.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_466.html](D:/爬取html/staff/channels_466.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_469.html](D:/爬取html/staff/channels_469.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_485.html](D:/爬取html/staff/channels_485.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_486.html](D:/爬取html/staff/channels_486.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_490.html](D:/爬取html/staff/channels_490.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_557.html](D:/爬取html/staff/channels_557.html) | 管理员端-基础数据 | 医生管理页 | 直接匹配 |
| [staff/channels_563.html](D:/爬取html/staff/channels_563.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_586.html](D:/爬取html/staff/channels_586.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_942.html](D:/爬取html/staff/channels_942.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_948.html](D:/爬取html/staff/channels_948.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_954.html](D:/爬取html/staff/channels_954.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_960.html](D:/爬取html/staff/channels_960.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_966.html](D:/爬取html/staff/channels_966.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_972.html](D:/爬取html/staff/channels_972.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_978.html](D:/爬取html/staff/channels_978.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_984.html](D:/爬取html/staff/channels_984.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_990.html](D:/爬取html/staff/channels_990.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/channels_996.html](D:/爬取html/staff/channels_996.html) | 医生端-接诊、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/Content_205360719.html](D:/爬取html/staff/Content_205360719.html) | 医生端-接诊、医生端-AI辅助、医生端-历史查看、管理员端-首页、管理员端-AI与知识、管理员端-配置监控 | 问诊记录录入页、AI 病历生成页、处方开具页、AI 处方审核结果页、历史病历查看页、管理端首页、AI 调用日志页、系统配置页 | 直接匹配 |
| [staff/contents_109_9156.html](D:/爬取html/staff/contents_109_9156.html) | 医生端-接诊、医生端-历史查看 | 扩展参考 | 推断用途 |
| [staff/contents_138_17617.html](D:/爬取html/staff/contents_138_17617.html) | 医生端-接诊、医生端-历史查看 | 扩展参考 | 推断用途 |
| [staff/contents_1423_50696.html](D:/爬取html/staff/contents_1423_50696.html) | 医生端-接诊、医生端-历史查看 | 扩展参考 | 推断用途 |
| [staff/contents_333_10137.html](D:/爬取html/staff/contents_333_10137.html) | 医生端-接诊、医生端-历史查看 | 扩展参考 | 推断用途 |
| [staff/contents_456_41910.html](D:/爬取html/staff/contents_456_41910.html) | 医生端-接诊、医生端-历史查看 | 扩展参考 | 推断用途 |
| [staff/DeptNav_Index.html](D:/爬取html/staff/DeptNav_Index.html) | 医生端-接诊、医生端-历史查看、管理员端-基础数据、管理员端-AI与知识、管理员端-配置监控 | 问诊记录录入页、历史病历查看页、科室管理页、AI 调用日志页、系统配置页 | 直接匹配 |
| [staff/DeptNav_Index_type_patient.html](D:/爬取html/staff/DeptNav_Index_type_patient.html) | 患者端-问诊分诊、管理员端-基础数据、管理员端-AI与知识、管理员端-配置监控 | 分诊结果页、科室/医生推荐页、科室管理页、AI 调用日志页、系统配置页、AI 分诊台页 | 直接匹配 |
| [staff/Edu_Index_type_patient.html](D:/爬取html/staff/Edu_Index_type_patient.html) | 医生端-教学评估 | 实习生/规培生评估页 | 直接匹配 |
| [staff/History_Cultural.html](D:/爬取html/staff/History_Cultural.html) | 医生端-接诊 | 患者详情页 | 直接匹配 |
| [staff/History_Cultural_type_patient.html](D:/爬取html/staff/History_Cultural_type_patient.html) | 医生端-接诊 | 患者详情页 | 直接匹配 |
| [staff/HospitalOverview_index.html](D:/爬取html/staff/HospitalOverview_index.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/HospitalOverview_index_type_patient.html](D:/爬取html/staff/HospitalOverview_index_type_patient.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/index.html](D:/爬取html/staff/index.html) | 医生端-认证、医生端-工作台、医生端-接诊、医生端-AI辅助、医生端-历史查看、医生端-教学评估、管理员端-认证、管理员端-基础数据 | 医生登录页、医生工作台首页、今日挂号患者列表页、患者详情页、问诊记录录入页、AI 病历生成页、处方开具页、AI 处方审核结果页、历史病历查看页、实习生/规培生评估页、管理员登录页、医生管理页 | 直接匹配 |
| [staff/index_2.html](D:/爬取html/staff/index_2.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/MedicalCenter_InsuranceService.html](D:/爬取html/staff/MedicalCenter_InsuranceService.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/MedicalGuide_DeptNav.html](D:/爬取html/staff/MedicalGuide_DeptNav.html) | 医生端-接诊、管理员端-基础数据、管理员端-AI与知识 | 患者详情页、医生管理页、AI 分诊台页 | 直接匹配 |
| [staff/MedicalServi_HospitalNav.Html](D:/爬取html/staff/MedicalServi_HospitalNav.Html) | 医生端-AI辅助、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/MedicalService_Center.html](D:/爬取html/staff/MedicalService_Center.html) | 医生端-AI辅助、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/MedicalService_guide.html](D:/爬取html/staff/MedicalService_guide.html) | 患者端-挂号、医生端-接诊、管理员端-基础数据 | 在线挂号页、今日挂号患者列表页、排班管理页 | 直接匹配 |
| [staff/MedicalService_guide_type_patient.html](D:/爬取html/staff/MedicalService_guide_type_patient.html) | 患者端-挂号、医生端-接诊、管理员端-基础数据、管理员端-AI与知识 | 在线挂号页、我的挂号记录页、今日挂号患者列表页、排班管理页、AI 分诊台页 | 直接匹配 |
| [staff/MedicalService_HospitalizationNotice.html](D:/爬取html/staff/MedicalService_HospitalizationNotice.html) | 管理员端-配置监控 | 系统监控页 | 直接匹配 |
| [staff/MedicalService_OutpatientNotice.html](D:/爬取html/staff/MedicalService_OutpatientNotice.html) | 患者端-首页、患者端-挂号 | 患者首页、挂号详情页 | 直接匹配 |
| [staff/MedicalService_Rule.html](D:/爬取html/staff/MedicalService_Rule.html) | 医生端-AI辅助、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/MedicalService_Science.html](D:/爬取html/staff/MedicalService_Science.html) | 管理员端-AI与知识 | 知识库管理页 | 直接匹配 |
| [staff/MedicalService_selfmedicine.html](D:/爬取html/staff/MedicalService_selfmedicine.html) | 医生端-AI辅助、管理员端-基础数据 | 处方开具页、药品管理页 | 直接匹配 |
| [staff/MedicalService_Volunteer_.html](D:/爬取html/staff/MedicalService_Volunteer_.html) | 医生端-AI辅助、管理员端-基础数据 | 扩展参考 | 推断用途 |
| [staff/Notice_20260120_57748.html](D:/爬取html/staff/Notice_20260120_57748.html) | 管理员端-配置监控 | 扩展参考 | 推断用途 |
| [staff/Notice_20260205_57804.html](D:/爬取html/staff/Notice_20260205_57804.html) | 医生端-AI辅助 | AI 病历生成页、AI 处方审核结果页 | 直接匹配 |
| [staff/public.html](D:/爬取html/staff/public.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/Science_index.html](D:/爬取html/staff/Science_index.html) | 管理员端-AI与知识 | 知识库管理页 | 直接匹配 |
| [staff/Science_index_type_patient.html](D:/爬取html/staff/Science_index_type_patient.html) | 管理员端-AI与知识 | 知识库管理页 | 直接匹配 |
| [staff/science_major.html](D:/爬取html/staff/science_major.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/Science_platform.html](D:/爬取html/staff/Science_platform.html) | 医生端-工作台、管理员端-首页 | 医生工作台首页、管理端首页 | 直接匹配 |
| [staff/staff_db.html](D:/爬取html/staff/staff_db.html) | 医生端-认证、医生端-工作台、医生端-接诊、医生端-AI辅助、医生端-历史查看、管理员端-认证、管理员端-首页、管理员端-基础数据、管理员端-AI与知识、管理员端-配置监控 | 医生登录页、医生工作台首页、患者详情页、问诊记录录入页、AI 病历生成页、处方开具页、AI 处方审核结果页、历史病历查看页、管理员登录页、管理端首页、用户管理页、医生管理页、排班管理页、药品管理页、AI 调用日志页、系统配置页、系统监控页 | 直接匹配 |
| [staff/TjhNews_20260615_58556.html](D:/爬取html/staff/TjhNews_20260615_58556.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/TjhNews_20260615_58557.html](D:/爬取html/staff/TjhNews_20260615_58557.html) | 医生端-教学评估 | 实习生/规培生评估页 | 直接匹配 |
| [staff/TjhNews_index.html](D:/爬取html/staff/TjhNews_index.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/TjhNews_index_type_patient.html](D:/爬取html/staff/TjhNews_index_type_patient.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/TjhNews_MediaFocus.html](D:/爬取html/staff/TjhNews_MediaFocus.html) | 医生端参考 | 扩展参考 | 推断用途 |
| [staff/TjhNews_Notice.html](D:/爬取html/staff/TjhNews_Notice.html) | 管理员端-配置监控 | 系统监控页 | 直接匹配 |
| [staff/Tutor_TutorList.html](D:/爬取html/staff/Tutor_TutorList.html) | 医生端-接诊、管理员端-基础数据 | 今日挂号患者列表页、用户管理页、医生管理页 | 直接匹配 |
| [staff/Volunteer_Join.html](D:/爬取html/staff/Volunteer_Join.html) | 医生端参考 | 扩展参考 | 推断用途 |

- 同一文件如果被多个页面复用，标签会并列显示。
- 这里的标签是“适合用在哪里”，不是硬性唯一归属。
- 没有直接匹配到目标页面的文件，仍会给出推断用途，便于你后续二次取材。