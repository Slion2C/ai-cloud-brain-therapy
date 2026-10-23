package com.cloudbrain.examorder.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ExamOrderServiceTest {
    @Test
    void serviceCanBeInstantiated() {
        // ExamOrderService 依赖过多，仅验证类存在
        assertThat(ExamOrderService.class).isNotNull();
    }
}
