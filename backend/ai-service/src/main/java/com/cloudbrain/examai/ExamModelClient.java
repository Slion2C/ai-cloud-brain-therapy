package com.cloudbrain.examai;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
import java.util.function.IntConsumer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.ConnectException;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;

@Service
public class ExamModelClient {
    private static final Logger log = LoggerFactory.getLogger(ExamModelClient.class);
    private final AiRagProperties config;
    private final ObjectMapper mapper;
    private final RestClient client;
    private final RestClient flowClient;
    private final String visionUrl, visionModel, visionKey;
    private final long timeoutNanos;

    public ExamModelClient(AiRagProperties config, ObjectMapper mapper, RestClient.Builder builder,
            @Value("${cloudbrain.vision.base-url:https://api.siliconflow.cn/v1}") String visionUrl,
            @Value("${cloudbrain.vision.model:Qwen/Qwen3.6-35B-A3B}") String visionModel,
            @Value("${cloudbrain.vision.api-key:}") String visionKey,
            @Value("${cloudbrain.vision.timeout-seconds:120}") int timeout) {
        this.config = config; this.mapper = mapper;
        this.visionUrl = visionUrl; this.visionModel = visionModel; this.visionKey = visionKey;
        this.timeoutNanos = Math.max(1, timeout) * 1_000_000_000L;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000); factory.setReadTimeout(Math.max(1, timeout) * 1000);
        client = builder.clone().requestFactory(factory).build();
        SimpleClientHttpRequestFactory flowFactory = new SimpleClientHttpRequestFactory();
        flowFactory.setConnectTimeout(10000); flowFactory.setReadTimeout(40000);
        flowClient = builder.clone().requestFactory(flowFactory).build();
    }

    public JsonNode vision(String system, List<Map<String, Object>> content) {
        return vision(system, content, null);
    }
    /** progress receives the running output-token count; the result is still returned only after full validation. */
    public JsonNode vision(String system, List<Map<String, Object>> content, IntConsumer progress) {
        String key = visionKey.isBlank() ? config.getLlm().getApiKey() : visionKey;
        return call(visionUrl, visionModel, key, system, content, "资料识别", true, progress);
    }
    public JsonNode text(String system, String content) {
        var llm = config.getLlm();
        if (!llm.isEnabled()) throw new BusinessException("报告模型未启用，可继续手工填写");
        return call(llm.getBaseUrl(), llm.getModel(), llm.getApiKey(), system, content, "报告生成", false, null);
    }
    public JsonNode text(String system, String content, String modelOverride, String stage) {
        var llm = config.getLlm();
        if (!llm.isEnabled()) throw new BusinessException("报告模型未启用，可继续手工填写");
        return call(llm.getBaseUrl(), modelOverride, llm.getApiKey(), system, content, stage, false, null,
                flowClient, Math.min(timeoutNanos, 40_000_000_000L));
    }
    private JsonNode call(String url, String model, String key, String system, Object content, String stage, boolean vision, IntConsumer progress) {
        return call(url, model, key, system, content, stage, vision, progress, client, timeoutNanos);
    }
    private JsonNode call(String url, String model, String key, String system, Object content, String stage, boolean vision, IntConsumer progress,
            RestClient requestClient, long requestTimeoutNanos) {
        if (key == null || key.isBlank() || model == null || model.isBlank())
            throw new BusinessException("AI 模型或 API Key 未配置，可继续手工填写");
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", model);
            payload.put("temperature", 0.1);
            payload.put("max_tokens", 4096);
            payload.put("response_format", Map.of("type", "json_object"));
            // Reserve the output budget for findings on models that expose a thinking switch.
            if (vision && supportsThinkingSwitch(model)) payload.put("enable_thinking", false);
            // Streaming only reports progress; the text is still validated as one complete JSON object below.
            payload.put("stream", true);
            payload.put("stream_options", Map.of("include_usage", true));
            payload.put("messages", List.of(Map.of("role", "system", "content", redactPayload(system)),
                    Map.of("role", "user", "content", redactPayload(content))));
            JsonNode response = request(url, key, payload, stage, model, progress, requestClient, requestTimeoutNanos);
            return parseResponse(response);
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            // Never log prompts, attachments, credentials or the provider's raw response body.
            log.warn("Exam model request failed: stage={}, model={}, httpStatus={}", stage, model, status);
            String reason;
            if (status >= 500) reason = "模型服务端返回错误，请稍后重试；仅凭此错误不能判定 API Key 或账户权限有问题";
            else if (status == 401 || status == 403) reason = "模型服务拒绝访问，请核对 API Key、账户权限及模型是否可用";
            else if (status == 429) reason = "模型服务限流或配额不足，请稍后重试并核对账户额度";
            else if (status == 400 || status == 413 || status == 422) reason = "模型服务未接受请求，请核对图片格式、大小及模型输入要求";
            else if (status == 404) reason = "模型接口或模型不存在，请核对接口地址与模型名称";
            else reason = "模型请求未成功，请稍后重试或联系管理员核对服务配置";
            throw new BusinessException(stage + "失败（HTTP " + status + "）：" + reason + "。可继续手工填写；未生成模拟结果");
        } catch (ResourceAccessException e) {
            String reason = connectionReason(e);
            String detail = switch (reason) {
                case "TIMEOUT" -> "等待模型连接或响应超时";
                case "DNS" -> "模型服务域名解析失败";
                case "TLS" -> "与模型服务建立安全连接失败";
                case "CONNECT" -> "无法连接到模型服务";
                default -> "与模型服务的网络连接中断或失败";
            };
            throw new BusinessException(stage + "失败：" + detail + "，请稍后重试。可继续手工填写；未生成模拟结果");
        } catch (InvalidOutput e) {
            log.warn("Exam model response invalid: stage={}, model={}, reason={}", stage, model, e.reason);
            throw new BusinessException(stage + "失败：" + e.getMessage() + "；未生成模拟结果");
        } catch (Exception e) {
            log.warn("Exam model response invalid: stage={}, model={}", stage, model);
            throw new BusinessException(stage + "失败：模型返回内容格式无效，请重新生成或手工填写；未生成模拟结果");
        }
    }

    private JsonNode request(String url, String key, Map<String, Object> payload, String stage, String model, IntConsumer progress,
            RestClient requestClient, long requestTimeoutNanos) {
        long started = System.nanoTime();
        for (int attempt = 1; ; attempt++) {
            Stream stream = new Stream(progress, started + requestTimeoutNanos);
            try {
                JsonNode response = requestClient.post().uri(url + "/chat/completions")
                        .header("Authorization", "Bearer " + key).body(payload).exchange((req, res) -> read(res, stream));
                log.info("Exam model response received: stage={}, model={}, attempts={}, elapsedMs={}, outputTokens={}",
                        stage, model, attempt, (System.nanoTime() - started) / 1_000_000, stream.tokens);
                return response;
            } catch (ResourceAccessException e) {
                long elapsedMs = (System.nanoTime() - started) / 1_000_000;
                // Once output has arrived, a retry would replay a partially delivered answer.
                boolean retry = stream.tokens == 0 && canRetryConnection(attempt, elapsedMs, e);
                log.warn("Exam model connection failed: stage={}, model={}, reason={}, causeType={}, attempt={}, elapsedMs={}, retry={}",
                        stage, model, connectionReason(e), e.getMostSpecificCause().getClass().getSimpleName(), attempt, elapsedMs, retry);
                if (!retry) throw e;
                // Retry only one early transport failure. A completed/invalid response is never replayed here.
            }
        }
    }

    /** Collects an SSE completion into the same envelope shape as a non-streaming response. */
    private JsonNode read(ClientHttpResponse res, Stream stream) throws IOException {
        if (res.getStatusCode().isError())
            // The provider body is deliberately dropped; it may echo prompts or credentials.
            throw new RestClientResponseException("Model request failed", res.getStatusCode(), res.getStatusText(), res.getHeaders(), null, null);
        MediaType type = res.getHeaders().getContentType();
        if (type == null || !MediaType.TEXT_EVENT_STREAM.isCompatibleWith(type)) return mapper.readTree(res.getBody());
        StringBuilder text = new StringBuilder();
        String finish = "";
        BufferedReader reader = new BufferedReader(new InputStreamReader(res.getBody(), StandardCharsets.UTF_8));
        for (String line; (line = reader.readLine()) != null; ) {
            // The socket read timeout resets on every chunk; this bounds the whole answer.
            if (System.nanoTime() > stream.deadline) throw new SocketTimeoutException("model stream exceeded total timeout");
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).strip();
            if ("[DONE]".equals(data)) break;
            JsonNode chunk;
            try { chunk = mapper.readTree(data); }
            catch (IOException e) { throw new InvalidOutput("INVALID_STREAM", "模型流式输出格式无效，请重试或手工填写"); }
            if (chunk.has("error")) throw new InvalidOutput("STREAM_ERROR", "模型服务在输出过程中返回错误，请稍后重试或手工填写");
            for (JsonNode choice : chunk.path("choices")) {
                String piece = choice.path("delta").path("content").asText("");
                if (!piece.isEmpty()) { text.append(piece); stream.tokens++; }
                String reason = choice.path("finish_reason").asText("");
                if (!reason.isEmpty()) finish = reason;
            }
            // Providers report exact usage in the last chunk; until then each content chunk counts as one token.
            stream.tokens = Math.max(stream.tokens, chunk.path("usage").path("completion_tokens").asInt(0));
            stream.report(false);
        }
        stream.report(true);
        ObjectNode choice = mapper.createObjectNode();
        // A stream that ends without a finish reason was cut off; parseResponse rejects it.
        choice.put("finish_reason", finish.isEmpty() ? "incomplete" : finish);
        choice.putObject("message").put("content", text.toString());
        ObjectNode envelope = mapper.createObjectNode();
        envelope.putArray("choices").add(choice);
        return envelope;
    }

    static boolean supportsThinkingSwitch(String model) {
        // SiliconFlow rejects enable_thinking on the Qwen3-VL A3B variants (HTTP 400, code 20015).
        return model.startsWith("Qwen/Qwen3-VL-") && !model.contains("-A3B-") || model.matches("Qwen/Qwen3\\.\\d+-.*");
    }

    /** Per-attempt stream state; progress is throttled so callers are not flooded with updates. */
    private static final class Stream {
        private static final long REPORT_INTERVAL_NANOS = 500_000_000L;
        private final IntConsumer listener;
        private final long deadline;
        private int tokens, reported;
        private long reportedAt;
        private Stream(IntConsumer listener, long deadline) { this.listener = listener; this.deadline = deadline; }
        private void report(boolean last) {
            if (listener == null || tokens == reported) return;
            long now = System.nanoTime();
            if (!last && now - reportedAt < REPORT_INTERVAL_NANOS) return;
            reported = tokens; reportedAt = now;
            listener.accept(tokens);
        }
    }

    static boolean canRetryConnection(int attempt, long elapsedMs, ResourceAccessException e) {
        // 30s + 10s connect + default 120s total stream deadline stays below the internal caller's 180s timeout.
        if (attempt != 1 || elapsedMs >= 30_000) return false;
        for (Throwable cause = e; cause != null; cause = cause.getCause())
            if (cause instanceof SSLHandshakeException || cause instanceof java.security.cert.CertificateException
                    || cause instanceof java.io.InterruptedIOException && !(cause instanceof SocketTimeoutException)) return false;
        return true;
    }

    private static String connectionReason(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SSLException) return "TLS";
            if (cause instanceof UnknownHostException) return "DNS";
            if (cause instanceof SocketTimeoutException) return "TIMEOUT";
            if (cause instanceof ConnectException) return "CONNECT";
        }
        return "NETWORK";
    }

    private JsonNode parseResponse(JsonNode response) {
        if (response == null) throw new InvalidOutput("EMPTY_RESPONSE", "模型未返回内容，请稍后重试或手工填写");
        JsonNode choice = response.path("choices").path(0);
        String finish = choice.path("finish_reason").asText("");
        if ("length".equals(finish)) throw new InvalidOutput("OUTPUT_TRUNCATED", "模型输出达到长度上限，内容不完整，请减少本次图片／页数后重试");
        if ("content_filter".equals(finish)) throw new InvalidOutput("CONTENT_FILTERED", "模型服务未提供可用结果，请人工核对资料或手工填写");
        if (!finish.isEmpty() && !"stop".equals(finish)) throw new InvalidOutput("UNEXPECTED_FINISH", "模型未正常完成输出，请重试或手工填写");
        JsonNode content = choice.path("message").path("content");
        if (!content.isTextual() || content.asText().isBlank())
            throw new InvalidOutput("EMPTY_CONTENT", "模型未返回结果正文，请稍后重试或手工填写");
        String result = content.textValue().strip();
        if (result.startsWith("```") && result.endsWith("```"))
            result = result.replaceFirst("^```(?i:json)?\\s*", "").replaceFirst("\\s*```$", "");
        JsonNode parsed;
        try {
            parsed = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY).readTree(result);
        } catch (Exception e) {
            throw new InvalidOutput("INVALID_JSON", "模型返回内容格式无效（非完整JSON），请重新识别／生成或手工填写");
        }
        if (parsed == null || !parsed.isObject())
            throw new InvalidOutput("NOT_JSON_OBJECT", "模型返回内容格式无效（应为JSON对象），请重试或手工填写");
        return parsed;
    }

    /**
     * Vision requests contain nested text parts alongside base64 image data. Apply
     * the same last-line redaction used by the text client to every textual part,
     * while leaving image bytes intact so the model can still inspect the image.
     */
    private Object redactPayload(Object value) {
        if (value instanceof String text) {
            return text.startsWith("data:image/") ? text : PromptRedactor.redact(text);
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> safe = new LinkedHashMap<>();
            map.forEach((key, item) -> safe.put(String.valueOf(key), redactPayload(item)));
            return safe;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> safe = new ArrayList<>();
            iterable.forEach(item -> safe.add(redactPayload(item)));
            return safe;
        }
        return value;
    }

    private static final class InvalidOutput extends RuntimeException {
        private final String reason;
        private InvalidOutput(String reason, String message) { super(message); this.reason = reason; }
    }
}
