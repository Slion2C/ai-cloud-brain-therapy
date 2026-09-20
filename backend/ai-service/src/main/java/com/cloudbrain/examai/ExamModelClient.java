package com.cloudbrain.examai;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AiRagProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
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
    private final String visionUrl, visionModel, visionKey;

    public ExamModelClient(AiRagProperties config, ObjectMapper mapper, RestClient.Builder builder,
            @Value("${cloudbrain.vision.base-url:https://api.siliconflow.cn/v1}") String visionUrl,
            @Value("${cloudbrain.vision.model:Qwen/Qwen3-VL-32B-Instruct}") String visionModel,
            @Value("${cloudbrain.vision.api-key:}") String visionKey,
            @Value("${cloudbrain.vision.timeout-seconds:120}") int timeout) {
        this.config = config; this.mapper = mapper;
        this.visionUrl = visionUrl; this.visionModel = visionModel; this.visionKey = visionKey;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000); factory.setReadTimeout(Math.max(1, timeout) * 1000);
        client = builder.clone().requestFactory(factory).build();
    }

    public JsonNode vision(String system, List<Map<String, Object>> content) {
        String key = visionKey.isBlank() ? config.getLlm().getApiKey() : visionKey;
        return call(visionUrl, visionModel, key, system, content, "资料识别", true);
    }
    public JsonNode text(String system, String content) {
        var llm = config.getLlm();
        if (!llm.isEnabled()) throw new BusinessException("报告模型未启用，可继续手工填写");
        return call(llm.getBaseUrl(), llm.getModel(), llm.getApiKey(), system, content, "报告生成", false);
    }
    private JsonNode call(String url, String model, String key, String system, Object content, String stage, boolean vision) {
        if (key == null || key.isBlank() || model == null || model.isBlank())
            throw new BusinessException("AI 模型或 API Key 未配置，可继续手工填写");
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", model);
            payload.put("temperature", 0.1);
            payload.put("max_tokens", 4096);
            payload.put("response_format", Map.of("type", "json_object"));
            // SiliconFlow Qwen3-VL exposes thinking separately; reserve the output budget for findings.
            if (vision && model.startsWith("Qwen/Qwen3-VL-")) payload.put("enable_thinking", false);
            payload.put("messages", List.of(Map.of("role", "system", "content", system),
                    Map.of("role", "user", "content", content)));
            JsonNode response = request(url, key, payload, stage, model);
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

    private JsonNode request(String url, String key, Map<String, Object> payload, String stage, String model) {
        long started = System.nanoTime();
        for (int attempt = 1; ; attempt++) {
            try {
                JsonNode response = client.post().uri(url + "/chat/completions")
                        .header("Authorization", "Bearer " + key).body(payload).retrieve().body(JsonNode.class);
                log.info("Exam model response received: stage={}, model={}, attempts={}, elapsedMs={}",
                        stage, model, attempt, (System.nanoTime() - started) / 1_000_000);
                return response;
            } catch (ResourceAccessException e) {
                long elapsedMs = (System.nanoTime() - started) / 1_000_000;
                boolean retry = canRetryConnection(attempt, elapsedMs, e);
                log.warn("Exam model connection failed: stage={}, model={}, reason={}, causeType={}, attempt={}, elapsedMs={}, retry={}",
                        stage, model, connectionReason(e), e.getMostSpecificCause().getClass().getSimpleName(), attempt, elapsedMs, retry);
                if (!retry) throw e;
                // Retry only one early transport failure. A completed/invalid response is never replayed here.
            }
        }
    }

    static boolean canRetryConnection(int attempt, long elapsedMs, ResourceAccessException e) {
        // 30s + 10s connect + default 120s read stays below the internal caller's 180s timeout.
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

    private static final class InvalidOutput extends RuntimeException {
        private final String reason;
        private InvalidOutput(String reason, String message) { super(message); this.reason = reason; }
    }
}
