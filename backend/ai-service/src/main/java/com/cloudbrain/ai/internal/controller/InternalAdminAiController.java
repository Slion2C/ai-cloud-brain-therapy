package com.cloudbrain.ai.internal.controller;

import com.cloudbrain.ai.config.service.AiProviderConfigService;
import com.cloudbrain.ai.log.domain.AiCallLog;
import com.cloudbrain.ai.log.repository.AiCallLogRepository;
import com.cloudbrain.ai.prompt.domain.AiPromptTemplate;
import com.cloudbrain.ai.prompt.repository.AiPromptTemplateRepository;
import com.cloudbrain.ai.rag.service.RagDocumentManagementService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AiInternalClient.AiConfigSaveRequest;
import com.cloudbrain.common.internal.client.AiInternalClient.AiPromptSaveRequest;
import com.cloudbrain.common.internal.client.AiInternalClient.AiPromptStatusRequest;
import com.cloudbrain.common.internal.client.AiInternalClient.ClinicalIndicatorRuleSaveRequest;
import com.cloudbrain.common.internal.client.AiInternalClient.DiseaseRuleSaveRequest;
import com.cloudbrain.common.internal.client.AiInternalClient.RagDocumentStatusRequest;
import com.cloudbrain.common.internal.client.AiInternalClient.RuleStatusRequest;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.rule.domain.ClinicalIndicatorRule;
import com.cloudbrain.rule.domain.DiseaseRule;
import com.cloudbrain.rule.repository.ClinicalIndicatorRuleRepository;
import com.cloudbrain.rule.repository.DiseaseRuleRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/internal/admin")
public class InternalAdminAiController {

    private final AiCallLogRepository aiCallLogRepository;
    private final AiPromptTemplateRepository aiPromptTemplateRepository;
    private final DiseaseRuleRepository diseaseRuleRepository;
    private final ClinicalIndicatorRuleRepository clinicalIndicatorRuleRepository;
    private final AiProviderConfigService aiProviderConfigService;
    private final RagDocumentManagementService ragDocumentManagementService;

    public InternalAdminAiController(AiCallLogRepository aiCallLogRepository,
                                     AiPromptTemplateRepository aiPromptTemplateRepository,
                                     DiseaseRuleRepository diseaseRuleRepository,
                                     ClinicalIndicatorRuleRepository clinicalIndicatorRuleRepository,
                                     AiProviderConfigService aiProviderConfigService,
                                     RagDocumentManagementService ragDocumentManagementService) {
        this.aiCallLogRepository = aiCallLogRepository;
        this.aiPromptTemplateRepository = aiPromptTemplateRepository;
        this.diseaseRuleRepository = diseaseRuleRepository;
        this.clinicalIndicatorRuleRepository = clinicalIndicatorRuleRepository;
        this.aiProviderConfigService = aiProviderConfigService;
        this.ragDocumentManagementService = ragDocumentManagementService;
    }

