package com.cloudbrain.prescription.service;

import com.cloudbrain.prescription.dto.PrescriptionCheckRequest;
import com.cloudbrain.prescription.dto.PrescriptionCheckResponse;
import com.cloudbrain.prescription.dto.PrescriptionItemRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PrescriptionReviewService 单元测试 — 纯逻辑无外部依赖，可直接 new。
 * 正常/异常/边界三种场景
 *
 * 注意：review 中的过敏匹配逻辑是 normalize(过敏史).contains(normalize(药品名))，
 * "阿莫西林" 不包含 "青霉素"，不会命中过敏高风险。
 */
class PrescriptionReviewServiceTest {

    private PrescriptionReviewService service;

    @BeforeEach
    void setUp() {
        service = new PrescriptionReviewService();
    }

    @Test
    void reviewNoAllergyLowRisk() {
        var request = createRequest("维生素C片");
        PrescriptionCheckResponse response = service.review("", request);
        assertThat(response.riskLevel()).isEqualTo("低风险");
        assertThat(response.allowSubmit()).isTrue();
    }

    @Test
    void reviewAllergyMatchHighRisk() {
        // "青霉素过敏" 包含 "青霉素"，命中第二段检查逻辑
        var request = createRequest("青霉素V钾片");
        PrescriptionCheckResponse response = service.review("青霉素过敏", request);
        assertThat(response.riskLevel()).isEqualTo("高风险");
        assertThat(response.allowSubmit()).isFalse();
        assertThat(response.interactions()).isNotEmpty();
    }

    @Test
    void reviewDrugNameContainsAllergyHighRisk() {
        var request = createRequest("青霉素V钾片");
        PrescriptionCheckResponse response = service.review("青霉素", request);
        assertThat(response.riskLevel()).isEqualTo("高风险");
    }

    @Test
    void reviewMannitolAndTranexamicMidRisk() {
        var request = new PrescriptionCheckRequest(1L, 1L, "诊断", List.of(
                new PrescriptionItemRequest("甘露醇注射液", "250ml", "250ml", "每日1次", "静滴", "1瓶", ""),
                new PrescriptionItemRequest("氨甲环酸注射液", "5ml:0.5g", "0.5g", "每日1次", "静注", "1支", "")
        ));
        PrescriptionCheckResponse response = service.review("", request);
        assertThat(response.riskLevel()).isEqualTo("中风险");
        assertThat(response.allowSubmit()).isTrue();
    }

    @Test
    void reviewNullAllergyIsSafe() {
        var request = createRequest("维生素C");
        assertThat(service.review(null, request).riskLevel()).isEqualTo("低风险");
    }

    @Test
    void reviewMultipleItemsNoInteractions() {
        var request = new PrescriptionCheckRequest(1L, 1L, "感冒", List.of(
                new PrescriptionItemRequest("维生素C", "0.1g", "0.1g", "tid", "口服", "1盒", ""),
                new PrescriptionItemRequest("板蓝根", "10g", "10g", "bid", "口服", "2袋", "")
        ));
        assertThat(service.review("", request).riskLevel()).isEqualTo("低风险");
    }

    private PrescriptionCheckRequest createRequest(String drugName) {
        return new PrescriptionCheckRequest(1L, 1L, "诊断",
                List.of(new PrescriptionItemRequest(drugName, "0.5g", "0.5g", "每日3次", "口服", "2盒", "")));
    }
}
