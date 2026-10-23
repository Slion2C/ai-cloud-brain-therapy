package com.cloudbrain.ai.springai;

import com.cloudbrain.config.AiRagProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiCompatibleChatModelTest {

    private final AiRagProperties properties = new AiRagProperties();

    @Test
    void readsStringContentWithoutMapMessageConversion() throws Exception {
        RestClient.Builder builder = builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleChatModel model = new OpenAiCompatibleChatModel(properties, builder, new ObjectMapper());

        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess(envelope(Map.of("content", "管理建议")), MediaType.APPLICATION_JSON));

        assertThat(model.call(new Prompt("分析数据")).getResult().getOutput().getText()).isEqualTo("管理建议");
        server.verify();
    }

    @Test
    void joinsArrayContentParts() {
        RestClient.Builder builder = builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleChatModel model = new OpenAiCompatibleChatModel(properties, builder, new ObjectMapper());

        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"content\":[{\"type\":\"text\",\"text\":\"事实\"},{\"type\":\"text\",\"text\":\"；建议\"}]}}]}",
                        MediaType.APPLICATION_JSON));

        assertThat(model.call(new Prompt("分析数据")).getResult().getOutput().getText()).isEqualTo("事实；建议");
        server.verify();
    }

    @Test
    void doesNotLeakApiKeyWhenHttpCallFails() {
        RestClient.Builder builder = builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleChatModel model = new OpenAiCompatibleChatModel(properties, builder, new ObjectMapper());

        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withStatus(HttpStatusCode.valueOf(401))
                        .body("{\"error\":{\"message\":\"invalid api key sk-test-key\"}}"));

        assertThatThrownBy(() -> model.call(new Prompt("分析数据")))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("模型服务拒绝访问（HTTP 401）")
                .hasMessageNotContaining("sk-test-key");
        server.verify();
    }

    @Test
    void reportsMalformedResponseAsReadableFormatError() {
        RestClient.Builder builder = builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleChatModel model = new OpenAiCompatibleChatModel(properties, builder, new ObjectMapper());

        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> model.call(new Prompt("分析数据")))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("响应格式错误");
        server.verify();
    }

    @Test
    void acceptsPlainTextProviderResponse() {
        RestClient.Builder builder = builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleChatModel model = new OpenAiCompatibleChatModel(properties, builder, new ObjectMapper());

        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("plain answer", MediaType.TEXT_PLAIN));

        assertThat(model.call(new Prompt("分析数据")).getResult().getOutput().getText()).isEqualTo("plain answer");
        server.verify();
    }

    @Test
    void joinsSseCompatibleChunks() {
        RestClient.Builder builder = builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleChatModel model = new OpenAiCompatibleChatModel(properties, builder, new ObjectMapper());

        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("""
                        data: {"choices":[{"delta":{"content":"fact"}}]}
                        data: {"choices":[{"delta":{"content":";advice"}}]}
                        data: [DONE]
                        """, MediaType.TEXT_EVENT_STREAM));

        assertThat(model.call(new Prompt("分析数据")).getResult().getOutput().getText()).isEqualTo("fact;advice");
        server.verify();
    }

    @Test
    void rejectsHtmlProviderResponseWithReadableMessage() {
        RestClient.Builder builder = builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleChatModel model = new OpenAiCompatibleChatModel(properties, builder, new ObjectMapper());

        server.expect(requestTo("https://model.example/v1/chat/completions"))
                .andRespond(withSuccess("<html>blocked sk-test-key</html>", MediaType.TEXT_HTML));

        assertThatThrownBy(() -> model.call(new Prompt("分析数据")))
                .isInstanceOf(LlmProviderException.class)
                .hasMessageContaining("非 JSON 页面")
                .hasMessageNotContaining("sk-test-key");
        server.verify();
    }

    private RestClient.Builder builder() {
        properties.getLlm().setBaseUrl("https://model.example/v1");
        properties.getLlm().setApiKey("sk-test-key");
        return RestClient.builder();
    }

    private String envelope(Map<String, String> message) throws Exception {
        return new ObjectMapper().writeValueAsString(Map.of(
                "choices", List.of(Map.of("message", message))
        ));
    }
}
