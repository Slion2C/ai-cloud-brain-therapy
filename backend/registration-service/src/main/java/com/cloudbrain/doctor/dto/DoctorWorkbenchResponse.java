package com.cloudbrain.doctor.dto;

import java.util.List;

public record DoctorWorkbenchResponse(
        DoctorStatisticsResponse statistics,
        List<WorkbenchItemResponse> recentPatients,
        List<WorkbenchItemResponse> pendingPrescriptionReviews,
        List<WorkbenchItemResponse> notices,
        List<WorkbenchItemResponse> quickActions
) {
}
