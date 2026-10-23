package com.cloudbrain.labresult.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.labresult.domain.LabResult;
import com.cloudbrain.labresult.dto.LabResultResponse;
import com.cloudbrain.labresult.repository.LabResultRepository;
import com.cloudbrain.patient.domain.Patient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class LabResultService {

    private final LabResultRepository labResultRepository;

    public LabResultService(LabResultRepository labResultRepository) {
        this.labResultRepository = labResultRepository;
    }

    @Transactional(readOnly = true)
    public List<LabResultResponse> list(Patient patient) {
        return labResultRepository.findByPatientIdOrderByCreatedAtDesc(patient.getId()).stream()
                .map(LabResultResponse::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public LabResultResponse detail(Patient patient, Long labId) {
        LabResult result = labResultRepository.findWithDetailById(labId)
                .orElseThrow(() -> new BusinessException(404, "检验结果不存在"));
        if (!result.getPatient().getId().equals(patient.getId())) {
            throw new BusinessException(403, "无权访问该检验结果");
        }
        return LabResultResponse.of(result);
    }
}
