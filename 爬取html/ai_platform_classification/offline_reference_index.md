# TJH 本地离线参考页面索引

- 保留 HTML：43 个
- 本地 CSS：201 个
- 本地 JS：252 个
- 筛选原则：仅保留入口、就医流程、科室导航、门诊/住院说明、员工入口、平台/列表模板；删除医院历史、文化、概况、英语/德语等页面。

## 大类操作分支

```mermaid
flowchart LR
  A[主页/入口] --> B[患者端/就医流程]
  A --> C[医生端/员工入口]
  B --> B1[门诊须知/预约挂号]
  B --> B2[科室导航/科室列表]
  B --> B3[自助服务/住院说明]
  C --> C1[员工入口/办公模板]
  C --> C2[科研平台/人员列表]
```

## 小类页面与 CSS/JS 应用

### 主页/公众端参考

| 用途标签 | HTML 绝对链接 | 对应资源目录 | CSS 引用 | JS 引用 |
|---|---|---|---:|---:|
| 具体说明页模板 | [Content_205360719.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/Content_205360719.html) | `../public/_assets/Content_205360719/` | 20 | 9 |
| 科室列表 | [DeptNav_Index.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/DeptNav_Index.html) | `../public/_assets/DeptNav_Index/` | 11 | 6 |
| 入口/首页参考 | [index.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/index.html) | `../public/_assets/index/` | 15 | 8 |
| 科室导航 | [MedicalGuide_DeptNav.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/MedicalGuide_DeptNav.html) | `../public/_assets/MedicalGuide_DeptNav/` | 11 | 6 |
| 中心/平台入口 | [MedicalService_Center.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/MedicalService_Center.html) | `../public/_assets/MedicalService_Center/` | 14 | 7 |
| 就医指南 | [MedicalService_guide.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/MedicalService_guide.html) | `../public/_assets/MedicalService_guide/` | 12 | 7 |
| 门诊须知/预约挂号参考 | [MedicalService_OutpatientNotice.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/MedicalService_OutpatientNotice.html) | `../public/_assets/MedicalService_OutpatientNotice/` | 14 | 7 |
| 科研/教学入口 | [MedicalService_Science.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/MedicalService_Science.html) | `../public/_assets/MedicalService_Science/` | 12 | 7 |
| 自助服务/便民流程 | [MedicalService_selfmedicine.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/MedicalService_selfmedicine.html) | `../public/_assets/MedicalService_selfmedicine/` | 13 | 6 |
| 官网根入口参考 | [root.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/root.html) | `../public/_assets/root/` | 8 | 5 |
| 通知公告列表模板 | [TjhNews_Notice.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/public/TjhNews_Notice.html) | `../public/_assets/TjhNews_Notice/` | 14 | 7 |

### 患者端/就医指南参考

| 用途标签 | HTML 绝对链接 | 对应资源目录 | CSS 引用 | JS 引用 |
|---|---|---|---:|---:|
| 具体说明页模板 | [Content_205360719.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/Content_205360719.html) | `../medical_guide/_assets/Content_205360719/` | 20 | 9 |
| 科室列表 | [DeptNav_Index.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/DeptNav_Index.html) | `../medical_guide/_assets/DeptNav_Index/` | 11 | 6 |
| 患者版科室列表 | [DeptNav_Index_type_patient.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/DeptNav_Index_type_patient.html) | `../medical_guide/_assets/DeptNav_Index_type_patient/` | 11 | 6 |
| 入口/首页参考 | [index.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/index.html) | `../medical_guide/_assets/index/` | 18 | 9 |
| 科室导航 | [MedicalGuide_DeptNav.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/MedicalGuide_DeptNav.html) | `../medical_guide/_assets/MedicalGuide_DeptNav/` | 11 | 6 |
| 中心/平台入口 | [MedicalService_Center.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/MedicalService_Center.html) | `../medical_guide/_assets/MedicalService_Center/` | 14 | 7 |
| 就医指南 | [MedicalService_guide.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/MedicalService_guide.html) | `../medical_guide/_assets/MedicalService_guide/` | 12 | 7 |
| 患者版就医指南 | [MedicalService_guide_type_patient.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/MedicalService_guide_type_patient.html) | `../medical_guide/_assets/MedicalService_guide_type_patient/` | 12 | 7 |
| 门诊须知/预约挂号参考 | [MedicalService_OutpatientNotice.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/MedicalService_OutpatientNotice.html) | `../medical_guide/_assets/MedicalService_OutpatientNotice/` | 14 | 7 |
| 科研/教学入口 | [MedicalService_Science.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/MedicalService_Science.html) | `../medical_guide/_assets/MedicalService_Science/` | 12 | 7 |
| 自助服务/便民流程 | [MedicalService_selfmedicine.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/MedicalService_selfmedicine.html) | `../medical_guide/_assets/MedicalService_selfmedicine/` | 13 | 6 |
| 公众入口切换 | [public.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/public.html) | `../medical_guide/_assets/public/` | 15 | 9 |
| 科研平台入口 | [Science_platform.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/Science_platform.html) | `../medical_guide/_assets/Science_platform/` | 14 | 6 |
| 职工入口切换 | [staff.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/staff.html) | `../medical_guide/_assets/staff/` | 17 | 8 |
| 通知公告列表模板 | [TjhNews_Notice.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/medical_guide/TjhNews_Notice.html) | `../medical_guide/_assets/TjhNews_Notice/` | 14 | 7 |

