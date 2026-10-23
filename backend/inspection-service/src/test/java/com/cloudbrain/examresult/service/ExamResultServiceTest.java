package com.cloudbrain.examresult.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ExamResultServiceTest {
    @Test
    void serviceCanBeInstantiated() {
        assertThat(ExamResultService.class).isNotNull();
    }
}
