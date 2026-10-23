package com.cloudbrain.ai.stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class SseStreamServiceTest {

    @Test
    void streamShouldWriteStartFinalAndDoneEvents() throws Exception {
        SseStreamService service = new SseStreamService(new ObjectMapper());
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        service.stream(() -> "病历草稿", value -> value).writeTo(output);

        String body = output.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(body).contains("event: start");
        assertThat(body).contains("event: delta");
        assertThat(body).contains("event: final");
        assertThat(body).contains("event: done");
    }
}
