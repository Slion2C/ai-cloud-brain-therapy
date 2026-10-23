package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 测试 AbstractInternalClient 的 execute/unwrap/encode 逻辑。
 * 为避免 Spring RestClient 复杂接口继承的泛型问题，所有 mock 链使用
 * doReturn/doThrow 模式 + doAnswer 拦截 body() 调用。
 */
@ExtendWith(MockitoExtension.class)
class AbstractInternalClientTest {

    @Mock private InternalRestClientFactory restClientFactory;
    @Mock private RestClient restClient;
    @Mock private RestClient.RequestHeadersUriSpec requestHeadersUriSpec;
    @Mock private RestClient.RequestBodyUriSpec requestBodyUriSpec;
    @Mock private RestClient.ResponseSpec responseSpec;

    private TestClient client;

    static class TestClient extends AbstractInternalClient {
        TestClient(InternalRestClientFactory factory, String baseUrl) {
            super(factory, baseUrl);
        }
        <T> T doGet(String uri, ParameterizedTypeReference<Result<T>> type) { return get(uri, type); }
        <T> T doPost(String uri, Object body, ParameterizedTypeReference<Result<T>> type) { return post(uri, body, type); }
        String callEncode(String value) { return encode(value); }
    }

    @BeforeEach
    void setUp() {
        doReturn(restClient).when(restClientFactory).create(anyString());
        client = new TestClient(restClientFactory, "http://localhost:8082");
    }

    // ======== Normal cases ========

    @Test
    void executeSuccessReturnsData() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doReturn(Result.success("hello")).when(responseSpec).body(type);

        assertThat(client.doGet("/api/data", type)).isEqualTo("hello");
    }

    @Test
    void postSendsBodyAndReturnsData() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestBodyUriSpec).when(restClient).post();
        doReturn(requestBodyUriSpec).when(requestBodyUriSpec).uri("/api/data");
        doReturn(requestBodyUriSpec).when(requestBodyUriSpec).body("body");
        doReturn(responseSpec).when(requestBodyUriSpec).retrieve();
        doReturn(Result.success("created")).when(responseSpec).body(type);

        assertThat(client.doPost("/api/data", "body", type)).isEqualTo("created");
    }

    @Test
    void postWithNullBody() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestBodyUriSpec).when(restClient).post();
        doReturn(requestBodyUriSpec).when(requestBodyUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestBodyUriSpec).retrieve();
        doReturn(Result.success("ok")).when(responseSpec).body(type);

        assertThat(client.doPost("/api/data", null, type)).isEqualTo("ok");
    }

    // ======== Exception cases ========

    @Test
    void executeNullResponseThrowsInternalServiceException() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doReturn(null).when(responseSpec).body(type);

        assertThatThrownBy(() -> client.doGet("/api/data", type))
                .isInstanceOf(InternalServiceException.class)
                .hasMessageContaining("Empty internal service response");
    }

    @Test
    void executeNon200CodeThrowsInternalServiceException() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doReturn(Result.fail(500, "internal error")).when(responseSpec).body(type);

        assertThatThrownBy(() -> client.doGet("/api/data", type))
                .isInstanceOf(InternalServiceException.class)
                .hasMessageContaining("internal error");
    }

    @Test
    void execute4xxMapsToBusinessException() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doThrow(new RestClientResponseException("400", 400, "", null,
                "{\"code\":400,\"message\":\"bad request body\"}".getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8)).when(responseSpec).body(type);

        assertThatThrownBy(() -> client.doGet("/api/data", type))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("bad request body");
    }

    @Test
    void execute5xxMapsToInternalServiceException() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doThrow(new RestClientResponseException("500", 500, "", null,
                "{\"code\":500,\"message\":\"server error\"}".getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8)).when(responseSpec).body(type);

        assertThatThrownBy(() -> client.doGet("/api/data", type))
                .isInstanceOf(InternalServiceException.class)
                .hasMessageContaining("HTTP 500");
    }

    @Test
    void executeUnavailableServiceThrowsInternalServiceException() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doThrow(new ResourceAccessException("Connection refused")).when(responseSpec).body(type);

        assertThatThrownBy(() -> client.doGet("/api/data", type))
                .isInstanceOf(InternalServiceException.class)
                .hasMessageContaining("internal service is unavailable");
    }

    @Test
    void execute4xxWithNoResponseBody() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doThrow(new RestClientResponseException("403", 403, "", null, (byte[]) null, StandardCharsets.UTF_8))
                .when(responseSpec).body(type);

        assertThatThrownBy(() -> client.doGet("/api/data", type))
                .isInstanceOf(BusinessException.class)
                .hasMessage("内部服务业务校验失败");
    }

    // ======== Boundary cases ========

    @Test
    void executeWithEmptyStringData() {
        var type = new ParameterizedTypeReference<Result<String>>() {};

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersUriSpec).when(requestHeadersUriSpec).uri("/api/data");
        doReturn(responseSpec).when(requestHeadersUriSpec).retrieve();
        doReturn(Result.success("")).when(responseSpec).body(type);

        assertThat(client.doGet("/api/data", type)).isEmpty();
    }

    // ======== Encode utility tests ========

    @Test
    void encodeReturnsUrlEncodedValue() {
        // UriUtils.encodeQueryParam encodes space as %20 not +
        assertThat(client.callEncode("hello world")).isEqualTo("hello%20world");
    }

    @Test
    void encodeHandlesNullAsEmpty() {
        assertThat(client.callEncode(null)).isEqualTo("");
    }

    @Test
    void encodeHandlesSpecialCharacters() {
        assertThat(client.callEncode("a&b=c d")).contains("a%26b%3Dc");
    }

    @Test
    void encodeHandlesChineseCharacters() {
        assertThat(client.callEncode("患者")).isNotBlank();
    }
}
