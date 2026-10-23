package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.springai.CloudBrainChatClient;
import org.springframework.stereotype.Service;

@Service
public class LlmClientService {

    private final CloudBrainChatClient chatClient;

    public LlmClientService(CloudBrainChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /** Every text prompt passes PromptRedactor before it reaches the external model. */
    public LlmCallResult chat(String prompt) {
        return chatClient.chat(PromptRedactor.redact(prompt));
    }
}
