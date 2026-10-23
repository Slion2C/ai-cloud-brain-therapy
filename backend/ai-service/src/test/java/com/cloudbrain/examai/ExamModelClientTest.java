package com.cloudbrain.examai;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AiRagProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ExamModelClientTest {
    final AiRagProperties config = new AiRagProperties();
    final RestClient.Builder builder = RestClient.builder();
    ExamModelClient client;
    MockRestServiceServer server;
    MockRestServiceServer flowServer;

    ExamModelClientTest() {
        // Bind on build(), after the client has installed its timeout request factory.
        var mockBuilder = org.mockito.Mockito.spy(builder);
        org.mockito.Mockito.doReturn(mockBuilder).when(mockBuilder).clone();
        org.mockito.Mockito.doAnswer(invocation -> {
            MockRestServiceServer bound = MockRestServiceServer.bindTo(mockBuilder).build();
            if (server == null) server = bound; else flowServer = bound;
            return invocation.callRealMethod();
        }).when(mockBuilder).build();
        client = new ExamModelClient(config, new ObjectMapper(), mockBuilder, "https://model.example/v1", "vision-test", "private-key", 120);
        config.getLlm().setEnabled(true);
        config.getLlm().setBaseUrl("https://model.example/v1");
        config.getLlm().setModel("text-test");
        config.getLlm().setApiKey("private-key");
    }

    @Test void usesTheDedicatedClientAndConfiguredSmallModelForFlowExtraction() {
        flowServer.expect(requestTo("https://model.example/v1/chat/completions"))
                .andExpect(jsonPath("$.model").value("Qwen/Qwen2.5-7B-Instruct"))
                .andRespond(withSuccess("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"{\\\"nodes\\\":[],\\\"edges\\\":[]}\"}}]}", MediaType.APPLICATION_JSON));
        assertThat(client.text("extract explicit steps", "synthetic", "Qwen/Qwen2.5-7B-Instruct", "教学路径提取").path("nodes").isArray()).isTrue();
        flowServer.verify();
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"500,模型服务端返回错误", "502,模型服务端返回错误", "503,模型服务端返回错误",
            "401,模型服务拒绝访问", "403,模型服务拒绝访问", "429,限流或配额不足",
            "400,模型服务未接受请求", "413,模型服务未接受请求", "422,模型服务未接受请求", "404,模型接口或模型不存在"})
    void reportsStatusSpecificErrorWithoutLeakingProviderBody(int status, String message) {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).body("private-key private-patient-data"));
        assertThatThrownBy(() -> client.vision("instructions", List.of(Map.of("type", "text", "text", "synthetic"))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("资料识别失败（HTTP " + status + "）")
                .hasMessageContaining(message).hasMessageNotContaining("private-key").hasMessageNotContaining("private-patient-data");
        server.verify();
    }

    @Test void identifiesReportStage() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withStatus(HttpStatusCode.valueOf(500)));
        assertThatThrownBy(() -> client.text("instructions", "synthetic"))
                .hasMessageContaining("报告生成失败（HTTP 500）").hasMessageContaining("模型服务端返回错误");
        server.verify();
    }

    @Test void distinguishesConnectionFailureFromInvalidContent() {
        server.expect(org.springframework.test.web.client.ExpectedCount.twice(), requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withException(new IOException("private network details")));
        assertThatThrownBy(() -> client.text("instructions", "synthetic"))
                .hasMessageContaining("网络连接中断或失败").hasMessageNotContaining("private network details");
        server.verify();
    }

    @Test void rejectsMalformedOutputWithoutSimulatedResult() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"not JSON\"}}]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.text("instructions", "synthetic"))
                .hasMessageContaining("返回内容格式无效").hasMessageContaining("未生成模拟结果");
        server.verify();
    }

    @Test void preservesSuccessfulJsonResponse() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"{\\\"findings\\\":[]}\"}}]}", MediaType.APPLICATION_JSON));
        assertThat(client.vision("instructions", List.of()).path("findings").isArray()).isTrue();
        server.verify();
    }

    @Test void requestsStructuredNonThinkingVisionOutputWithRealImagePart() {
        server = null;
        var vision = new ExamModelClient(config, new ObjectMapper(), builderForServer(), "https://model.example/v1",
                "Qwen/Qwen3-VL-32B-Instruct", "private-key", 120);
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.enable_thinking").value(false))
                .andExpect(jsonPath("$.messages[1].content[0].image_url.url").value("data:image/png;base64,dGVzdA=="))
                .andRespond(withSuccess(envelope("{\"findings\":[]}", "stop"), MediaType.APPLICATION_JSON));
        assertThat(vision.vision("Return JSON", List.of(Map.of("type", "image_url", "image_url",
                Map.of("url", "data:image/png;base64,dGVzdA==")))).path("findings").isArray()).isTrue();
        server.verify();
    }

    @Test void redactsTextPartsBeforeVisionCallButPreservesImageBytes() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andExpect(jsonPath("$.messages[0].content").value("电话[电话已隐去]"))
                .andExpect(jsonPath("$.messages[1].content[0].text").value("患者电话[电话已隐去]"))
                .andExpect(jsonPath("$.messages[1].content[1].image_url.url")
                        .value("data:image/png;base64,dGVzdA=="))
                .andRespond(withSuccess(envelope("{\"findings\":[]}", "stop"), MediaType.APPLICATION_JSON));

        assertThat(client.vision("电话13812345678", List.of(
                Map.of("type", "text", "text", "患者电话13812345678"),
                Map.of("type", "image_url", "image_url", Map.of("url", "data:image/png;base64,dGVzdA=="))
        )).path("findings").isArray()).isTrue();
        server.verify();
    }

    private RestClient.Builder builderForServer() {
        var b = org.mockito.Mockito.spy(RestClient.builder());
        org.mockito.Mockito.doReturn(b).when(b).clone();
        org.mockito.Mockito.doAnswer(invocation -> {
            MockRestServiceServer bound = MockRestServiceServer.bindTo(b).build();
            if (server == null) server = bound; else flowServer = bound;
            return invocation.callRealMethod();
        }).when(b).build();
        return b;
    }

    private String envelope(String content, String finish) {
        try { return new ObjectMapper().writeValueAsString(Map.of("choices", List.of(
                Map.of("finish_reason", finish, "message", Map.of("content", content))))); }
        catch (Exception e) { throw new AssertionError(e); }
    }

    private static String sse(String... chunks) {
        StringBuilder b = new StringBuilder();
        for (String c : chunks) b.append("data: ").append(c).append("\n\n");
        return b.append("data: [DONE]\n\n").toString();
    }
    private static String delta(String text) {
        try { return new ObjectMapper().writeValueAsString(Map.of("choices", List.of(Map.of("delta", Map.of("content", text))))); }
        catch (Exception e) { throw new AssertionError(e); }
    }
    private static final String STOP = "{\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}],\"usage\":{\"completion_tokens\":42}}";

    @Test void assemblesStreamedContentAndReportsReceivedTokens() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andExpect(jsonPath("$.stream").value(true))
                .andRespond(withSuccess(sse(delta("{\"find"), delta("ings\":"), delta("[]}"), STOP), MediaType.TEXT_EVENT_STREAM));
        List<Integer> progress = new java.util.concurrent.CopyOnWriteArrayList<>();
        assertThat(client.vision("Return JSON", List.of(), progress::add).path("findings").isArray()).isTrue();
        // Throttled updates, but the last one is always the provider's exact usage count.
        assertThat(progress).isNotEmpty().isSorted();
        assertThat(progress.get(progress.size() - 1)).isEqualTo(42);
        server.verify();
    }

    @Test void rejectsStreamThatEndsWithoutFinishReason() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("data: " + delta("{\"findings\":[]}") + "\n\n", MediaType.TEXT_EVENT_STREAM));
        assertThatThrownBy(() -> client.vision("Return JSON", List.of(), t -> {})).hasMessageContaining("未正常完成");
        server.verify();
    }

    @Test void rejectsLengthLimitedStream() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess(sse(delta("{\"findings\":[]}"), "{\"choices\":[{\"delta\":{},\"finish_reason\":\"length\"}]}"), MediaType.TEXT_EVENT_STREAM));
        assertThatThrownBy(() -> client.vision("Return JSON", List.of(), t -> {})).hasMessageContaining("长度上限");
        server.verify();
    }

    @ParameterizedTest @ValueSource(strings = {"not json", "{\"error\":{\"message\":\"private-key\"}}"})
    void rejectsBrokenOrErrorStreamWithoutLeakingDetails(String chunk) {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess(sse(delta("{\"findings\":"), chunk), MediaType.TEXT_EVENT_STREAM));
        assertThatThrownBy(() -> client.vision("Return JSON", List.of(), t -> {})).isInstanceOf(BusinessException.class)
                .hasMessageNotContaining("private-key");
        server.verify();
    }

    @ParameterizedTest @CsvSource({"Qwen/Qwen3-VL-32B-Instruct,true", "Qwen/Qwen3-VL-30B-A3B-Instruct,false",
            "Qwen/Qwen3.6-35B-A3B,true", "zai-org/GLM-4.5V,false"})
    void sendsThinkingSwitchOnlyToModelsThatAcceptIt(String model, boolean expected) {
        assertThat(ExamModelClient.supportsThinkingSwitch(model)).isEqualTo(expected);
    }

    @Test void requestsJsonForTextWithoutUnsupportedThinkingOption() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.enable_thinking").doesNotExist())
                .andRespond(withSuccess(envelope("{}", "stop"), MediaType.APPLICATION_JSON));
        assertThat(client.text("Return JSON", "synthetic").isObject()).isTrue();
        server.verify();
    }

    @ParameterizedTest @ValueSource(strings = {"{\"findings\":[]}", "{\"findings\":["})
    void rejectsLengthLimitedOutputEvenWhenJsonLooksComplete(String content) {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess(envelope(content, "length"), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.vision("Return JSON", List.of())).hasMessageContaining("长度上限");
        server.verify();
    }

    @ParameterizedTest @ValueSource(strings = {"[]", "{} {}", "{} trailing text", "{\"findings\":[],\"findings\":[1]}", "<think>reasoning</think>{}", "{\"findings\":["})
    void refusesToSalvageAmbiguousOrIncompleteOutput(String content) {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess(envelope(content, "stop"), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.vision("Return JSON", List.of())).hasMessageContaining("格式无效");
        server.verify();
    }

    @ParameterizedTest @ValueSource(strings = {"```json\n{\"findings\":[]}\n```", "```JSON\n{\"findings\":[]}\n```"})
    void acceptsOnlyCompleteJsonInsideWrappingFence(String content) {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess(envelope(content, "stop"), MediaType.APPLICATION_JSON));
        assertThat(client.vision("Return JSON", List.of()).path("findings").isArray()).isTrue();
        server.verify();
    }

    @Test void doesNotTreatReasoningAsFinalContent() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":null,\"reasoning_content\":\"private reasoning\"}}]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.vision("Return JSON", List.of())).hasMessageContaining("未返回结果正文")
                .hasMessageNotContaining("private reasoning");
        server.verify();
    }

    @Test void recoversOnceFromEarlyConnectionResetWithoutChangingRequest() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withException(new java.net.SocketException("reset")));
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.messages[1].content").value("same facts"))
                .andRespond(withSuccess(envelope("{\"impression\":\"unchanged facts\"}", "stop"), MediaType.APPLICATION_JSON));
        assertThat(client.text("Return JSON", "same facts").path("impression").asText()).isEqualTo("unchanged facts");
        server.verify();
    }

    @Test void limitsRetryToEarlyFirstFailureAndPreservesInterruption() {
        var reset = new org.springframework.web.client.ResourceAccessException("unlogged", new java.net.SocketException());
        assertThat(ExamModelClient.canRetryConnection(1, 5000, reset)).isTrue();
        assertThat(ExamModelClient.canRetryConnection(2, 5000, reset)).isFalse();
        assertThat(ExamModelClient.canRetryConnection(1, 30_000, reset)).isFalse();
        assertThat(ExamModelClient.canRetryConnection(1, 120_000, reset)).isFalse();
        assertThat(ExamModelClient.canRetryConnection(1, 100, new org.springframework.web.client.ResourceAccessException(
                "unlogged", new java.io.InterruptedIOException()))).isFalse();
    }

    @Test void doesNotRetryTlsHandshakeFailure() {
        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withException(new javax.net.ssl.SSLHandshakeException("private certificate detail")));
        assertThatThrownBy(() -> client.text("Return JSON", "synthetic")).hasMessageContaining("安全连接失败")
                .hasMessageNotContaining("private certificate detail");
        server.verify();
    }

    @Test void distinguishesTimeoutFromOtherConnectionFailures() {
        server.expect(org.springframework.test.web.client.ExpectedCount.twice(), requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withException(new java.net.SocketTimeoutException("private detail")));
        assertThatThrownBy(() -> client.text("Return JSON", "synthetic")).hasMessageContaining("等待模型连接或响应超时");
        server.verify();
    }
}
