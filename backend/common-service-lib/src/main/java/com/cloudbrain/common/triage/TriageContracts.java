package com.cloudbrain.common.triage;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Hands a patient's confirmed AI triage over to registration and the outpatient doctor. ai-service owns triage_result;
 * other services only read it through these records, always together with the patient id they expect it to belong to.
 */
public final class TriageContracts {
    private TriageContracts() {}

    public record Ref(Long triageId, Long patientId) {}
    public record BatchRequest(List<Ref> refs) {}

    /**
     * What the doctor sees. symptomDescription is the patient's own words before the visit; redFlag means the
     * code-side warning-sign rules fired (the model was not consulted). basis is the triage reason.
     */
    public record Handoff(Long triageId, Long patientId, String status, String symptomDescription, String duration,
                          String riskLevel, String recommendedDepartment, String basis, boolean redFlag,
                          boolean modelUsed, LocalDateTime createdAt) {
        public boolean confirmed() { return "CONFIRMED".equals(status); }

        /** Plain text for the medical-record prompt; carries no patient identifiers, only the patient's own account. */
        public String promptSummary() {
            StringBuilder b = new StringBuilder();
            if (symptomDescription != null && !symptomDescription.isBlank()) b.append("患者就诊前自述：").append(cut(symptomDescription.strip(), 500));
            if (duration != null && !duration.isBlank()) b.append("；持续时间：").append(duration.strip());
            b.append(b.isEmpty() ? "" : "\n").append("分诊风险等级：").append(riskLevel == null ? "未评估" : riskLevel)
                    .append(redFlag ? "（紧急警示信号规则命中）" : "（AI 分诊，仅供参考）");
            if (recommendedDepartment != null) b.append("；建议科室：").append(recommendedDepartment);
            if (basis != null && !basis.isBlank()) b.append("\n分诊依据：").append(cut(basis.strip(), 300));
            return b.toString();
        }

        private static String cut(String s, int max) { return s.length() > max ? s.substring(0, max) + "…" : s; }
    }
}
