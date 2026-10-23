package com.cloudbrain.laborder.dto;

import java.util.List;

public record LabOrderCreateRequest(
        Long registrationId,
        Long patientId,
        List<Long> itemIds,
        String clinicalDiagnosis,
        String purpose,
        String remark
) {
}
