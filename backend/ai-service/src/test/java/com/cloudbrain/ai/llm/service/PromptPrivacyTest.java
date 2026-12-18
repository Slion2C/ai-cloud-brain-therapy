package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import com.cloudbrain.ai.internal.service.MedicalRecordPromptBuilder;
import com.cloudbrain.ai.internal.service.PrescriptionReviewPromptBuilder;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.clinicalai.service.ClinicalResultContext;
import com.cloudbrain.clinicalai.service.ClinicalResultPromptBuilder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What goes to the external model: no patient name, and identifiers typed into free text are masked. */
class PromptPrivacyTest {

    final AiPromptTemplateService templates = mock(AiPromptTemplateService.class);

    PromptPrivacyTest() {
        when(templates.getTemplateOrDefault(anyString(), anyString())).thenAnswer(i -> i.getArgument(1));
    }

    @Test
    void redactorMasksPhoneIdCardAndEmail() {
        String out = PromptRedactor.redact("电话13812345678，座机010-87654321，身份证11010119900307123X，邮箱a.b@example.com，体温38.5，血压130/80");
        assertThat(out).doesNotContain("13812345678", "87654321", "11010119900307123X", "a.b@example.com")
                .contains("[电话已隐去]", "[身份证号已隐去]", "[邮箱已隐去]")
                .contains("体温38.5", "血压130/80");
        assertThat(PromptRedactor.redact("+86 138 1234 5678")).isEqualTo("[电话已隐去]");
        // Clinical numbers stay: lab values, dates, order numbers shorter than an ID card.
        assertThat(PromptRedactor.redact("白细胞 12.3 ×10^9/L，2026-09-28 复查，单号 20260928001")).isEqualTo("白细胞 12.3 ×10^9/L，2026-09-28 复查，单号 20260928001");
        assertThat(PromptRedactor.redact(null)).isNull();
    }

    @Test
    void redactorMasksExplicitPatientValuesEvenWithSeparators() {
        String out = PromptRedactor.redact("患者张-三丰，家属称张 三丰昨晚开始不适；备用号 A-001。", List.of("张三丰", "A001"));
        assertThat(out).doesNotContain("张-三丰", "张 三丰", "A-001")
                .contains("[患者信息已隐去]");
    }

    @Test
    void redactorMasksStructuredNameAndRegistrationLabels() {
        String out = PromptRedactor.redact("姓名：张三，患者编号：REG-2026-001；诊断：肺炎");
        assertThat(out).doesNotContain("张三", "REG-2026-001")
                .contains("[患者信息已隐去]")
                .contains("诊断：肺炎");
    }

    @Test
    void redactorMasksAddressCredentialsAndTokens() {
        String out = PromptRedactor.redact("住址：辽宁省沈阳市浑南区某路1号；Access-Token=abc12345678；Bearer zyxwvuts987654321；"
                + "诊断：社区获得性肺炎，体温 38.5℃");
        assertThat(out).doesNotContain("浑南区某路1号", "abc12345678", "zyxwvuts987654321")
                .contains("[地址已隐去]", "[已隐去]", "[令牌已隐去]")
                .contains("诊断：社区获得性肺炎", "体温 38.5℃");
    }

    @Test
    void medicalRecordPromptLeavesOutTheName() {
        String p = new MedicalRecordPromptBuilder(templates).build(new InternalAiMedicalRecordRequest(1L, 2L, 3L, "张三丰", 46, "男",
                "咳嗽两周", "受凉后咳嗽", "高血压", "右下肺湿啰音", "肺炎？", null, null, null, null, null));
        assertThat(p).doesNotContain("张三丰").doesNotContain("姓名").contains("46").contains("咳嗽两周");
    }

    @Test
    void prescriptionReviewPromptLeavesOutTheName() {
        String p = new PrescriptionReviewPromptBuilder(templates).build(new InternalAiPrescriptionCheckRequest(3L, "张三丰", "青霉素", "肺炎",
                List.of(new InternalAiPrescriptionCheckRequest.Item("阿莫西林", "0.5g", "0.5g", "tid", "口服", "21", null))), List.of(), List.of());
        assertThat(p).doesNotContain("张三丰").contains("青霉素").contains("阿莫西林");
    }

    @Test
    void resultInterpretationPromptLeavesOutTheName() {
        String p = new ClinicalResultPromptBuilder(templates).build(new ClinicalResultContext("LAB", "张三丰", 46, "男", null, null, null,
                "血常规", "血液", "肺炎", "复查", "白细胞 12.3", "白细胞偏高", "感染可能", List.of(), List.of(), null));
        assertThat(p).doesNotContain("张三丰").contains("46岁").contains("白细胞 12.3");
    }
}
