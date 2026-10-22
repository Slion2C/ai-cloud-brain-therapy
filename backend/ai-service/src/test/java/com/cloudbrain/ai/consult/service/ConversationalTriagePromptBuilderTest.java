package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.triage.domain.TriageMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ConversationalTriagePromptBuilderTest {

    private ConversationalTriagePromptBuilder builder() {
        AiPromptTemplateService templates = mock(AiPromptTemplateService.class);
        when(templates.getTemplateOrDefault(anyString(), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        return new ConversationalTriagePromptBuilder(templates);
    }

    @Test
    void forcesConclusionWhenPatientHasSpokenThreeTimes() {
        ConversationalTriagePromptBuilder builder = builder();
        String prompt = builder.build(List.of(
                new TriageMessage(null, null, "PATIENT", null, "我头痛"),
                new TriageMessage(null, null, "AI", null, "持续多久了？"),
                new TriageMessage(null, null, "PATIENT", null, "3天了")
        ), List.of(), List.of("神经内科"), 3);
        assertTrue(prompt.contains("本轮必须 ready=true 给出分诊结论"));
    }

    @Test
    void doesNotForceConclusionBeforeThirdPatientTurn() {
        ConversationalTriagePromptBuilder builder = builder();
        String prompt = builder.build(List.of(
                new TriageMessage(null, null, "PATIENT", null, "我头痛")
        ), List.of(), List.of("神经内科"), 1);
        assertFalse(prompt.contains("本轮必须 ready=true 给出分诊结论"));
    }

    @Test
    void systemPromptForbidsRepeatedAndNegativeFollowUps() {
        ConversationalTriagePromptBuilder builder = builder();
        String prompt = builder.build(List.of(
                new TriageMessage(null, null, "PATIENT", null, "我头痛")
        ), List.of(), List.of(), 1);
        assertTrue(prompt.contains("已问过、或用户已回答过的问题，不得再追问"));
        assertTrue(prompt.contains("最多追问 2 轮"));
        assertTrue(prompt.contains("视为该项阴性"));
    }
}
