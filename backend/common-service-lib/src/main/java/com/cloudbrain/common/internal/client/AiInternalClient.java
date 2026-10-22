package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

public class AiInternalClient extends AbstractInternalClient {
    public com.cloudbrain.common.examai.LesionContracts.ComparisonOutput organizeLesion(com.cloudbrain.common.examai.LesionContracts.ComparisonOutput request) {
        return post("/internal/ai/exam/lesion-organize", request,
            new ParameterizedTypeReference<Result<com.cloudbrain.common.examai.LesionContracts.ComparisonOutput>>() {});
    }
    public com.cloudbrain.common.examai.LesionContracts.ComparisonOutput compareLesion(com.cloudbrain.common.examai.LesionContracts.Comparison request) {
        return post("/internal/ai/exam/lesion-compare", request,
            new ParameterizedTypeReference<Result<com.cloudbrain.common.examai.LesionContracts.ComparisonOutput>>() {});
    }

    public com.cloudbrain.common.training.DifficultyContracts.Result rateTrainingDifficulty(com.cloudbrain.common.training.DifficultyContracts.Request request){return post("/internal/ai/training/difficulty",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.DifficultyContracts.Result>>(){});}
    public com.cloudbrain.common.training.TrainingDraftContracts.Result generateTrainingDraft(com.cloudbrain.common.training.TrainingDraftContracts.Request request){return post("/internal/ai/training/draft",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.TrainingDraftContracts.Result>>(){});}
    public com.cloudbrain.common.training.TrainingDeidentifyContracts.Result deidentifyTraining(com.cloudbrain.common.training.TrainingDeidentifyContracts.Request request){return post("/internal/ai/training/deidentify",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.TrainingDeidentifyContracts.Result>>(){});}
    public com.cloudbrain.common.training.TutorContracts.MatchResult matchTrainingQuestion(com.cloudbrain.common.training.TutorContracts.MatchRequest request){return post("/internal/ai/training/match",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.TutorContracts.MatchResult>>(){});}
    public com.cloudbrain.common.training.TutorContracts.ExplainResult explainTraining(com.cloudbrain.common.training.TutorContracts.ExplainRequest request){return post("/internal/ai/training/explain",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.TutorContracts.ExplainResult>>(){});}
    public com.cloudbrain.common.training.TutorContracts.FollowUpResult followUpTraining(com.cloudbrain.common.training.TutorContracts.FollowUpRequest request){return post("/internal/ai/training/follow-up",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.TutorContracts.FollowUpResult>>(){});}
    public com.cloudbrain.common.training.TutorContracts.ReviewResult reviewTrainingResult(com.cloudbrain.common.training.TutorContracts.ReviewRequest request){return post("/internal/ai/training/result-review",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.TutorContracts.ReviewResult>>(){});}
    public com.cloudbrain.common.training.LearningContracts.ReasoningDocument organizeTraining(com.cloudbrain.common.training.LearningContracts.ReasoningRequest request){return post("/internal/ai/training/reasoning",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.LearningContracts.ReasoningDocument>>(){});}
    public com.cloudbrain.common.training.TutorContracts.ReportResult reportTraining(com.cloudbrain.common.training.TutorContracts.ReportRequest request){return post("/internal/ai/training/report",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.training.TutorContracts.ReportResult>>(){});}
    public com.cloudbrain.common.lab.LabContracts.Analysis analyzeLab(com.cloudbrain.common.lab.LabContracts.AnalysisRequest request){return post("/internal/ai/lab/analyze",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.lab.LabContracts.Analysis>>(){});}
    public com.cloudbrain.common.lab.LabContracts.Report reportLab(com.cloudbrain.common.lab.LabContracts.ReportRequest request){return post("/internal/ai/lab/report",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.lab.LabContracts.Report>>(){});}
    public List<com.cloudbrain.common.triage.TriageContracts.Handoff> triageHandoffs(List<com.cloudbrain.common.triage.TriageContracts.Ref> refs){return post("/internal/ai/triage/handoffs",new com.cloudbrain.common.triage.TriageContracts.BatchRequest(refs),new ParameterizedTypeReference<Result<List<com.cloudbrain.common.triage.TriageContracts.Handoff>>>(){});}
    public com.cloudbrain.common.lab.LabContracts.Comparison compareLab(com.cloudbrain.common.lab.LabContracts.ComparisonRequest request){return post("/internal/ai/lab/compare",request,new ParameterizedTypeReference<Result<com.cloudbrain.common.lab.LabContracts.Comparison>>(){});}
    public com.cloudbrain.common.examai.ExamComparisonContracts.Response compareExams(com.cloudbrain.common.examai.ExamComparisonContracts.Request request) {
        return post("/internal/ai/exam/comparison", request, new ParameterizedTypeReference<Result<com.cloudbrain.common.examai.ExamComparisonContracts.Response>>() {});
    }

