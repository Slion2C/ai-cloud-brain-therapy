# 权威知识来源接入契约

项目接入的是“可核对的官方页面或官方文件”，不是任意网页爬虫。来源按下面路线进入知识库：

```text
部署配置 HTTPS 来源
        ↓
定期检查 / 立即检查
        ↓
读取页面或文件（HTML、纯文本、Markdown、PDF、Word、Excel、RTF）
        ↓
抽取正文、规范化、SHA-256 去重
        ↓
生成变更候选和 AI 摘要（摘要只辅助阅读）
        ↓
管理员核对原文、版本、适用范围、变更内容
        ↓
审核通过后写入 RAG 并同步向量
```

## 数据源要求

1. 必须是官方机构、专业学会、法规发布机构或项目管理员明确批准的来源；优先使用官方域名，不接入转载站、论坛、个人博客或搜索结果页。
2. 必须使用 HTTPS，URL 不得带账号、密码或临时令牌；页面、API 或文件应能在不登录、不验证码的情况下直接返回 200。
3. 配置的 URL 必须是稳定的内容页、API 查询地址或文件直链，不能是需要点击后才能生成内容的搜索页、无限滚动列表或带一次性参数的下载链接。
4. 内容必须返回可识别文字。支持 `text/plain`、`text/markdown`、`text/html`、`text/csv`、JSON、XML、PDF、Word、Excel 和 RTF；扫描 PDF、纯图片、加密文件先 OCR／解密。
5. 来源应能提供标题、发布日期／版本号、适用范围和正文。缺少版本或适用范围时，仍可作为候选提醒，但发布前必须由人工补齐并记录在审核说明中。
6. 单次读取不超过 20MB，抽取正文不超过 30000 字。大型站点应拆成具体指南或文件来源，不能把整站首页当作医学知识库。
7. 由管理员确认来源的访问许可、版权和使用范围。系统只保存抓取正文、来源 URL、摘要和审核记录，不绕过登录、验证码或访问控制。

医学来源还必须在配置时选择实际目标场景（例如 `EXAM_HEAD_CT`、`LAB_CBC`）和文档类型，并填写检索关键词；腹部超声必须包含 `organ:` 标签。否则内容即使审核通过，也不会进入对应检查／检验 RAG 检索范围。

对于数据集或 API，还必须记录许可协议、数据字典、字段单位、时间范围、更新频率和脱敏声明；含有患者姓名、身份证号、联系方式、原始影像或其他可识别健康信息的资源不得直接导入。

## 推荐来源

- 中国疾控中心：疾病预防和公共卫生信息
- WHO Fact Sheets：国际公共卫生和疾病事实表
- NICE Guidelines：循证指南和临床建议
- WHO GHO OData：可下载的全球卫生指标 JSON 数据
- ClinicalTrials.gov API：临床研究登记 JSON 数据
- Europe PMC API：开放文献元数据和摘要 JSON 数据
- 国家卫生健康委、国家药监局：适合人工核对的政策、规范和监管文件；如自动访问被拦截，应下载官方文件后走知识库上传流程

权威来源只生成“待审核”候选，不能自动发布。审核通过后，系统使用同一套 RAG 文档导入和向量同步流程。

可用于联调的公开直链示例：

- WHO GHO OData：`https://ghoapi.azureedge.net/api/WHOSIS_000001?$top=1`
- ClinicalTrials.gov：`https://clinicaltrials.gov/api/v2/studies?query.term=brain%20tumor&pageSize=1&format=json`
- Europe PMC：`https://www.ebi.ac.uk/europepmc/webservices/rest/search?query=brain%20tumour%20OPEN_ACCESS:Y&format=json&pageSize=1`

这些示例是结构化数据联调入口，不等于已经审核为本项目的医学知识；导入前仍需确认数据字典、时间范围、许可和目标场景。
