package com.cloudbrain.triage.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.dto.TriageConsultRequest;
import com.cloudbrain.triage.dto.TriageResultResponse;
import com.cloudbrain.triage.repository.TriageResultRepository;
import com.cloudbrain.triage.repository.TriageSessionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TriageService {

    private final TriageResultRepository triageResultRepository;
    private final TriageSessionRepository triageSessionRepository;
    private final DoctorRecommendationService doctorRecommendationService;
    private final ObjectMapper objectMapper;

    public TriageService(TriageResultRepository triageResultRepository,
                         TriageSessionRepository triageSessionRepository,
                         DoctorRecommendationService doctorRecommendationService,
                         ObjectMapper objectMapper) {
        this.triageResultRepository = triageResultRepository;
        this.triageSessionRepository = triageSessionRepository;
        this.doctorRecommendationService = doctorRecommendationService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public TriageResultResponse confirm(Patient patient, TriageConsultRequest request) {
        TriageResult result = findOwnedResult(patient, request.draftTriageId());
        if (!"DRAFT".equals(result.getStatus()) && !"CONFIRMED".equals(result.getStatus())) {
            throw new BusinessException(400, "当前分诊结果状态不可确认");
        }
        if ("DRAFT".equals(result.getStatus())) {
            Doctor doctor = result.getRecommendedDoctor();
            if (doctor == null) {
                doctor = doctorRecommendationService.recommend(result.getRecommendedDepartment());
            }
            result.confirm(doctor);
            triageResultRepository.save(result);
            if (result.getSession() != null) {
                result.getSession().markConfirmed();
                triageSessionRepository.save(result.getSession());
            }
        }
        return TriageResultResponse.of(result, objectMapper);
    }

    @Transactional(readOnly = true)
    public TriageResultResponse getResult(Patient patient, Long triageId) {
        return TriageResultResponse.of(findOwnedResult(patient, triageId), objectMapper);
    }

    @Transactional(readOnly = true)
    public List<TriageResultResponse> history(Patient patient) {
        return triageResultRepository.findByPatientIdOrderByCreatedAtDesc(patient.getId()).stream()
                .map(result -> TriageResultResponse.of(result, objectMapper))
                .toList();
    }

    private TriageResult findOwnedResult(Patient patient, Long triageId) {
        TriageResult result = triageResultRepository.findById(triageId)
                .orElseThrow(() -> new BusinessException(404, "分诊结果不存在"));
        if (!result.getPatient().getId().equals(patient.getId())) {
            throw new BusinessException(403, "无权访问该分诊结果");
        }
        return result;
    }
}