package com.cloudbrain.outpatient.stream;


import com.cloudbrain.common.security.SensitiveDataRedactor;
import com.cloudbrain.common.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

@Service
public class SseStreamService {

    private final ObjectMapper objectMapper;

    public SseStreamService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public <T> StreamingResponseBody stream(Supplier<T> resultSupplier, TextExtractor<T> textExtractor) {
        return outputStream -> {
            try {
                write(outputStream, "start", new StreamEvent("AI 正在生成，请稍候。"));
                T result = resultSupplier.get();
                String text = textExtractor.extract(result);
                for (String segment : split(text)) {
                    write(outputStream, "delta", new StreamEvent(segment));
                    Thread.sleep(70L);
                }
                write(outputStream, "final", Result.success(result));
                write(outputStream, "done", new StreamEvent("生成完成"));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                writeSafely(outputStream, "error", new StreamEvent("流式生成被中断"));
                writeSafely(outputStream, "done", new StreamEvent("生成结束"));
            } catch (Exception exception) {
                String message = exception.getMessage() == null ? "流式生成失败" : SensitiveDataRedactor.redact(exception.getMessage());
                writeSafely(outputStream, "error", new StreamEvent(message));
                writeSafely(outputStream, "done", new StreamEvent("生成结束"));
            }
        };
    }

    private void writeSafely(java.io.OutputStream outputStream, String event, Object data) {
        try {
            write(outputStream, event, data);
        } catch (IOException ignored) {
            // Client disconnected; the servlet container will close the response.
        }
    }

    private void write(java.io.OutputStream outputStream, String event, Object data) throws IOException {
        String payload = "event: " + event + "\n"
                + "data: " + objectMapper.writeValueAsString(data) + "\n\n";
        outputStream.write(payload.getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }

    private List<String> split(String text) {
        String normalized = text == null || text.isBlank() ? "已生成结果，请查看完整内容。" : text.trim();
        List<String> parts = new ArrayList<>();
        int index = 0;
        int size = 18;
        while (index < normalized.length()) {
            int end = Math.min(index + size, normalized.length());
            parts.add(normalized.substring(index, end));
            index = end;
        }
        return parts;
    }

    public record StreamEvent(String content) {
    }

    @FunctionalInterface
    public interface TextExtractor<T> {
        String extract(T result);
    }
}
