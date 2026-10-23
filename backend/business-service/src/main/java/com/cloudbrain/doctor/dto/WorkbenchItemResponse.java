package com.cloudbrain.doctor.dto;

public record WorkbenchItemResponse(
        String title,
        String description,
        String status,
        String level,
        String actionText,
        String targetPath
) {
}
