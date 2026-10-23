package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiFunctionCallRequest;
import com.cloudbrain.ai.functioncall.dto.AiFunctionCallResponse;
import com.cloudbrain.ai.functioncall.dto.AiToolCallResponse;
import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.ai.functioncall.dto.FunctionToolDefinition;
import com.cloudbrain.ai.functioncall.dto.RealToolCallResult;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AiFunctionCallingService {

    private static final String MODE_REAL_MODEL_TOOL_CALL = "REAL_MODEL_TOOL_CALL";
    private static final String MODE_PRECOLLECTED_TOOL_CONTEXT = "PRECOLLECTED_TOOL_CONTEXT";

    private final DepartmentDoctorToolService departmentDoctorToolService;
    private final RegistrationToolService registrationToolService;
    private final DrugSafetyToolService drugSafetyToolService;
    private final PatientClinicalToolService patientClinicalToolService;
    private final LlmClientService llmClientService;
    private final AiCallLogService aiCallLogService;
    private final OpenAiCompatibleToolCallingClient toolCallingClient;
    private final ObjectMapper objectMapper;

    public AiFunctionCallingService(DepartmentDoctorToolService departmentDoctorToolService,
                                    RegistrationToolService registrationToolService,
                                    DrugSafetyToolService drugSafetyToolService,
                                    PatientClinicalToolService patientClinicalToolService,
                                    LlmClientService llmClientService,
                                    AiCallLogService aiCallLogService,
                                    OpenAiCompatibleToolCallingClient toolCallingClient,
                                    ObjectMapper objectMapper) {
        this.departmentDoctorToolService = departmentDoctorToolService;
        this.registrationToolService = registrationToolService;
        this.drugSafetyToolService = drugSafetyToolService;
        this.patientClinicalToolService = patientClinicalToolService;
        this.llmClientService = llmClientService;
        this.aiCallLogService = aiCallLogService;
        this.toolCallingClient = toolCallingClient;
        this.objectMapper = objectMapper;
    }

    public AiFunctionCallResponse callAsDoctor(AiFunctionCallRequest request, DoctorAccount doctorAccount) {
        if (doctorAccount == null) {
            throw new BusinessException(403, "缺少医生身份");
        }
        return execute(request, doctorAccount, false);
    }

    public AiFunctionCallResponse callAsAdmin(AiFunctionCallRequest request) {
        return execute(request, null, true);
    }

    private AiFunctionCallResponse execute(AiFunctionCallRequest request, DoctorAccount doctorAccount, boolean adminAccess) {
        long startedAt = System.currentTimeMillis();
        String scene = normalizeScene(request == null ? null : request.scene());
        String prompt = request == null ? null : request.prompt();
        Map<String, Long> contextIds = request == null ? null : request.contextIds();
        if (scene.isBlank()) {
            throw new BusinessException(400, "scene 不能为空");
        }
        if (prompt == null || prompt.isBlank()) {
            throw new BusinessException(400, "prompt 不能为空");
        }

        ToolExecutionRecorder recorder = new ToolExecutionRecorder(scene, contextIds, doctorAccount, adminAccess, prompt);
        RealToolCallResult realCallResult = toolCallingClient.callWithTools(
                buildRealToolPrompt(scene, prompt, contextIds),
                toolDefinitions(),
                recorder::execute
        );
        if (realCallResult.success() && realCallResult.toolCallUsed()) {
            String content = realCallResult.content() == null || realCallResult.content().isBlank()
                    ? "真实模型已完成工具调用，但未返回有效总结。"
                    : realCallResult.content();
            logRealFunctionCall(startedAt, scene, prompt, recorder.results(), realCallResult, content);
            return new AiFunctionCallResponse(
                    content,
                    recorder.results().stream().map(this::toResponse).toList(),
                    true,
                    false,
                    MODE_REAL_MODEL_TOOL_CALL,
                    true,
                    null
            );
        }

        AiFunctionCallResponse fallback = executePrecollectedMode(startedAt, scene, prompt, contextIds,
                doctorAccount, adminAccess, realCallResult.errorMessage());
        return new AiFunctionCallResponse(
                fallback.content(),
                fallback.toolCalls(),
                fallback.modelUsed(),
                fallback.mockUsed(),
                MODE_PRECOLLECTED_TOOL_CONTEXT,
                false,
                realCallResult.errorMessage()
        );
    }

    private AiFunctionCallResponse executePrecollectedMode(long startedAt,
                                                           String scene,
                                                           String prompt,
                                                           Map<String, Long> contextIds,
                                                           DoctorAccount doctorAccount,
                                                           boolean adminAccess,
                                                           String fallbackReason) {
        List<AiToolResult> toolResults = collectToolResults(scene, contextIds, doctorAccount, adminAccess, prompt);
        String toolContext = buildToolContext(toolResults);
        String finalPrompt = "你正在执行医疗 AI 工具调用场景：" + scene
                + "。请基于用户问题和后端工具返回的业务数据，给出辅助性回答，不得替代医生诊断，不得执行写操作。\n"
                + "用户问题：" + prompt + "\n"
                + "工具结果：\n" + toolContext;

        LlmCallResult callResult = llmClientService.chat(finalPrompt);
        boolean modelSuccess = callResult.success() && callResult.content() != null && !callResult.content().isBlank();
        String content = modelSuccess ? callResult.content() : mockContent(scene, prompt, toolContext,
                fallbackReason == null ? callResult.errorMessage() : fallbackReason + "；" + callResult.errorMessage());
        boolean mockUsed = !modelSuccess;
        logPrecollectedFunctionCall(startedAt, scene, prompt, toolResults, callResult, mockUsed, content, fallbackReason);
        return new AiFunctionCallResponse(
                content,
                toolResults.stream().map(this::toResponse).toList(),
                modelSuccess,
                mockUsed,
                MODE_PRECOLLECTED_TOOL_CONTEXT,
                false,
                fallbackReason
        );
    }

    private String buildRealToolPrompt(String scene, String prompt, Map<String, Long> contextIds) {
        return "场景：" + scene + "\n"
                + "用户问题：" + prompt + "\n"
                + "系统已绑定与当前授权请求对应的上下文。不要索要、猜测或输出内部患者/挂号编号；"
                + "调用患者工具时参数可以留空，服务端会使用已绑定的授权上下文。\n"
                + "请你自主判断需要调用哪些查询工具。";
    }

    private List<FunctionToolDefinition> toolDefinitions() {
        return List.of(
                new FunctionToolDefinition(
                        "department_doctor_query",
                        "查询已启用科室、科室医生和医生专长。departmentId 为空时返回科室列表。",
                        objectSchema(Map.of("departmentId", nullableLong("科室 ID，可为空")))
                ),
                new FunctionToolDefinition(
                        "registration_queue_query",
                        "查询指定医生今日挂号人数、待处理人数和预计等待时间。",
                        objectSchema(Map.of("doctorId", longSchema("医生 ID")))
                ),
                new FunctionToolDefinition(
                        "drug_safety_query",
                        "查询患者过敏史、当前用药与药品列表之间的禁忌或相互作用风险。",
                        objectSchema(Map.of(
                                "patientId", nullableLong("患者 ID，可为空；为空时尝试使用上下文"),
                                "registrationId", nullableLong("挂号 ID，可为空；用于医生权限校验"),
                                "drugNames", arraySchema("药品名称列表")
                        ))
                ),
                new FunctionToolDefinition(
                        "patient_clinical_context_query",
                        "查询授权患者的最近分诊、病历、处方、检查和检验摘要。",
                        objectSchema(Map.of(
                                "patientId", nullableLong("患者 ID，可为空"),
                                "registrationId", nullableLong("挂号 ID，可为空；用于医生权限校验")
                        ))
                )
        );
    }

    private Map<String, Object> objectSchema(Map<String, Object> properties) {
        return Map.of(
                "type", "object",
                "properties", properties,
                "additionalProperties", false
        );
    }

    private Map<String, Object> longSchema(String description) {
        return Map.of("type", "integer", "description", description);
    }

    private Map<String, Object> nullableLong(String description) {
        return Map.of("type", List.of("integer", "null"), "description", description);
    }

    private Map<String, Object> arraySchema(String description) {
        return Map.of(
                "type", "array",
                "description", description,
                "items", Map.of("type", "string")
        );
    }

    private List<AiToolResult> collectToolResults(String scene,
                                                  Map<String, Long> contextIds,
                                                  DoctorAccount doctorAccount,
                                                  boolean adminAccess,
                                                  String prompt) {
        List<AiToolResult> results = new ArrayList<>();
        Long departmentId = getLong(contextIds, "departmentId");
        Long doctorId = getLong(contextIds, "doctorId");
        Long patientId = getLong(contextIds, "patientId");
        Long registrationId = getLong(contextIds, "registrationId");

        if (scene.contains("triage") || scene.contains("registration") || scene.contains("doctor")) {
            results.add(departmentDoctorToolService.queryDepartmentsAndDoctors(departmentId));
            if (doctorId != null) {
                results.add(registrationToolService.queryQueueEstimate(doctorId));
            }
        }

        if (scene.contains("record") || scene.contains("prescription") || scene.contains("exam")
                || scene.contains("lab") || scene.contains("health") || patientId != null || registrationId != null) {
            AuthInternalClient.PatientSummary patient = patientClinicalToolService.requireAuthorizedPatient(patientId, registrationId, doctorAccount, adminAccess);
            results.add(patientClinicalToolService.queryClinicalSummary(patient));
            if (scene.contains("prescription")) {
                results.add(drugSafetyToolService.checkDrugSafety(patient, extractDrugNames(prompt)));
            }
        }

        if (results.isEmpty()) {
            results.add(departmentDoctorToolService.queryDepartmentsAndDoctors(departmentId));
        }
        return results;
    }

    private AiToolResult executeTool(String toolName,
                                     String argumentsJson,
                                     String scene,
                                     Map<String, Long> defaultContextIds,
                                     DoctorAccount doctorAccount,
                                     boolean adminAccess,
                                     String prompt) {
        Map<String, Object> arguments = parseArguments(argumentsJson);
        Long departmentId = firstLong(arguments, defaultContextIds, "departmentId");
        Long doctorId = firstLong(arguments, defaultContextIds, "doctorId");
        Long patientId = firstLong(arguments, defaultContextIds, "patientId");
        Long registrationId = firstLong(arguments, defaultContextIds, "registrationId");
        try {
            return switch (toolName) {
                case "department_doctor_query" -> departmentDoctorToolService.queryDepartmentsAndDoctors(departmentId);
                case "registration_queue_query" -> registrationToolService.queryQueueEstimate(doctorId);
                case "patient_clinical_context_query" -> {
                    AuthInternalClient.PatientSummary patient = patientClinicalToolService.requireAuthorizedPatient(patientId, registrationId, doctorAccount, adminAccess);
                    yield patientClinicalToolService.queryClinicalSummary(patient);
                }
                case "drug_safety_query" -> {
                    AuthInternalClient.PatientSummary patient = patientClinicalToolService.requireAuthorizedPatient(patientId, registrationId, doctorAccount, adminAccess);
                    yield drugSafetyToolService.checkDrugSafety(patient, extractDrugNames(arguments, prompt));
                }
                default -> AiToolResult.failure(toolName, argumentsJson, "未知工具：" + toolName);
            };
        } catch (BusinessException exception) {
            return AiToolResult.failure(toolName, argumentsJson, exception.getMessage());
        } catch (RuntimeException exception) {
            return AiToolResult.failure(toolName, argumentsJson, "工具执行失败：" + exception.getMessage());
        }
    }

    private Map<String, Object> parseArguments(String argumentsJson) {
        if (argumentsJson == null || argumentsJson.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(argumentsJson, new TypeReference<>() {
            });
        } catch (Exception ignored) {
            return Map.of();
        }
    }

    private Long firstLong(Map<String, Object> arguments, Map<String, Long> contextIds, String key) {
        Long value = toLong(arguments.get(key));
        return value == null ? getLong(contextIds, key) : value;
    }

    private Long getLong(Map<String, Long> values, String key) {
        return values == null ? null : values.get(key);
    }

    private Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String string && !string.isBlank()) {
            try {
                return Long.parseLong(string.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private List<String> extractDrugNames(Map<String, Object> arguments, String prompt) {
        Object drugNames = arguments.get("drugNames");
        if (drugNames instanceof List<?> list) {
            List<String> values = list.stream()
                    .map(value -> value == null ? "" : value.toString().trim())
                    .filter(value -> !value.isBlank())
                    .toList();
            if (!values.isEmpty()) {
                return values;
            }
        }
        return extractDrugNames(prompt);
    }

    private List<String> extractDrugNames(String prompt) {
        String normalized = prompt == null ? "" : prompt
                .replace("，", ",")
                .replace("、", ",")
                .replace("；", ",")
                .replace(";", ",");
        List<String> candidates = Arrays.stream(normalized.split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .filter(value -> value.contains("片") || value.contains("胶囊") || value.contains("青霉素")
                        || value.contains("甘露醇") || value.contains("氨甲环酸") || value.contains("阿司匹林"))
                .toList();
        return candidates.isEmpty() ? List.of(prompt == null ? "" : prompt.trim()) : candidates;
    }

    private String buildToolContext(List<AiToolResult> results) {
        return results.stream()
                .map(result -> "[" + result.toolName() + "] "
                        + (result.success() ? result.resultSummary() : "调用失败：" + result.errorMessage()))
                .reduce((left, right) -> left + "\n" + right)
                .orElse("无工具结果");
    }

    private String mockContent(String scene, String prompt, String toolContext, String errorMessage) {
        return "当前场景已完成后端 Function Calling 工具查询，但真实模型不可用、未触发工具调用或调用失败，已返回规则降级结果。"
                + "\n场景：" + scene
                + "\n问题：" + prompt
                + "\n工具依据：\n" + toolContext
                + "\n降级原因：" + (errorMessage == null || errorMessage.isBlank() ? "未配置或未启用真实模型" : errorMessage);
    }

    private void logRealFunctionCall(long startedAt,
                                     String scene,
                                     String prompt,
                                     List<AiToolResult> toolResults,
                                     RealToolCallResult realCallResult,
                                     String content) {
        aiCallLogService.log(
                "FUNCTION_CALL_REAL_MODEL_" + scene.toUpperCase(Locale.ROOT),
                realCallResult.model(),
                true,
                false,
                false,
                "prompt=" + prompt + "；tools=" + toolResults.stream().map(AiToolResult::toolName).toList(),
                content,
                null,
                System.currentTimeMillis() - startedAt
        );
        logToolResults(toolResults);
    }

    private void logPrecollectedFunctionCall(long startedAt,
                                             String scene,
                                             String prompt,
                                             List<AiToolResult> toolResults,
                                             LlmCallResult callResult,
                                             boolean mockUsed,
                                             String content,
                                             String fallbackReason) {
        aiCallLogService.log(
                "FUNCTION_CALL_PRECOLLECTED_" + scene.toUpperCase(Locale.ROOT),
                callResult.model(),
                !mockUsed,
                mockUsed,
                false,
                "prompt=" + prompt + "；tools=" + toolResults.stream().map(AiToolResult::toolName).toList(),
                content,
                mockUsed ? fallbackReason : null,
                System.currentTimeMillis() - startedAt
        );
        logToolResults(toolResults);
    }

    private void logToolResults(List<AiToolResult> toolResults) {
        for (AiToolResult result : toolResults) {
            aiCallLogService.log(
                    "FUNCTION_TOOL_" + result.toolName().toUpperCase(Locale.ROOT),
                    "BUSINESS_TOOL",
                    false,
                    false,
                    false,
                    result.argumentsSummary(),
                    result.resultSummary(),
                    result.errorMessage(),
                    0
            );
        }
    }

    private AiToolCallResponse toResponse(AiToolResult result) {
        return new AiToolCallResponse(
                result.toolName(),
                result.argumentsSummary(),
                result.resultSummary(),
                result.success(),
                result.errorMessage()
        );
    }

    private String normalizeScene(String scene) {
        return scene == null ? "" : scene.trim().toLowerCase(Locale.ROOT);
    }

    private class ToolExecutionRecorder {
        private final String scene;
        private final Map<String, Long> contextIds;
        private final DoctorAccount doctorAccount;
        private final boolean adminAccess;
        private final String prompt;
        private final List<AiToolResult> results = new ArrayList<>();

        private ToolExecutionRecorder(String scene,
                                      Map<String, Long> contextIds,
                                      DoctorAccount doctorAccount,
                                      boolean adminAccess,
                                      String prompt) {
            this.scene = scene;
            this.contextIds = contextIds;
            this.doctorAccount = doctorAccount;
            this.adminAccess = adminAccess;
            this.prompt = prompt;
        }

        private String execute(String toolName, String argumentsJson) {
            AiToolResult result = executeTool(toolName, argumentsJson, scene, contextIds, doctorAccount, adminAccess, prompt);
            results.add(result);
            return result.success() ? result.resultSummary() : "工具调用失败：" + result.errorMessage();
        }

        private List<AiToolResult> results() {
            return results;
        }
    }
}
