package com.cloudbrain.config;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.config.AuthProperties;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationFilterTest {
    @Test
    void filterCanBeInstantiated() {
        var properties = new AuthProperties();
        properties.setJwtSecret("test-secret-key-for-unit-test-must-be-32-bytes!");
        var jwtService = new JwtTokenService(properties);
        assertThat(new JwtAuthenticationFilter(jwtService)).isNotNull();
    }
}
