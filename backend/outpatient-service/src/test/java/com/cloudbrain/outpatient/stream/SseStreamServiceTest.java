package com.cloudbrain.outpatient.stream;

import com.cloudbrain.common.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class SseStreamServiceTest {

    private SseStreamService service;

    @BeforeEach
    void setUp() {
        service = new SseStreamService(new ObjectMapper());
    }

    @Test
    void streamReturnsStreamingResponseBody() {
        var result = service.stream(() -> "test", content -> content);
        assertThat(result).isNotNull();
    }

    @Test
    void streamWithNullSupplier() {
        var result = service.stream(() -> null, content -> "");
        assertThat(result).isNotNull();
    }

    @Test
    void streamErrorRedactsSensitiveIdentifiers() throws Exception {
        var result = service.<String>stream(
                () -> { throw new BusinessException("患者手机号 13800138000 校验失败"); },
                content -> content
        );
        var out = new ByteArrayOutputStream();
        result.writeTo(out);
        String body = out.toString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("13800138000").contains("[电话已隐去]");
    }
}
