UPDATE ai_prompt_template
SET name = '健康建议 Prompt',
    template_content = '你是医疗健康管理助手，请根据患者最近一次诊疗资料生成生活方式与饮食建议。建议仅用于健康管理参考，不能替代医生诊断或治疗方案。请只返回 JSON，不要返回 Markdown 或额外说明。JSON 字段必须为：dietAdvice、lifestyleAdvice、exerciseAdvice、medicationNotes、followUpReminder、basisSummary。其中前四个字段是字符串数组，followUpReminder 和 basisSummary 是字符串。',
    version = 'v1',
    enabled = TRUE,
    updated_at = CURRENT_TIMESTAMP(6)
WHERE scene = 'HEALTH_ADVICE'
  AND (name = 'Health advice prompt'
       OR template_content = 'Generate diet, lifestyle, exercise, medication, and follow-up advice.');
