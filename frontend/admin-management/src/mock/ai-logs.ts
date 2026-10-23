// ─── AI 调用日志 ───
export const mockAiLogs = [
  { id: 'log-001', module: '智能分诊', role: '患者', summary: '头痛伴呕吐，分诊至神经内科', status: 'success', duration: '1.2s', isMock: false, error: '-', time: '2026-06-16 09:15:23' },
  { id: 'log-002', module: 'AI 辅助诊断', role: '医生', summary: '分析头部 CT 影像，提示左侧基底节区高密度灶', status: 'success', duration: '3.8s', isMock: false, error: '-', time: '2026-06-16 09:20:45' },
  { id: 'log-003', module: '处方审核', role: '医生', summary: '审核处方：甘露醇+氨甲环酸，无相互作用', status: 'success', duration: '0.9s', isMock: false, error: '-', time: '2026-06-16 09:22:10' },
  { id: 'log-004', module: '智能病历生成', role: '医生', summary: '生成结构化学病历', status: 'success', duration: '2.1s', isMock: true, error: '-', time: '2026-06-16 08:30:00' },
  { id: 'log-005', module: '智能分诊', role: '患者', summary: '胸痛伴呼吸困难，分诊至心血管内科', status: 'failed', duration: '5.2s', isMock: false, error: 'API 超时，已降级至规则引擎', time: '2026-06-16 08:05:12' },
  { id: 'log-006', module: '处方审核', role: '医生', summary: '审核处方：阿替普酶 50mg，符合溶栓标准', status: 'success', duration: '1.5s', isMock: false, error: '-', time: '2026-06-16 07:55:33' },
  { id: 'log-007', module: '风险预警', role: '系统', summary: '患者王建国风险评估：高风险 (85%)', status: 'success', duration: '0.8s', isMock: false, error: '-', time: '2026-06-16 07:30:18' },
  { id: 'log-008', module: '智能分诊', role: '患者', summary: '右侧肢体麻木 3 天，分诊至神经内科', status: 'success', duration: '1.1s', isMock: true, error: '-', time: '2026-06-16 07:10:05' },
  { id: 'log-009', module: 'AI 辅助诊断', role: '医生', summary: '分析脑 MRI 影像，提示腔隙性脑梗死灶', status: 'failed', duration: '8.5s', isMock: false, error: '模型服务不可用 (503)', time: '2026-06-15 17:20:45' },
  { id: 'log-010', module: '风险预警', role: '系统', summary: '批量处方风险扫描：共扫描 45 份处方', status: 'success', duration: '4.2s', isMock: false, error: '-', time: '2026-06-15 16:00:00' },
  { id: 'log-011', module: '智能病历生成', role: '医生', summary: '生成出院小结', status: 'success', duration: '3.0s', isMock: false, error: '-', time: '2026-06-15 14:25:33' },
  { id: 'log-012', module: 'AI 辅助诊断', role: '医生', summary: '分析心电图，提示窦性心律 ST-T 改变', status: 'success', duration: '2.5s', isMock: true, error: '-', time: '2026-06-15 10:10:00' },
]

