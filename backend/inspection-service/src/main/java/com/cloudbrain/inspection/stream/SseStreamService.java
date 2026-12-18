package com.cloudbrain.inspection.stream;


import com.cloudbrain.common.security.SensitiveDataRedactor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.util.function.Function;
import java.util.function.Supplier;

@Service
public class SseStreamService {

    private final ObjectMapper objectMapper;

    public SseStreamService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public <T> StreamingResponseBody stream(Supplier<T> supplier, Function<T, String> textExtractor) {
        return outputStream -> {
            try {
                write(outputStream, "start", "开始生成 AI 解读");
                T result = supplier.get();
                String text = textExtractor.apply(result);
                if (text != null && !text.isBlank()) {
                    for (String part : split(text)) {
                        write(outputStream, "delta", part);
                    }
                }
                write(outputStream, "final", objectMapper.writeValueAsString(result));
                write(outputStream, "done", "done");
            } catch (Exception ex) {
                write(outputStream, "error", ex.getMessage() == null ? "AI 解读生成失败" : SensitiveDataRedactor.redact(ex.getMessage()));
                write(outputStream, "done", "done");
            }
        };
    }

    private String[] split(String value) {
        if (value.length() <= 36) {
            return new String[]{value};
        }
        return value.split("(?<=。|；|;|\\n)");
    }

    private void write(java.io.OutputStream outputStream, String event, String data) throws java.io.IOException {
        String safeData = data == null ? "" : data.replace("\r", "").replace("\n", "\\n");
        outputStream.write(("event: " + event + "\n").getBytes(StandardCharsets.UTF_8));
        outputStream.write(("data: " + safeData + "\n\n").getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }
}
