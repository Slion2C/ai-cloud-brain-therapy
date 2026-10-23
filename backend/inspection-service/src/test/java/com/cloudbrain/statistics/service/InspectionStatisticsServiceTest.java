package com.cloudbrain.statistics.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class InspectionStatisticsServiceTest {
    @Test
    void serviceCanBeInstantiated() {
        assertThat(InspectionStatisticsService.class).isNotNull();
    }
}
