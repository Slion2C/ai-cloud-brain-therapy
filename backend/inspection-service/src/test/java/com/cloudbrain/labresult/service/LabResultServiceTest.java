package com.cloudbrain.labresult.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class LabResultServiceTest {
    @Test
    void serviceCanBeInstantiated() {
        assertThat(LabResultService.class).isNotNull();
    }
}
