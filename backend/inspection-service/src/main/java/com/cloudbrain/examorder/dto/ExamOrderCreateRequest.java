package com.cloudbrain.examorder.dto;

import java.util.List;

public record ExamOrderCreateRequest(
        Long registrationId,
        Long patientId,
        List<Long> itemIds,
        String clinicalDiagnosis,
        String purpose,
        String remark
) {
}
