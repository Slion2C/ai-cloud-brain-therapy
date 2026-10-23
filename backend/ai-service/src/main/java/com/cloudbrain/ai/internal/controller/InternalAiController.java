package com.cloudbrain.ai.internal.controller;

import com.cloudbrain.ai.internal.dto.InternalAiClinicalInterpretRequest;
import com.cloudbrain.ai.internal.dto.InternalAiClinicalInterpretResponse;
import com.cloudbrain.ai.internal.dto.InternalAiHealthAdviceRequest;
import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordRequest;
import com.cloudbrain.ai.internal.dto.InternalAiMedicalRecordResponse;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionGenerateRequest;
import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionGenerateResponse;
import com.cloudbrain.ai.internal.dto.InternalAiSpeakerAttributeRequest;
import com.cloudbrain.ai.internal.dto.InternalAiSpeakerAttributeResponse;
import com.cloudbrain.ai.internal.service.InternalMedicalRecordDraftService;
import com.cloudbrain.ai.internal.service.InternalPrescriptionGenerateService;
import com.cloudbrain.ai.internal.service.InternalPrescriptionReviewService;
import com.cloudbrain.ai.internal.service.SpeakerAttributionService;
import com.cloudbrain.clinicalai.service.ClinicalResultAiInterpretationService;
import com.cloudbrain.clinicalai.service.ClinicalResultContext;
import com.cloudbrain.common.Result;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.healthadvice.service.InternalHealthAdviceRuleService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/ai")
public class InternalAiController {

    private final InternalMedicalRecordDraftService medicalRecordDraftService;
    private final InternalPrescriptionReviewService prescriptionReviewService;
    private final InternalPrescriptionGenerateService prescriptionGenerateService;
    private final ClinicalResultAiInterpretationService clinicalResultAiInterpretationService;
    private final InternalHealthAdviceRuleService healthAdviceRuleService;
    private final SpeakerAttributionService speakerAttributionService;

    public InternalAiController(InternalMedicalRecordDraftService medicalRecordDraftService,
                                InternalPrescriptionReviewService prescriptionReviewService,
                                InternalPrescriptionGenerateService prescriptionGenerateService,
                                ClinicalResultAiInterpretationService clinicalResultAiInterpretationService,
                                InternalHealthAdviceRuleService healthAdviceRuleService,
                                SpeakerAttributionService speakerAttributionService) {
        this.medicalRecordDraftService = medicalRecordDraftService;
        this.prescriptionReviewService = prescriptionReviewService;
        this.prescriptionGenerateService = prescriptionGenerateService;
        this.clinicalResultAiInterpretationService = clinicalResultAiInterpretationService;
        this.healthAdviceRuleService = healthAdviceRuleService;
        this.speakerAttributionService = speakerAttributionService;
    }

    @PostMapping("/medical-record/generate")
    public Result<InternalAiMedicalRecordResponse> generateMedicalRecord(@RequestBody InternalAiMedicalRecordRequest request) {
        return Result.success(medicalRecordDraftService.generate(request));
    }

    @PostMapping("/prescription/check")
    public Result<InternalAiPrescriptionCheckResponse> checkPrescription(@RequestBody InternalAiPrescriptionCheckRequest request) {
        return Result.success(prescriptionReviewService.review(request));
    }

    @PostMapping("/prescription/generate")
    public Result<InternalAiPrescriptionGenerateResponse> generatePrescription(@RequestBody InternalAiPrescriptionGenerateRequest request) {
        return Result.success(prescriptionGenerateService.generate(request));
    }

    @PostMapping("/clinical-result/interpret")
    public Result<InternalAiClinicalInterpretResponse> interpretClinicalResult(@RequestBody InternalAiClinicalInterpretRequest request) {
        var response = clinicalResultAiInterpretationService.interpret(new ClinicalResultContext(
                request.resultType(),
                request.patientName(),
                request.age(),
                request.gender(),
                request.allergyHistory(),
                request.pastHistory(),
                request.currentMedication(),
                request.itemName(),
                request.itemCategory(),
                request.clinicalDiagnosis(),
                request.purpose(),
                request.resultSummary(),
                request.abnormalFlags(),
                request.doctorInterpretation(),
                request.attachmentUrls(),
                request.attachmentDescriptions(),
                request.examType()
        ));
        return Result.success(new InternalAiClinicalInterpretResponse(
                response.aiInterpretation(),
                response.modelUsed(),
                response.mockUsed(),
                response.sources()
        ));
    }

    @PostMapping("/health-advice/generate")
    public Result<HealthAdviceResponse> generateHealthAdvice(@RequestBody InternalAiHealthAdviceRequest request) {
        return Result.success(healthAdviceRuleService.generate(request));
    }

    @PostMapping("/consult/attribute")
    public Result<InternalAiSpeakerAttributeResponse> attributeSpeakers(@RequestBody InternalAiSpeakerAttributeRequest request) {
        return Result.success(speakerAttributionService.attribute(request));
    }
}
