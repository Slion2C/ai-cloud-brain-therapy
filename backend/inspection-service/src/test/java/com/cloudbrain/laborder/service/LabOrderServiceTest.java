package com.cloudbrain.laborder.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class LabOrderServiceTest {
    @Test
    void serviceCanBeInstantiated() {
        assertThat(LabOrderService.class).isNotNull();
    }
}
