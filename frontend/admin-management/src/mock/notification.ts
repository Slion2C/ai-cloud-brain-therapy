// ─── 通知模板数据 ───
export const mockNotificationTemplates = [
  { id: 1, name: '挂号成功通知', type: 'registration', channel: 'sms', title: '挂号成功', content: '您已成功挂号【{department}】{doctor}医生，就诊时间：{time}，请提前15分钟到达。', enabled: true, updatedAt: '2026-06-20 10:00' },
  { id: 2, name: '检查报告完成通知', type: 'exam_result', channel: 'sms', title: '检查报告已出', content: '您的{examName}检查报告已完成，请登录查看。', enabled: true, updatedAt: '2026-06-20 10:00' },
  { id: 3, name: '处方审核提醒', type: 'prescription_review', channel: 'app', title: '处方待审核', content: '您有一张新处方待审核，患者：{patientName}，请及时处理。', enabled: true, updatedAt: '2026-06-21 14:00' },
  { id: 4, name: 'AI 诊断完成通知', type: 'ai_diagnosis', channel: 'app', title: 'AI 辅助诊断完成', content: '患者{patientName}的AI辅助诊断已完成，请查看。', enabled: true, updatedAt: '2026-06-22 09:00' },
  { id: 5, name: '药品库存预警', type: 'inventory_warning', channel: 'app', title: '药品库存不足', content: '{drugName}当前库存仅剩{stock}，低于预警线，请及时补货。', enabled: false, updatedAt: '2026-06-23 16:00' },
]

// ─── 通知审计数据 ───
export const mockNotificationAudit = [
  { id: 1, templateId: 1, templateName: '挂号成功通知', recipient: '138****1234', channel: 'sms', status: 'sent', sentAt: '2026-06-25 08:30' },
  { id: 2, templateId: 1, templateName: '挂号成功通知', recipient: '139****5678', channel: 'sms', status: 'sent', sentAt: '2026-06-25 08:35' },
  { id: 3, templateId: 3, templateName: '处方审核提醒', recipient: 'doctor-001', channel: 'app', status: 'sent', sentAt: '2026-06-25 09:00' },
  { id: 4, templateId: 4, templateName: 'AI 诊断完成通知', recipient: 'doctor-002', channel: 'app', status: 'failed', sentAt: '2026-06-25 09:15', error: '推送服务超时' },
  { id: 5, templateId: 2, templateName: '检查报告完成通知', recipient: '137****9012', channel: 'sms', status: 'pending', sentAt: '2026-06-25 09:20' },
]

