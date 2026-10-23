package com.cloudbrain.auth.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Minimal RPC client for Alibaba Cloud Number Verification Service (Dypns).
 *
 * The client deliberately has no credentials in source code. It signs each
 * request with the values supplied through AuthProperties (environment
 * variables in deployment). The Dypns API creates and checks the code, so the
 * application never stores or logs the real SMS code in this mode.
 */
final class AlibabaDypnsCaptchaSender {

    private static final Logger LOG = LoggerFactory.getLogger(AlibabaDypnsCaptchaSender.class);
    private static final String API_VERSION = "2017-05-25";
    private static final DateTimeFormatter RPC_TIMESTAMP = DateTimeFormatter
            .ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            .withZone(ZoneOffset.UTC);
    private final AuthProperties properties;
    private final RestClient client;
    private final ObjectMapper objectMapper;

    AlibabaDypnsCaptchaSender(AuthProperties properties) {
        this(properties, productionClientBuilder());
    }

    AlibabaDypnsCaptchaSender(AuthProperties properties, RestClient.Builder clientBuilder) {
        this.properties = properties;
        this.client = clientBuilder.baseUrl(properties.getAliyunDypnsEndpoint()).build();
        this.objectMapper = new ObjectMapper();
    }

    private static RestClient.Builder productionClientBuilder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);
        return RestClient.builder().requestFactory(factory);
    }

    void send(String phone) {
        Map<String, String> params = commonParams("SendSmsVerifyCode");
        params.put("PhoneNumber", phone);
        if (hasText(properties.getAliyunDypnsCountryCode())) {
            params.put("CountryCode", properties.getAliyunDypnsCountryCode());
        }
        if (hasText(properties.getAliyunDypnsSchemeName())) {
            params.put("SchemeName", properties.getAliyunDypnsSchemeName());
        }
        params.put("SignName", properties.getAliyunDypnsSignName());
        params.put("TemplateCode", properties.getAliyunDypnsTemplateCode());
        params.put("CodeLength", "6");
        params.put("CodeType", "1");
        params.put("ValidTime", "300");
        params.put("Interval", "60");
        params.put("DuplicatePolicy", "1");
        params.put("ReturnVerifyCode", "false");
        params.put("TemplateParam", hasText(properties.getAliyunDypnsTemplateParam())
                ? properties.getAliyunDypnsTemplateParam()
                : "{\"code\":\"##code##\",\"min\":\"5\"}");
        invoke(params, "短信服务暂不可用，请稍后重试");
    }

    void verify(String phone, String code) {
        Map<String, String> params = commonParams("CheckSmsVerifyCode");
        params.put("PhoneNumber", phone);
        if (hasText(properties.getAliyunDypnsCountryCode())) {
            params.put("CountryCode", properties.getAliyunDypnsCountryCode());
        }
        if (hasText(properties.getAliyunDypnsSchemeName())) {
            params.put("SchemeName", properties.getAliyunDypnsSchemeName());
        }
        params.put("VerifyCode", code);
        JsonNode result = invoke(params, "验证码校验服务暂不可用，请稍后重试");
        // A successful RPC call can still report an incorrect verification code.
        if (!"PASS".equals(result.path("Model").path("VerifyResult").asText())) {
            throw new BusinessException("验证码错误");
        }
    }

    private Map<String, String> commonParams(String action) {
        Map<String, String> params = new TreeMap<>();
        params.put("AccessKeyId", properties.getAliyunSmsAccessKeyId());
        params.put("Action", action);
        params.put("Format", "JSON");
        params.put("SignatureMethod", "HMAC-SHA1");
        params.put("SignatureNonce", UUID.randomUUID().toString());
        params.put("SignatureVersion", "1.0");
        params.put("Timestamp", RPC_TIMESTAMP.format(Instant.now()));
        params.put("Version", API_VERSION);
        return params;
    }

    private JsonNode invoke(Map<String, String> unsignedParams, String failureMessage) {
        try {
            Map<String, String> signed = new TreeMap<>(unsignedParams);
            signed.put("Signature", signature(unsignedParams));
            String body = signed.entrySet().stream()
                    .map(entry -> percentEncode(entry.getKey()) + "=" + percentEncode(entry.getValue()))
                    .collect(Collectors.joining("&"));
            return client.post()
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(body)
                    .exchange((request, response) -> {
                        JsonNode json = objectMapper.readTree(response.getBody());
                        if (json == null) json = objectMapper.createObjectNode();
                        if (!response.getStatusCode().is2xxSuccessful()
                                || !"OK".equals(json.path("Code").asText())
                                || !json.path("Success").asBoolean(false)) {
                            String providerCode = safeIdentifier(json.path("Code").asText());
                            LOG.warn("Dypns action={} code={} requestId={}", unsignedParams.get("Action"),
                                    providerCode, safeIdentifier(json.path("RequestId").asText()));
                            String category = providerCode.toUpperCase(java.util.Locale.ROOT);
                            if (response.getStatusCode().value() == 429 || category.contains("LIMIT")
                                    || category.contains("FREQUENCY") || category.contains("THROTTL")) {
                                throw new BusinessException(429, "验证码发送过于频繁，请稍后重试");
                            }
                            throw new BusinessException(503, failureMessage);
                        }
                        return json;
                    });
        } catch (Exception exception) {
            // Do not expose provider details or credentials to callers/logs.
            if (exception instanceof BusinessException businessException) {
                throw businessException;
            }
            LOG.warn("Dypns action={} failed without a valid response", unsignedParams.get("Action"));
            throw new BusinessException(503, failureMessage);
        }
    }

    private String signature(Map<String, String> params) {
        String canonical = params.entrySet().stream()
                .map(entry -> percentEncode(entry.getKey()) + "=" + percentEncode(entry.getValue()))
                .collect(Collectors.joining("&"));
        String stringToSign = "POST&%2F&" + percentEncode(canonical);
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec((properties.getAliyunSmsAccessKeySecret() + "&")
                    .getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            return java.util.Base64.getEncoder().encodeToString(
                    mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to sign Alibaba Dypns request", exception);
        }
    }

    private static String percentEncode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String safeIdentifier(String value) {
        return value != null && value.matches("[A-Za-z0-9_.-]{1,80}") ? value : "unavailable";
    }
}
