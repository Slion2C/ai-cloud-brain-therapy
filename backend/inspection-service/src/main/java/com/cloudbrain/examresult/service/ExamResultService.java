package com.cloudbrain.examresult.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.examresult.domain.ExamResult;
import com.cloudbrain.examresult.dto.ExamLesionViewResponse;
import com.cloudbrain.examlesion.service.ExamLesionService;
import com.cloudbrain.examresult.dto.ExamResultResponse;
import com.cloudbrain.examresult.dto.ExamLesionViewResponse;
import com.cloudbrain.examlesion.service.ExamLesionService;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.patient.domain.Patient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class ExamResultService {

    private final ExamResultRepository examResultRepository;
    private final ExamLesionService examLesionService;

    public ExamResultService(ExamResultRepository examResultRepository, ExamLesionService examLesionService) {
        this.examResultRepository = examResultRepository;
        this.examLesionService = examLesionService;
    }

    @Transactional(readOnly = true)
    public List<ExamResultResponse> list(Patient patient) {
        return examResultRepository.findByPatientIdOrderByExamTimeDesc(patient.getId()).stream()
                .map(ExamResultResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public ExamResultResponse detail(Patient patient, Long examId) {
        ExamResult result = ownedResult(patient, examId);
        return ExamResultResponse.of(result);
    }

    @Transactional(readOnly = true)
    public ExamLesionViewResponse lesionView(Patient patient, Long examId) {
        return examLesionService.view(ownedResult(patient, examId));
    }

    @Transactional
    public ExamResultResponse mockSync(Patient patient) {
        LocalDateTime now = LocalDateTime.now();
        ExamResult result = new ExamResult(
                patient,
                null,
                null,
                null,
                "EXAM" + now.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")),
                "血常规 + C 反应蛋白",
                "检验",
                now,
                "白细胞和 C 反应蛋白轻度升高，提示炎症反应可能。",
                "WBC ↑; CRP ↑",
                "建议结合体温、咳嗽咳痰情况及体格检查综合判断，必要时复查。",
                "AI 辅助解释：该结果常见于感染或炎症状态，应由医生结合症状和用药情况确认。",
                "MOCK_HOSPITAL_SYNC"
        );
        return ExamResultResponse.of(examResultRepository.save(result));
    }

    private ExamResult ownedResult(Patient patient, Long examId) {
        ExamResult result = examResultRepository.findById(examId)
                .orElseThrow(() -> new BusinessException(404, "检查结果不存在"));
        if (result.getPatient() == null || patient == null || !result.getPatient().getId().equals(patient.getId())) {
            throw new BusinessException(403, "无权访问该检查结果");
        }
        return result;
    }
}