    public com.cloudbrain.common.examai.ExamAiContracts.AnalysisResult analyzeExam(com.cloudbrain.common.examai.ExamAiContracts.AnalysisRequest request) {
        return post("/internal/ai/exam/analyze", request,
                new ParameterizedTypeReference<Result<com.cloudbrain.common.examai.ExamAiContracts.AnalysisResult>>() {});
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper STREAM_JSON = new com.fasterxml.jackson.databind.ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** Streams token progress while ai-service reads the model; returns only the validated result line. */
    public com.cloudbrain.common.examai.ExamAiContracts.AnalysisResult analyzeExam(com.cloudbrain.common.examai.ExamAiContracts.AnalysisRequest request,
            java.util.function.IntConsumer progress) {
        return postStream("/internal/ai/exam/analyze/stream", request, body -> {
            var reader = new java.io.BufferedReader(new java.io.InputStreamReader(body, java.nio.charset.StandardCharsets.UTF_8));
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank()) continue;
                var event = STREAM_JSON.readTree(line);
                switch (event.path("type").asText()) {
                    case "progress" -> progress.accept(event.path("receivedTokens").asInt());
                    case "result" -> { return STREAM_JSON.treeToValue(event.path("data"), com.cloudbrain.common.examai.ExamAiContracts.AnalysisResult.class); }
                    case "error" -> throw new com.cloudbrain.common.BusinessException(event.path("code").asInt(400), event.path("message").asText("资料识别失败"));
                    default -> { }
                }
            }
            throw new com.cloudbrain.common.internal.InternalServiceException("资料识别连接中断，未收到完整结果");
        });
    }

    public com.cloudbrain.common.examai.ExamAiContracts.ReportResult generateExamReport(com.cloudbrain.common.examai.ExamAiContracts.ReportRequest request) {
        return post("/internal/ai/exam/report", request,
                new ParameterizedTypeReference<Result<com.cloudbrain.common.examai.ExamAiContracts.ReportResult>>() {});
    }

    public AiInternalClient(InternalRestClientFactory restClientFactory,
                            InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("ai-service"),180);
    }

    public MedicalRecordDraft generateMedicalRecord(MedicalRecordGenerateRequest request) {
        return post("/internal/ai/medical-record/generate", request,
                new ParameterizedTypeReference<Result<MedicalRecordDraft>>() {});
    }

    public PrescriptionCheck checkPrescription(PrescriptionCheckRequest request) {
        return post("/internal/ai/prescription/check", request,
                new ParameterizedTypeReference<Result<PrescriptionCheck>>() {});
    }

    public PrescriptionGeneration generatePrescription(PrescriptionGenerateRequest request) {
        return post("/internal/ai/prescription/generate", request,
                new ParameterizedTypeReference<Result<PrescriptionGeneration>>() {});
    }

    public ClinicalInterpretation interpretClinicalResult(ClinicalInterpretRequest request) {
        return post("/internal/ai/clinical-result/interpret", request,
                new ParameterizedTypeReference<Result<ClinicalInterpretation>>() {});
    }

    public HealthAdvice generateHealthAdvice(HealthAdviceRequest request) {
        return post("/internal/ai/health-advice/generate", request,
                new ParameterizedTypeReference<Result<HealthAdvice>>() {});
    }

    public SpeakerAttributionResult attributeSpeakers(SpeakerAttributionRequest request) {
        return post("/internal/ai/consult/attribute", request,
                new ParameterizedTypeReference<Result<SpeakerAttributionResult>>() {});
    }

    public List<AiCallLogSummary> adminAiLogs() {
        return get("/internal/admin/ai-logs", new ParameterizedTypeReference<Result<List<AiCallLogSummary>>>() {});
    }

    public List<AiPromptTemplateSummary> adminAiPrompts() {
        return get("/internal/admin/ai-prompts",
                new ParameterizedTypeReference<Result<List<AiPromptTemplateSummary>>>() {});
    }

    public AiPromptTemplateSummary adminSaveAiPrompt(AiPromptSaveRequest request) {
        return post("/internal/admin/ai-prompts/save", request,
                new ParameterizedTypeReference<Result<AiPromptTemplateSummary>>() {});
    }

    public AiPromptTemplateSummary adminUpdateAiPromptStatus(AiPromptStatusRequest request) {
        return post("/internal/admin/ai-prompts/status", request,
                new ParameterizedTypeReference<Result<AiPromptTemplateSummary>>() {});
    }

    public List<DiseaseRuleSummary> adminDiseaseRules(String keyword) {
        return get("/internal/admin/disease-rules?keyword=" + encode(keyword),
                new ParameterizedTypeReference<Result<List<DiseaseRuleSummary>>>() {});
    }

    public DiseaseRuleSummary adminSaveDiseaseRule(DiseaseRuleSaveRequest request) {
        return post("/internal/admin/disease-rules/save", request,
                new ParameterizedTypeReference<Result<DiseaseRuleSummary>>() {});
    }

    public DiseaseRuleSummary adminUpdateDiseaseRuleStatus(RuleStatusRequest request) {
        return post("/internal/admin/disease-rules/status", request,
                new ParameterizedTypeReference<Result<DiseaseRuleSummary>>() {});
    }

    public List<ClinicalIndicatorRuleSummary> adminIndicatorRules(String resultType, String keyword) {
        return get("/internal/admin/indicator-rules?resultType=" + encode(resultType) + "&keyword=" + encode(keyword),
                new ParameterizedTypeReference<Result<List<ClinicalIndicatorRuleSummary>>>() {});
    }

    public ClinicalIndicatorRuleSummary adminSaveIndicatorRule(ClinicalIndicatorRuleSaveRequest request) {
        return post("/internal/admin/indicator-rules/save", request,
                new ParameterizedTypeReference<Result<ClinicalIndicatorRuleSummary>>() {});
    }

    public ClinicalIndicatorRuleSummary adminUpdateIndicatorRuleStatus(RuleStatusRequest request) {
        return post("/internal/admin/indicator-rules/status", request,
                new ParameterizedTypeReference<Result<ClinicalIndicatorRuleSummary>>() {});
    }

    public AiConfigSummary adminAiConfig() {
        return get("/internal/admin/ai-config", new ParameterizedTypeReference<Result<AiConfigSummary>>() {});
    }

    public AiConfigSummary adminSaveAiConfig(AiConfigSaveRequest request) {
        return post("/internal/admin/ai-config/save", request,
                new ParameterizedTypeReference<Result<AiConfigSummary>>() {});
    }

    public AsrConfigDetail adminAsrConfig() {
        return get("/internal/admin/asr-config", new ParameterizedTypeReference<Result<AsrConfigDetail>>() {});
    }

    public record AsrConfigDetail(String baseUrl, String model, Boolean apiKeyConfigured, String sessionToken) {
    }

    public List<RagDocumentSummary> adminRagDocuments() {
        return get("/internal/admin/rag-documents",
                new ParameterizedTypeReference<Result<List<RagDocumentSummary>>>() {});
    }

    public RagDocumentSummary adminRagDocument(Long documentId) {
        return get("/internal/admin/rag-documents/" + documentId,
                new ParameterizedTypeReference<Result<RagDocumentSummary>>() {});
    }

    public List<RagChunkSummary> adminRagChunks(Long documentId) {
        return get("/internal/admin/rag-documents/" + documentId + "/chunks",
                new ParameterizedTypeReference<Result<List<RagChunkSummary>>>() {});
    }

    public RagDocumentSummary adminUploadRagDocument(MultipartFile file, String title, String docType, String scene,
                                                     String version, String source, String keywords) {
        try {
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", new MultipartFileResource(file));
            body.add("title", title);
            body.add("docType", docType);
            body.add("scene", scene);
            body.add("version", version);
            body.add("source", source);
            body.add("keywords", keywords);
            return unwrapMultipart(body);
        } catch (Exception ex) {
            throw new IllegalStateException("Upload RAG document failed", ex);
        }
    }

    public RagDocumentSummary adminUpdateRagDocumentStatus(Long documentId, RagDocumentStatusRequest request) {
        return post("/internal/admin/rag-documents/" + documentId + "/status", request,
                new ParameterizedTypeReference<Result<RagDocumentSummary>>() {});
    }

    public RagDocumentSummary adminResyncRagDocument(Long documentId) {
        return post("/internal/admin/rag-documents/" + documentId + "/resync", null,
                new ParameterizedTypeReference<Result<RagDocumentSummary>>() {});
    }

    private RagDocumentSummary unwrapMultipart(MultiValueMap<String, Object> body) {
        return postMultipart("/internal/admin/rag-documents/upload", body,
                new ParameterizedTypeReference<Result<RagDocumentSummary>>() {});
    }

    public record MedicalRecordGenerateRequest(Long consultationId, Long registrationId, Long patientId,
                                               String patientName, Integer age, String gender,
                                               String chiefComplaint, String presentIllness, String pastHistory,
                                               String physicalExam, String initialDiagnosis, String note,
                                               String triageSummary, String historicalRecordSummary,
                                               String clinicalResultSummary, String transcriptSegments) {
    }

    public record MedicalRecordDraft(Long consultationId, Long registrationId, Long patientId, String patientName,
                                     Integer age, String gender, String chiefComplaint, String presentIllness,
                                     String pastHistory, String physicalExam, String diagnosis,
                                     String treatmentAdvice, boolean modelUsed, boolean mockUsed,
                                     com.cloudbrain.common.ai.AiEvidenceSummary evidenceSummary) {
        public MedicalRecordDraft(Long consultationId, Long registrationId, Long patientId, String patientName,
                                  Integer age, String gender, String chiefComplaint, String presentIllness,
                                  String pastHistory, String physicalExam, String diagnosis,
                                  String treatmentAdvice, boolean modelUsed, boolean mockUsed) {
            this(consultationId, registrationId, patientId, patientName, age, gender, chiefComplaint,
                    presentIllness, pastHistory, physicalExam, diagnosis, treatmentAdvice,
                    modelUsed, mockUsed, null);
        }
    }

    public record PrescriptionCheckRequest(Long patientId, String patientName, String allergyHistory,
                                           String diagnosis, List<Item> items) {
        public record Item(String drugName, String specification, String dosage, String frequency,
                           String usageMethod, String quantity, String notes) {
        }
    }

    public record PrescriptionCheck(String riskLevel, String reviewResult, String reviewSuggestion,
                                    List<Interaction> interactions, List<AllergyRisk> allergyRisks,
                                    boolean modelUsed, boolean mockUsed, boolean allowSubmit,
                                    com.cloudbrain.common.ai.AiEvidenceSummary evidenceSummary) {
        public PrescriptionCheck(String riskLevel, String reviewResult, String reviewSuggestion,
                                 List<Interaction> interactions, List<AllergyRisk> allergyRisks,
                                 boolean modelUsed, boolean mockUsed, boolean allowSubmit) {
            this(riskLevel, reviewResult, reviewSuggestion, interactions, allergyRisks, modelUsed, mockUsed,
                    allowSubmit, null);
        }
        public record Interaction(String level, String message) {
        }

        public record AllergyRisk(String drugName, String allergen, String description) {
        }
    }

    public record PrescriptionGenerateRequest(Long registrationId, Long patientId, String patientName,
                                              Integer age, String gender, String chiefComplaint,
                                              String presentIllness, String pastHistory,
                                              String allergyHistory, String currentMedication,
                                              String initialDiagnosis, List<AvailableDrug> inventory) {
        public record AvailableDrug(String drugName, String specification, Integer stockQuantity) {
        }
    }

    public record PrescriptionGeneration(List<GeneratedItem> items, String reasoning,
                                         boolean modelUsed, boolean mockUsed) {
        public record GeneratedItem(String drugName, String specification, String dosage, String frequency,
                                    String usageMethod, String quantity, String reason) {
        }
    }

    public record ClinicalInterpretRequest(String resultType, String patientName, Integer age, String gender,
                                           String allergyHistory, String pastHistory, String currentMedication,
                                           String itemName, String itemCategory, String clinicalDiagnosis,
                                           String purpose, String resultSummary, String abnormalFlags,
                                           String doctorInterpretation,
                                           List<String> attachmentUrls, List<String> attachmentDescriptions,
                                           String examType) {
    }

    public record ClinicalInterpretation(String aiInterpretation, boolean modelUsed, boolean mockUsed,
                                        List<java.util.Map<String, String>> sources) {
    }

    public record HealthAdviceRequest(String chiefComplaint, String diagnosis, String treatmentAdvice,
                                      String prescriptionDiagnosis, String prescriptionReviewSuggestion,
                                      String examItem, String examSummary, String abnormalFlags,
                                      String doctorInterpretation, String aiInterpretation) {
    }

    public record HealthAdvice(List<String> dietAdvice, List<String> lifestyleAdvice, List<String> exerciseAdvice,
                               List<String> medicationNotes, String followUpReminder, String basisSummary,
                               boolean modelUsed, boolean mockUsed, LocalDateTime generatedAt) {
    }

    public record AiCallLogSummary(Long id, String scene, String modelName, Boolean modelUsed, Boolean mockUsed,
                                   Boolean ragUsed, String requestSummary, String responseSummary,
                                   String errorMessage, Long elapsedMs, LocalDateTime createdAt) {
    }

    public record AiPromptTemplateSummary(Long id, String scene, String name, String templateContent,
                                          String version, Boolean enabled, LocalDateTime createdAt,
                                          LocalDateTime updatedAt) {
    }

    public record AiPromptSaveRequest(Long id, String scene, String name, String templateContent,
                                      String version, Boolean enabled) {
    }

    public record AiPromptStatusRequest(Long id, Boolean enabled) {
    }

    public record DiseaseRuleSummary(Long id, String diseaseName, String aliases, String departmentName,
                                     String symptomKeywords, String riskLevel, String dietAdvice,
                                     String lifestyleAdvice, String exerciseAdvice, String medicationNotes,
                                     String followUpReminder, Boolean enabled) {
    }

    public record DiseaseRuleSaveRequest(Long id, String diseaseName, String aliases, String departmentName,
                                         String symptomKeywords, String riskLevel, String dietAdvice,
                                         String lifestyleAdvice, String exerciseAdvice, String medicationNotes,
                                         String followUpReminder, Boolean enabled) {
    }

    public record ClinicalIndicatorRuleSummary(Long id, String resultType, String itemName, String indicatorName,
                                               String normalRange, String abnormalKeywords, String riskLevel,
                                               String explanation, String suggestion, Boolean enabled) {
    }

    public record ClinicalIndicatorRuleSaveRequest(Long id, String resultType, String itemName,
                                                   String indicatorName, String normalRange,
                                                   String abnormalKeywords, String riskLevel,
                                                   String explanation, String suggestion, Boolean enabled) {
    }

    public record RuleStatusRequest(Long id, Boolean enabled) {
    }

    public record AiConfigSummary(Boolean llmEnabled, String llmBaseUrl, String llmModel, Boolean llmApiKeyConfigured,
                                  String embeddingBaseUrl, String embeddingModel, Boolean embeddingApiKeyConfigured,
                                  Boolean ragEnabled, String chromaBaseUrl, String chromaCollection,
                                  Integer topK, Double minScore,
                                  String asrBaseUrl, String asrModel, Boolean asrApiKeyConfigured) {
    }

    public record AiConfigSaveRequest(LlmConfig llm, EmbeddingConfig embedding, RagConfig rag, ChromaConfig chroma,
                                      AsrConfig asr) {
        public record LlmConfig(Boolean enabled, String baseUrl, String apiKey, String model) {
        }

        public record EmbeddingConfig(String baseUrl, String apiKey, String model) {
        }

        public record RagConfig(Boolean enabled, Integer topK, Double minScore) {
        }

        public record ChromaConfig(String baseUrl, String collection) {
        }

        public record AsrConfig(String baseUrl, String apiKey, String model) {
        }
    }

    public record RagDocumentSummary(Long documentId, String title, String docType, String scene, String version,
                                     String source, String keywords, String originalFilename, Long fileSize,
                                     Boolean enabled, String status, Integer chunkCount, String vectorStatus,
                                     LocalDateTime vectorSyncedAt, String errorMessage, LocalDateTime createdAt,
                                     LocalDateTime updatedAt) {
    }

    public record RagChunkSummary(Long chunkId, Long documentId, Integer chunkIndex, Integer startOffset,
                                  Integer endOffset, String keywords, String content, String vectorStatus,
                                  LocalDateTime vectorSyncedAt, String errorMessage) {
    }

    public record RagDocumentStatusRequest(Boolean enabled) {
    }

    public record SpeakerAttributionRequest(List<Segment> segments) {
        public record Segment(Integer seq, String text) {
        }
    }

    public record SpeakerAttributionResult(List<Attribution> attributions, boolean modelUsed, boolean mockUsed) {
        public record Attribution(Integer seq, String speaker, Double confidence) {
        }
    }

    private static final class MultipartFileResource extends ByteArrayResource {
        private final MultipartFile file;

        private MultipartFileResource(MultipartFile file) throws java.io.IOException {
            super(file.getBytes());
            this.file = file;
        }

        @Override
        public String getFilename() {
            return file.getOriginalFilename();
        }
    }
}
