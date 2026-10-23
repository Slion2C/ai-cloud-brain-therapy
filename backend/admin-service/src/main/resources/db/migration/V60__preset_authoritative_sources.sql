-- 预置权威知识更新来源（全部停用）。
-- 这些都是官方公告/资讯的列表页，抓取到的是公告标题列表，只用于发现变化；
-- 每次变化仍生成待审核候选，由管理员对照原文审核后才入库，不会自动发布。
-- 启用前请管理员确认：网站使用条款允许程序访问、抓取频率可接受、指定负责审核的人员。
-- 2026-10-01 核实：以下 URL 以 HTTPS 直接返回 200 和正文。
-- 国家卫健委（www.nhc.gov.cn，返回 412）、中国疾控中心（www.chinacdc.cn，返回 445）、
-- 器审中心（www.cmde.org.cn，返回 202 挑战页）对程序访问有拦截，未预置；需要时由管理员人工下载文件后上传知识库。
-- source_key 与 KnowledgeUpdateService 对直接 URL 的生成规则一致：'url-' + sha256(url) 前 24 位。

INSERT IGNORE INTO knowledge_update_source
  (id, title, kind, source_key, source_url, category, target_scene, document_type, keywords, enabled, auto_publish, interval_hours, next_run_at, created_by)
VALUES
  ('preset-nmpa-drug-notice', '国家药监局·药品公告通告（预置，待授权启用）', 'EXTERNAL', 'url-8583989079d6b7bd78601e3a',
   'https://www.nmpa.gov.cn/yaopin/ypggtg/index.html', 'MEDICAL', 'GENERAL', 'WORKFLOW_POLICY', '国家药监局;药品公告;说明书修订', FALSE, FALSE, 168, CURRENT_TIMESTAMP(6), 0),
  ('preset-nmpa-notice', '国家药监局·公告通告（预置，待授权启用）', 'EXTERNAL', 'url-6cc1796770da8b20a19a230b',
   'https://www.nmpa.gov.cn/xxgk/ggtg/index.html', 'MEDICAL', 'GENERAL', 'WORKFLOW_POLICY', '国家药监局;公告通告', FALSE, FALSE, 168, CURRENT_TIMESTAMP(6), 0),
  ('preset-nhsa-policy', '国家医保局·政策与动态（预置，待授权启用）', 'EXTERNAL', 'url-d30d6230827c10c5a83af6dd',
   'https://www.nhsa.gov.cn/col/col147/index.html', 'OPERATIONS', 'MANAGEMENT', 'WORKFLOW_POLICY', '国家医保局;医保政策', FALSE, FALSE, 168, CURRENT_TIMESTAMP(6), 0),
  ('preset-who-fact-sheets', 'WHO Fact sheets（预置，待授权启用）', 'EXTERNAL', 'url-3bee5f7f602238aedd6e367d',
   'https://www.who.int/news-room/fact-sheets', 'MEDICAL', 'GENERAL', 'GUIDELINE', 'WHO;fact sheet', FALSE, FALSE, 168, CURRENT_TIMESTAMP(6), 0);