### 医生端/员工端参考

| 用途标签 | HTML 绝对链接 | 对应资源目录 | CSS 引用 | JS 引用 |
|---|---|---|---:|---:|
| 具体说明页模板 | [Content_205360719.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/Content_205360719.html) | `../staff/_assets/Content_205360719/` | 20 | 9 |
| 科室列表 | [DeptNav_Index.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/DeptNav_Index.html) | `../staff/_assets/DeptNav_Index/` | 11 | 6 |
| 患者版科室列表 | [DeptNav_Index_type_patient.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/DeptNav_Index_type_patient.html) | `../staff/_assets/DeptNav_Index_type_patient/` | 11 | 6 |
| 入口/首页参考 | [index.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/index.html) | `../staff/_assets/index/` | 17 | 8 |
| 科室导航 | [MedicalGuide_DeptNav.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/MedicalGuide_DeptNav.html) | `../staff/_assets/MedicalGuide_DeptNav/` | 11 | 6 |
| 就医指南 | [MedicalService_guide.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/MedicalService_guide.html) | `../staff/_assets/MedicalService_guide/` | 12 | 7 |
| 患者版就医指南 | [MedicalService_guide_type_patient.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/MedicalService_guide_type_patient.html) | `../staff/_assets/MedicalService_guide_type_patient/` | 12 | 7 |
| 住院须知 | [MedicalService_HospitalizationNotice.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/MedicalService_HospitalizationNotice.html) | `../staff/_assets/MedicalService_HospitalizationNotice/` | 14 | 8 |
| 门诊须知/预约挂号参考 | [MedicalService_OutpatientNotice.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/MedicalService_OutpatientNotice.html) | `../staff/_assets/MedicalService_OutpatientNotice/` | 14 | 7 |
| 科研/教学入口 | [MedicalService_Science.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/MedicalService_Science.html) | `../staff/_assets/MedicalService_Science/` | 12 | 7 |
| 自助服务/便民流程 | [MedicalService_selfmedicine.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/MedicalService_selfmedicine.html) | `../staff/_assets/MedicalService_selfmedicine/` | 13 | 6 |
| 科研栏目页 | [Science_index.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/Science_index.html) | `../staff/_assets/Science_index/` | 13 | 7 |
| 患者版科研栏目页 | [Science_index_type_patient.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/Science_index_type_patient.html) | `../staff/_assets/Science_index_type_patient/` | 13 | 7 |
| 科研平台入口 | [Science_platform.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/Science_platform.html) | `../staff/_assets/Science_platform/` | 14 | 6 |
| 员工办公入口 | [staff_db.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/staff_db.html) | `../staff/_assets/staff_db/` | 12 | 6 |
| 通知公告列表模板 | [TjhNews_Notice.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/TjhNews_Notice.html) | `../staff/_assets/TjhNews_Notice/` | 14 | 7 |
| 导师/人员列表模板 | [Tutor_TutorList.html](file:///C:/Users/21254/Desktop/ai-cloud-brain-therapy/%E7%88%AC%E5%8F%96html/staff/Tutor_TutorList.html) | `../staff/_assets/Tutor_TutorList/` | 11 | 6 |

## 资源说明

- 索引里的 HTML 链接已改为本地绝对 `file:///C:/...`，便于在浏览器或 Markdown 预览里直接点击跳转。
- 页面内部的 `/xxx` 和 `https://www.tjh.com.cn/xxx` 站内跳转已改为本地相对跳转；被筛掉的页面统一指向 `#`，避免跳到不存在路径。
- 每个页面的局部资源放在：`public/_assets/`、`medical_guide/_assets/`、`staff/_assets/`。
- 补充共享 CSS/JS 放在：`_shared_assets/css/` 和 `_shared_assets/js/`。
