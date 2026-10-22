package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.triage.domain.TriageMessage;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ConversationalTriageHistoryPrivacyTest {
    @Test
    void symptomsAndDurationSurviveBothRedactionPassesWhileIdentifiersAreMasked() {
        AiPromptTemplateService templates = mock(AiPromptTemplateService.class);
        when(templates.getTemplateOrDefault(anyString(), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        var builder = new ConversationalTriagePromptBuilder(templates);
        String prompt = builder.build(List.of(
                new TriageMessage(null, null, "PATIENT", null, "我的头痛，姓名：张三，电话13800138000"),
                new TriageMessage(null, null, "AI", null, "持续多久了？"),
                new TriageMessage(null, null, "PATIENT", null, "3天了")
        ), List.of(), List.of("神经内科"), 2);
        String redacted = PromptRedactor.redact(PromptRedactor.redact(prompt, List.of("张三")));
        assertTrue(redacted.contains("我的头痛"));
        assertTrue(redacted.contains("3天了"));
        assertTrue(redacted.contains("持续多久了"));
        assertFalse(redacted.contains("张三"));
        assertFalse(redacted.contains("13800138000"));
    }
}
