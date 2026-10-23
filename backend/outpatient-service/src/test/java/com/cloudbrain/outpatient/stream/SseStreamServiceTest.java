package com.cloudbrain.outpatient.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
}
