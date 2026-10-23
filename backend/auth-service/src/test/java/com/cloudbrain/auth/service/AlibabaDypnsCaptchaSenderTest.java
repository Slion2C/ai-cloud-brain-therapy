package com.cloudbrain.auth.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AuthProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.RestClient;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AlibabaDypnsCaptchaSenderTest {

    private AuthProperties properties;
    private MockRestServiceServer server;
    private AlibabaDypnsCaptchaSender sender;

    @BeforeEach
    void setUp() {
        properties = new AuthProperties();
        properties.setCaptchaProvider("aliyun");
        properties.setAliyunSmsAccessKeyId("test-access-key-id");
        properties.setAliyunSmsAccessKeySecret("test-access-key-secret");
        properties.setAliyunDypnsSignName("测试赠送签名");
        properties.setAliyunDypnsTemplateCode("100001");
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        sender = new AlibabaDypnsCaptchaSender(properties, builder);
    }

    @Test
    void sendsRequiredSignatureAndSixDigitCodeUsingDefaultScheme() {
        server.expect(method(HttpMethod.POST)).andExpect(form -> {
            Map<String, String> params = formParameters(form);
            assertThat(params).containsEntry("SignName", "测试赠送签名")
                    .containsEntry("TemplateCode", "100001")
                    .containsEntry("TemplateParam", "{\"code\":\"##code##\",\"min\":\"5\"}")
                    .containsEntry("PhoneNumber", "13800138000")
                    .containsEntry("CodeLength", "6")
                    .containsEntry("CodeType", "1")
                    .containsEntry("ValidTime", "300")
                    .containsEntry("Interval", "60")
                    .containsEntry("ReturnVerifyCode", "false")
                    .containsEntry("Action", "SendSmsVerifyCode")
                    .doesNotContainKey("SchemeName")
                    .doesNotContainKey("AccessKeySecret");
            assertThat(params.get("Signature")).isNotBlank();
            assertThat(params.get("Timestamp")).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
        }).andRespond(withSuccess("{\"Code\":\"OK\",\"Success\":true}", MediaType.APPLICATION_JSON));

        sender.send("13800138000");

        server.verify();
    }

    @Test
    void usesTheSameCustomSchemeForSendingAndVerification() {
        properties.setAliyunDypnsSchemeName("cloudbrain-login");
        server.expect(method(HttpMethod.POST)).andExpect(parametersMatch(Map.of(
                "Action", "SendSmsVerifyCode", "SchemeName", "cloudbrain-login")))
                .andRespond(withSuccess("{\"Code\":\"OK\",\"Success\":true}", MediaType.APPLICATION_JSON));
        server.expect(method(HttpMethod.POST)).andExpect(parametersMatch(Map.of(
                "Action", "CheckSmsVerifyCode", "SchemeName", "cloudbrain-login",
                "PhoneNumber", "13800138000", "VerifyCode", "654321")))
                .andRespond(withSuccess("{\"Code\":\"OK\",\"Success\":true,\"Model\":{\"VerifyResult\":\"PASS\"}}",
                        MediaType.APPLICATION_JSON));

        sender.send("13800138000");
        sender.verify("13800138000", "654321");

        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"Code\":\"OK\",\"Success\":true,\"Model\":{\"VerifyResult\":\"UNKNOWN\"}}",
            "{\"Code\":\"OK\",\"Success\":true}"
    })
    void rejectsIncorrectCodesAndIncompleteResponses(String providerResponse) {
        server.expect(method(HttpMethod.POST)).andRespond(withSuccess(providerResponse, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> sender.verify("13800138000", "000000"))
                .isInstanceOf(BusinessException.class).hasMessage("验证码错误");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"Code\":\"OK\",\"Success\":false,\"Model\":{\"VerifyResult\":\"PASS\"}}",
            "{\"Code\":\"OK\",\"Model\":{\"VerifyResult\":\"PASS\"}}",
            "{\"Code\":\"InvalidParameter\",\"Success\":false}",
            "{}"
    })
    void reportsProviderFailuresAsServiceUnavailable(String providerResponse) {
        server.expect(method(HttpMethod.POST)).andRespond(withSuccess(providerResponse, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.verify("13800138000", "000000"))
                .isInstanceOf(BusinessException.class).hasMessage("验证码校验服务暂不可用，请稍后重试")
                .satisfies(error -> assertThat(((BusinessException) error).getCode()).isEqualTo(503));

        server.verify();
    }

    @Test
    void acceptsPassUsingDefaultScheme() {
        server.expect(method(HttpMethod.POST)).andExpect(form -> {
            assertThat(formParameters(form)).containsEntry("Action", "CheckSmsVerifyCode")
                    .doesNotContainKey("SchemeName");
        }).andRespond(withSuccess("{\"Code\":\"OK\",\"Success\":true,\"Model\":{\"VerifyResult\":\"PASS\"}}",
                MediaType.APPLICATION_JSON));

        sender.verify("13800138000", "654321");

        server.verify();
    }

    @Test
    void doesNotExposeProviderErrorDetails() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .body("provider-error-test-access-key-id-test-access-key-secret"));

        assertThatThrownBy(() -> sender.send("13800138000"))
                .isInstanceOf(BusinessException.class).hasMessage("短信服务暂不可用，请稍后重试")
                .hasNoCause();

        server.verify();
    }

    @Test
    void signatureIsRequiredAndSchemeIsOptional() {
        assertThat(properties.isAliyunCaptchaConfigured()).isTrue();
        properties.setAliyunDypnsSignName(" ");
        assertThat(properties.isAliyunCaptchaConfigured()).isFalse();
    }

    @Test
    void mapsProviderCooldownTo429() {
        server.expect(method(HttpMethod.POST)).andRespond(withSuccess(
                "{\"Code\":\"isv.BUSINESS_LIMIT_CONTROL\",\"Success\":false,\"RequestId\":\"test-request\"}",
                MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> sender.send("13800138000"))
                .isInstanceOf(BusinessException.class).hasMessage("验证码发送过于频繁，请稍后重试")
                .satisfies(error -> assertThat(((BusinessException) error).getCode()).isEqualTo(429));
        server.verify();
    }

    @Test
    void mapsHttpErrorBodyWithoutExposingProviderMessage() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"Code\":\"RequestFrequencyLimit\",\"Message\":\"secret-provider-detail\"}"));
        assertThatThrownBy(() -> sender.send("13800138000"))
                .isInstanceOf(BusinessException.class).hasMessage("验证码发送过于频繁，请稍后重试")
                .hasNoCause();
        server.verify();
    }

    private static RequestMatcher parametersMatch(Map<String, String> expected) {
        return request -> assertThat(formParameters(request)).containsAllEntriesOf(expected);
    }

    private static Map<String, String> formParameters(org.springframework.http.client.ClientHttpRequest request) {
        String body = ((MockClientHttpRequest) request).getBodyAsString();
        return Arrays.stream(body.split("&"))
                .map(entry -> entry.split("=", 2))
                .collect(Collectors.toMap(entry -> decode(entry[0]), entry -> decode(entry[1])));
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
