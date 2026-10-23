package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class AbstractInternalClient {

    private static final Pattern RESULT_CODE_PATTERN = Pattern.compile("\"code\"\\s*:\\s*(\\d+)");
    private static final Pattern RESULT_MESSAGE_PATTERN = Pattern.compile("\"message\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"");

    private final RestClient restClient;

    protected AbstractInternalClient(InternalRestClientFactory restClientFactory, String baseUrl) {
        this.restClient = restClientFactory.create(baseUrl);
    }

    protected AbstractInternalClient(InternalRestClientFactory restClientFactory,String baseUrl,int readTimeoutSeconds) {
        this.restClient=restClientFactory.create(baseUrl,readTimeoutSeconds);
    }

    protected <T> T get(String uri, ParameterizedTypeReference<Result<T>> type) {
        return execute("GET " + uri, () -> restClient.get().uri(uri).retrieve().body(type));
    }

    protected <T> T post(String uri, Object body, ParameterizedTypeReference<Result<T>> type) {
        return execute("POST " + uri, () -> {
            RestClient.RequestBodySpec spec = restClient.post().uri(uri);
            if (body == null) {
                return spec.retrieve().body(type);
            }
            return spec.body(body).retrieve().body(type);
        });
    }

    protected <T> T put(String uri, Object body, ParameterizedTypeReference<Result<T>> type) {
        return execute("PUT " + uri, () -> restClient.put().uri(uri).body(body).retrieve().body(type));
    }

    public interface BodyReader<T> { T read(java.io.InputStream body) throws java.io.IOException; }

    /** For streamed responses: errors map like {@link #post}; a successful body is handed to the reader as it arrives. */
    protected <T> T postStream(String uri, Object body, BodyReader<T> reader) {
        String operation = "POST " + uri;
        try {
            return restClient.post().uri(uri).body(body).exchange((request, response) -> {
                if (response.getStatusCode().isError()) {
                    RestClientResponseException exception = new RestClientResponseException(operation + " failed",
                            response.getStatusCode(), response.getStatusText(), response.getHeaders(),
                            response.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    if (exception.getStatusCode().is4xxClientError()) throw toBusinessException(exception);
                    throw new InternalServiceException(buildResponseError(operation, exception), exception);
                }
                return reader.read(response.getBody());
            });
        } catch (ResourceAccessException exception) {
            throw new InternalServiceException(operation + " failed: internal service is unavailable", exception);
        }
    }

    protected <T> T postMultipart(String uri, MultiValueMap<String, Object> body,
                                  ParameterizedTypeReference<Result<T>> type) {
        return execute("POST " + uri, () -> restClient.post()
                .uri(uri)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(type));
    }

    protected String encode(String value) {
        return UriUtils.encodeQueryParam(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private <T> T unwrap(Result<T> result) {
        if (result == null) {
            throw new InternalServiceException("Empty internal service response");
        }
        if (result.code() != 200) {
            throw new InternalServiceException(result.message());
        }
        return result.data();
    }

    protected <T> T execute(String operation, java.util.function.Supplier<Result<T>> supplier) {
        try {
            return unwrap(supplier.get());
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is4xxClientError()) {
                throw toBusinessException(exception);
            }
            throw new InternalServiceException(buildResponseError(operation, exception), exception);
        } catch (ResourceAccessException exception) {
            throw new InternalServiceException(operation + " failed: internal service is unavailable", exception);
        }
    }

    private BusinessException toBusinessException(RestClientResponseException exception) {
        String responseBody = exception.getResponseBodyAsString(StandardCharsets.UTF_8);
        if (responseBody != null && !responseBody.isBlank()) {
            String message = extractJsonString(responseBody, RESULT_MESSAGE_PATTERN);
            if (message != null && !message.isBlank()) {
                return new BusinessException(extractJsonInt(responseBody, exception.getStatusCode().value()), message);
            }
        }
        return new BusinessException(exception.getStatusCode().value(), "内部服务业务校验失败");
    }

    private int extractJsonInt(String body, int defaultValue) {
        Matcher matcher = RESULT_CODE_PATTERN.matcher(body);
        if (!matcher.find()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    private String extractJsonString(String body, Pattern pattern) {
        Matcher matcher = pattern.matcher(body);
        if (!matcher.find()) {
            return null;
        }
        return unescapeJsonString(matcher.group(1));
    }

    private String unescapeJsonString(String value) {
        return value
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\n", "\n")
                .replace("\\r", "\r")
                .replace("\\t", "\t");
    }

    private String buildResponseError(String operation, RestClientResponseException exception) {
        String responseBody = exception.getResponseBodyAsString(StandardCharsets.UTF_8);
        String bodyPreview = responseBody == null || responseBody.isBlank()
                ? ""
                : " body=" + abbreviate(responseBody.replaceAll("\\s+", " "), 300);
        return operation + " failed: HTTP " + exception.getStatusCode().value() + bodyPreview;
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...";
    }
}
