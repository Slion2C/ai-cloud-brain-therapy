package com.cloudbrain.ai.springai;

import com.cloudbrain.ai.llm.dto.LlmCallResult;

public interface CloudBrainChatClient {

    LlmCallResult chat(String prompt);
}