    @GetMapping("/ai-logs")
    public Result<List<AiCallLogSummaryResponse>> aiLogs() {
        return Result.success(aiCallLogRepository.findAll(
                        PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "createdAt"))).stream()
                .map(AiCallLogSummaryResponse::from)
                .toList());
    }

    @GetMapping("/ai-prompts")
    public Result<List<AiPromptTemplateSummaryResponse>> aiPrompts() {
        return Result.success(aiPromptTemplateRepository.findAll(Sort.by(Sort.Direction.ASC, "scene")).stream()
                .map(AiPromptTemplateSummaryResponse::from)
                .toList());
    }

    @PostMapping("/ai-prompts/save")
    public Result<AiPromptTemplateSummaryResponse> saveAiPrompt(@RequestBody AiPromptSaveRequest request) {
        String scene = normalizeRequired(request.scene(), "Prompt 场景不能为空");
        String name = normalizeRequired(request.name(), "Prompt 名称不能为空");
        String templateContent = normalizeRequired(request.templateContent(), "Prompt 内容不能为空");
        AiPromptTemplate template;
        if (request.id() == null) {
            if (aiPromptTemplateRepository.existsByScene(scene)) {
                throw new BusinessException(400, "Prompt 场景已存在");
            }
            template = new AiPromptTemplate(scene, name, templateContent);
        } else {
            template = aiPromptTemplateRepository.findById(request.id())
                    .orElseThrow(() -> new BusinessException(404, "Prompt 模板不存在"));
            if (!template.getScene().equals(scene)) {
                throw new BusinessException(400, "Prompt 场景不允许修改");
            }
        }
        template.update(name, templateContent, normalizeOptional(request.version()), request.enabled());
        return Result.success(AiPromptTemplateSummaryResponse.from(aiPromptTemplateRepository.save(template)));
    }

    @PostMapping("/ai-prompts/status")
    public Result<AiPromptTemplateSummaryResponse> updateAiPromptStatus(@RequestBody AiPromptStatusRequest request) {
        if (request.id() == null) {
            throw new BusinessException(400, "Prompt ID 不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        AiPromptTemplate template = aiPromptTemplateRepository.findById(request.id())
                .orElseThrow(() -> new BusinessException(404, "Prompt 模板不存在"));
        template.setEnabled(request.enabled());
        return Result.success(AiPromptTemplateSummaryResponse.from(aiPromptTemplateRepository.save(template)));
    }

    @GetMapping("/disease-rules")
    public Result<List<DiseaseRuleSummaryResponse>> diseaseRules(@RequestParam(required = false) String keyword) {
        String normalized = normalizeOptional(keyword);
        return Result.success(diseaseRuleRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(rule -> normalized == null || containsRuleText(normalized, rule.getDiseaseName(),
                        rule.getAliases(), rule.getDepartmentName(), rule.getSymptomKeywords()))
                .map(DiseaseRuleSummaryResponse::from)
                .toList());
    }

    @PostMapping("/disease-rules/save")
    public Result<DiseaseRuleSummaryResponse> saveDiseaseRule(@RequestBody DiseaseRuleSaveRequest request) {
        String diseaseName = normalizeRequired(request.diseaseName(), "疾病名称不能为空");
        DiseaseRule rule;
        if (request.id() == null) {
            diseaseRuleRepository.findByDiseaseName(diseaseName).ifPresent(existing -> {
                throw new BusinessException(400, "疾病规则已存在");
            });
            rule = new DiseaseRule(diseaseName);
        } else {
            rule = diseaseRuleRepository.findById(request.id())
                    .orElseThrow(() -> new BusinessException(404, "疾病规则不存在"));
            diseaseRuleRepository.findByDiseaseName(diseaseName)
                    .filter(existing -> !existing.getId().equals(request.id()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "疾病规则已存在");
                    });
        }
        rule.update(diseaseName, normalizeOptional(request.aliases()), normalizeOptional(request.departmentName()),
                normalizeOptional(request.symptomKeywords()), normalizeOptional(request.riskLevel()),
                normalizeOptional(request.dietAdvice()), normalizeOptional(request.lifestyleAdvice()),
                normalizeOptional(request.exerciseAdvice()), normalizeOptional(request.medicationNotes()),
                normalizeOptional(request.followUpReminder()), request.enabled());
        return Result.success(DiseaseRuleSummaryResponse.from(diseaseRuleRepository.save(rule)));
    }

    @PostMapping("/disease-rules/status")
    public Result<DiseaseRuleSummaryResponse> updateDiseaseRuleStatus(@RequestBody RuleStatusRequest request) {
        if (request.id() == null || request.enabled() == null) {
            throw new BusinessException(400, "规则 ID 和启用状态不能为空");
        }
        DiseaseRule rule = diseaseRuleRepository.findById(request.id())
                .orElseThrow(() -> new BusinessException(404, "疾病规则不存在"));
        rule.setEnabled(request.enabled());
        return Result.success(DiseaseRuleSummaryResponse.from(diseaseRuleRepository.save(rule)));
    }

    @GetMapping("/indicator-rules")
    public Result<List<ClinicalIndicatorRuleSummaryResponse>> indicatorRules(@RequestParam(required = false) String resultType,
                                                                             @RequestParam(required = false) String keyword) {
        String type = normalizeOptional(resultType);
        String normalized = normalizeOptional(keyword);
        return Result.success(clinicalIndicatorRuleRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(rule -> type == null || rule.getResultType().equalsIgnoreCase(type))
                .filter(rule -> normalized == null || containsRuleText(normalized, rule.getItemName(),
                        rule.getIndicatorName(), rule.getAbnormalKeywords(), rule.getExplanation(), rule.getSuggestion()))
                .map(ClinicalIndicatorRuleSummaryResponse::from)
                .toList());
    }

    @PostMapping("/indicator-rules/save")
    public Result<ClinicalIndicatorRuleSummaryResponse> saveIndicatorRule(@RequestBody ClinicalIndicatorRuleSaveRequest request) {
        String resultType = normalizeRequired(request.resultType(), "结果类型不能为空").toUpperCase();
        if (!List.of("EXAM", "LAB").contains(resultType)) {
            throw new BusinessException(400, "结果类型必须为 EXAM 或 LAB");
        }
        String itemName = normalizeRequired(request.itemName(), "项目名称不能为空");
        String indicatorName = normalizeRequired(request.indicatorName(), "指标名称不能为空");
        ClinicalIndicatorRule rule;
        if (request.id() == null) {
            clinicalIndicatorRuleRepository.findByResultTypeAndItemNameAndIndicatorName(resultType, itemName, indicatorName)
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "指标规则已存在");
                    });
            rule = new ClinicalIndicatorRule(resultType, itemName, indicatorName);
        } else {
            rule = clinicalIndicatorRuleRepository.findById(request.id())
                    .orElseThrow(() -> new BusinessException(404, "指标规则不存在"));
            clinicalIndicatorRuleRepository.findByResultTypeAndItemNameAndIndicatorName(resultType, itemName, indicatorName)
                    .filter(existing -> !existing.getId().equals(request.id()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "指标规则已存在");
                    });
        }
        rule.update(resultType, itemName, indicatorName, normalizeOptional(request.normalRange()),
                normalizeOptional(request.abnormalKeywords()), normalizeOptional(request.riskLevel()),
                normalizeOptional(request.explanation()), normalizeOptional(request.suggestion()), request.enabled());
        return Result.success(ClinicalIndicatorRuleSummaryResponse.from(clinicalIndicatorRuleRepository.save(rule)));
    }

    @PostMapping("/indicator-rules/status")
    public Result<ClinicalIndicatorRuleSummaryResponse> updateIndicatorRuleStatus(@RequestBody RuleStatusRequest request) {
        if (request.id() == null || request.enabled() == null) {
            throw new BusinessException(400, "规则 ID 和启用状态不能为空");
        }
        ClinicalIndicatorRule rule = clinicalIndicatorRuleRepository.findById(request.id())
                .orElseThrow(() -> new BusinessException(404, "指标规则不存在"));
        rule.setEnabled(request.enabled());
        return Result.success(ClinicalIndicatorRuleSummaryResponse.from(clinicalIndicatorRuleRepository.save(rule)));
    }

    @GetMapping("/ai-config")
    public Result<AiConfigSummaryResponse> aiConfig() {
        return Result.success(AiConfigSummaryResponse.from(aiProviderConfigService.effectiveConfig()));
    }

    @PostMapping("/ai-config/save")
    public Result<AiConfigSummaryResponse> saveAiConfig(@RequestBody AiConfigSaveRequest request) {
        return Result.success(AiConfigSummaryResponse.from(aiProviderConfigService.save(toCommand(request))));
    }

    @GetMapping("/asr-config")
    public Result<AsrConfigDetailResponse> asrConfig() {
        var config = aiProviderConfigService.effectiveConfig();
        return Result.success(new AsrConfigDetailResponse(
                config.asrBaseUrl(), config.asrModel(),
                config.asrApiKey() != null && !config.asrApiKey().isBlank(), null));
    }

    public record AsrConfigDetailResponse(String baseUrl, String model,
                                          Boolean apiKeyConfigured, String sessionToken) {
    }

    @GetMapping("/rag-documents")
    public Result<List<RagDocumentSummaryResponse>> documents() {
        return Result.success(ragDocumentManagementService.listDocuments().stream()
                .map(RagDocumentSummaryResponse::from)
                .toList());
    }

    @GetMapping("/rag-documents/{documentId}")
    public Result<RagDocumentSummaryResponse> document(@PathVariable Long documentId) {
        return Result.success(RagDocumentSummaryResponse.from(ragDocumentManagementService.getDocument(documentId)));
    }

    @GetMapping("/rag-documents/{documentId}/chunks")
    public Result<List<RagChunkSummaryResponse>> chunks(@PathVariable Long documentId) {
        return Result.success(ragDocumentManagementService.listChunks(documentId).stream()
                .map(RagChunkSummaryResponse::from)
                .toList());
    }

    @PostMapping(value = "/rag-documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<RagDocumentSummaryResponse> upload(@RequestParam("file") MultipartFile file,
                                                     @RequestParam(value = "title", required = false) String title,
                                                     @RequestParam(value = "docType", required = false) String docType,
                                                     @RequestParam(value = "scene", required = false) String scene,
                                                     @RequestParam(value = "version", required = false) String version,
                                                     @RequestParam(value = "source", required = false) String source,
                                                     @RequestParam(value = "keywords", required = false) String keywords) {
        return Result.success(RagDocumentSummaryResponse.from(
                ragDocumentManagementService.upload(file, title, docType, scene, version, source, keywords)));
    }

    @PostMapping("/rag-documents/{documentId}/status")
    public Result<RagDocumentSummaryResponse> updateRagDocumentStatus(@PathVariable Long documentId,
                                                                      @RequestBody RagDocumentStatusRequest request) {
        return Result.success(RagDocumentSummaryResponse.from(
                ragDocumentManagementService.updateStatus(documentId, request.enabled())));
    }

    @PostMapping("/rag-documents/{documentId}/resync")
    public Result<RagDocumentSummaryResponse> resyncRagDocument(@PathVariable Long documentId) {
        return Result.success(RagDocumentSummaryResponse.from(ragDocumentManagementService.resync(documentId)));
    }

    private static AiProviderConfigService.AiProviderConfigSaveCommand toCommand(AiConfigSaveRequest request) {
        return new AiProviderConfigService.AiProviderConfigSaveCommand(
                request.rag() == null ? null : new AiProviderConfigService.RagCommand(
                        request.rag().enabled(), null, request.rag().topK()),
                request.llm() == null ? null : new AiProviderConfigService.LlmCommand(
                        request.llm().enabled(), request.llm().baseUrl(), request.llm().apiKey(),
                        request.llm().model(), null),
                request.embedding() == null ? null : new AiProviderConfigService.EmbeddingCommand(
                        request.embedding().baseUrl(), request.embedding().apiKey(),
                        request.embedding().model(), null),
                request.chroma() == null ? null : new AiProviderConfigService.ChromaCommand(
                        request.chroma().baseUrl(), request.chroma().collection()),
                request.asr() == null ? null : new AiProviderConfigService.AsrCommand(
                        request.asr().baseUrl(), request.asr().apiKey(), request.asr().model(), null)
        );
    }

    private static String normalizeRequired(String value, String message) {
        String normalized = normalizeOptional(value);
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        return value == null ? null : value.trim();
    }

    private static boolean containsRuleText(String keyword, String... values) {
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        for (String value : values) {
            if (value != null && value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    public record AiCallLogSummaryResponse(Long id, String scene, String modelName, Boolean modelUsed,
                                           Boolean mockUsed, Boolean ragUsed, String requestSummary,
                                           String responseSummary, String errorMessage, Long elapsedMs,
                                           LocalDateTime createdAt) {
        static AiCallLogSummaryResponse from(AiCallLog log) {
            return new AiCallLogSummaryResponse(log.getId(), log.getScene(), log.getModel(),
                    log.getModelUsed(), log.getMockUsed(), log.getRagUsed(), log.getRequestSummary(),
                    log.getResponseSummary(), log.getErrorMessage(), log.getDurationMillis(), log.getCreatedAt());
        }
    }

    public record AiPromptTemplateSummaryResponse(Long id, String scene, String name, String templateContent,
                                                  String version, Boolean enabled, LocalDateTime createdAt,
                                                  LocalDateTime updatedAt) {
        static AiPromptTemplateSummaryResponse from(AiPromptTemplate template) {
            return new AiPromptTemplateSummaryResponse(template.getId(), template.getScene(), template.getName(),
                    template.getTemplateContent(), template.getVersion(), template.getEnabled(),
                    template.getCreatedAt(), template.getUpdatedAt());
        }
    }

    public record DiseaseRuleSummaryResponse(Long id, String diseaseName, String aliases, String departmentName,
                                             String symptomKeywords, String riskLevel, String dietAdvice,
                                             String lifestyleAdvice, String exerciseAdvice, String medicationNotes,
                                             String followUpReminder, Boolean enabled) {
        static DiseaseRuleSummaryResponse from(DiseaseRule rule) {
            return new DiseaseRuleSummaryResponse(rule.getId(), rule.getDiseaseName(), rule.getAliases(),
                    rule.getDepartmentName(), rule.getSymptomKeywords(), rule.getRiskLevel(), rule.getDietAdvice(),
                    rule.getLifestyleAdvice(), rule.getExerciseAdvice(), rule.getMedicationNotes(),
                    rule.getFollowUpReminder(), rule.getEnabled());
        }
    }

    public record ClinicalIndicatorRuleSummaryResponse(Long id, String resultType, String itemName,
                                                       String indicatorName, String normalRange,
                                                       String abnormalKeywords, String riskLevel,
                                                       String explanation, String suggestion, Boolean enabled) {
        static ClinicalIndicatorRuleSummaryResponse from(ClinicalIndicatorRule rule) {
            return new ClinicalIndicatorRuleSummaryResponse(rule.getId(), rule.getResultType(), rule.getItemName(),
                    rule.getIndicatorName(), rule.getNormalRange(), rule.getAbnormalKeywords(), rule.getRiskLevel(),
                    rule.getExplanation(), rule.getSuggestion(), rule.getEnabled());
        }
    }

    public record AiConfigSummaryResponse(Boolean llmEnabled, String llmBaseUrl, String llmModel,
                                          Boolean llmApiKeyConfigured, String embeddingBaseUrl,
                                          String embeddingModel, Boolean embeddingApiKeyConfigured,
                                          Boolean ragEnabled, String chromaBaseUrl, String chromaCollection,
                                          Integer topK, Double minScore,
                                          String asrBaseUrl, String asrModel, Boolean asrApiKeyConfigured) {
        static AiConfigSummaryResponse from(AiProviderConfigService.EffectiveAiConfig config) {
            AiRagProperties properties = config.properties();
            return new AiConfigSummaryResponse(
                    properties.getLlm().isEnabled(),
                    properties.getLlm().getBaseUrl(),
                    properties.getLlm().getModel(),
                    properties.getLlm().getApiKey() != null && !properties.getLlm().getApiKey().isBlank(),
                    properties.getEmbedding().getBaseUrl(),
                    properties.getEmbedding().getModel(),
                    properties.getEmbedding().getApiKey() != null && !properties.getEmbedding().getApiKey().isBlank(),
                    properties.getRag().isEnabled(),
                    properties.getChroma().getBaseUrl(),
                    properties.getChroma().getCollectionName(),
                    properties.getRag().getTopK(),
                    null,
                    config.asrBaseUrl(),
                    config.asrModel(),
                    config.asrApiKey() != null && !config.asrApiKey().isBlank()
            );
        }
    }

    public record RagDocumentSummaryResponse(Long documentId, String title, String docType, String scene,
                                             String version, String source, String keywords,
                                             String originalFilename, Long fileSize, Boolean enabled,
                                             String status, Integer chunkCount, String vectorStatus,
                                             LocalDateTime vectorSyncedAt, String errorMessage,
                                             LocalDateTime createdAt, LocalDateTime updatedAt) {
        static RagDocumentSummaryResponse from(RagDocumentManagementService.RagDocumentResponse response) {
            return new RagDocumentSummaryResponse(response.id(), response.title(), response.docType(),
                    response.scene(), response.version(), response.source(), null, response.originalFilename(),
                    response.fileSize(), response.enabled(), response.status(), response.chunkCount(),
                    response.vectorStatus(), response.vectorSyncedAt(), response.vectorErrorMessage(),
                    response.createdAt(), response.updatedAt());
        }
    }

    public record RagChunkSummaryResponse(Long chunkId, Long documentId, Integer chunkIndex, Integer startOffset,
                                          Integer endOffset, String keywords, String content, String vectorStatus,
                                          LocalDateTime vectorSyncedAt, String errorMessage) {
        static RagChunkSummaryResponse from(RagDocumentManagementService.RagChunkResponse response) {
            return new RagChunkSummaryResponse(response.id(), response.documentId(), response.chunkIndex(),
                    response.startOffset(), response.endOffset(), response.keywords(), response.content(),
                    response.vectorSynced() ? "SYNCED" : "PENDING", response.vectorSyncedAt(),
                    response.vectorErrorMessage());
        }
    }
}
