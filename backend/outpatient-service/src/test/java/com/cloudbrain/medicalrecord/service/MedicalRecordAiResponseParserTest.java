package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class MedicalRecordAiResponseParserTest {

    private MedicalRecordAiResponseParser parser;

    @BeforeEach
    void setUp() {
        parser = new MedicalRecordAiResponseParser(new ObjectMapper());
    }

    @Test
    void parseValidJson() {
        String json = """
                {"chiefComplaint": "头痛3天", "presentIllness": "持续头痛", "pastHistory": "无",
                 "physicalExam": "T 36.5℃", "diagnosis": "偏头痛", "treatmentAdvice": "休息"}
                """;
        Optional<MedicalRecordDraftResponse> result = parser.parse(json, 1L, 2L, 3L, "张三", 30, "男");

        assertThat(result).isPresent();
        assertThat(result.get().chiefComplaint()).isEqualTo("头痛3天");
        assertThat(result.get().diagnosis()).isEqualTo("偏头痛");
        assertThat(result.get().patientName()).isEqualTo("张三");
        assertThat(result.get().modelUsed()).isTrue();
        assertThat(result.get().mockUsed()).isFalse();
    }

    @Test
    void parseJsonInsideMarkdownFence() {
        String response = """
                ```json
                {"chiefComplaint": "发热", "presentIllness": "38.5℃", "pastHistory": "",
                 "physicalExam": "", "diagnosis": "上呼吸道感染", "treatmentAdvice": "多喝水"}
                ```
                """;
        Optional<MedicalRecordDraftResponse> result = parser.parse(response, 1L, 1L, 1L, "李四", 25, "女");
        assertThat(result).isPresent();
        assertThat(result.get().diagnosis()).isEqualTo("上呼吸道感染");
    }

    @Test
    void parseWithOnlyRequiredFields() {
        String json = """
                {"chiefComplaint": "腹痛", "diagnosis": "肠胃炎"}
                """;
        Optional<MedicalRecordDraftResponse> result = parser.parse(json, 1L, 1L, 1L, "王五", 40, "男");
        assertThat(result).isPresent();
    }

    @Test
    void parseMissingChiefComplaintReturnsEmpty() {
        String json = """
                {"presentIllness": "持续头痛", "diagnosis": "偏头痛"}
                """;
        assertThat(parser.parse(json, 1L, 1L, 1L, "赵六", 35, "男")).isEmpty();
    }

    @Test
    void parseMissingDiagnosisReturnsEmpty() {
        String json = """
                {"chiefComplaint": "头痛"}
                """;
        assertThat(parser.parse(json, 1L, 1L, 1L, "赵六", 35, "男")).isEmpty();
    }

    @Test
    void parseEmptyReturnsEmpty() {
        assertThat(parser.parse("", 1L, 1L, 1L, "test", 20, "男")).isEmpty();
    }

    @Test
    void parseNullReturnsEmpty() {
        assertThat(parser.parse(null, 1L, 1L, 1L, "test", 20, "男")).isEmpty();
    }

    @Test
    void parseInvalidJsonReturnsEmpty() {
        assertThat(parser.parse("not json at all", 1L, 1L, 1L, "test", 20, "男")).isEmpty();
    }

    @Test
    void parseWithExtraFields() {
        String json = """
                {"chiefComplaint": "头痛", "diagnosis": "偏头痛", "extraField": "ignored"}
                """;
        assertThat(parser.parse(json, 1L, 1L, 1L, "张三", 30, "男")).isPresent();
    }

    @Test
    void parseTextWithPrefixBeforeJson() {
        String text = "根据分析，建议病历如下：{\"chiefComplaint\":\"咳嗽\",\"diagnosis\":\"支气管炎\"}";
        Optional<MedicalRecordDraftResponse> result = parser.parse(text, 1L, 1L, 1L, "李四", 28, "女");
        assertThat(result).isPresent();
        assertThat(result.get().chiefComplaint()).isEqualTo("咳嗽");
    }

    @Test
    void parseWithBlankChiefComplaintReturnsEmpty() {
        String json = """
                {"chiefComplaint": "", "diagnosis": "偏头痛"}
                """;
        assertThat(parser.parse(json, 1L, 1L, 1L, "test", 20, "男")).isEmpty();
    }
}
