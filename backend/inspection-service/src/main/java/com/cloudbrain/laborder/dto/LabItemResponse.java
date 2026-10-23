package com.cloudbrain.laborder.dto;

import com.cloudbrain.laborder.domain.LabItem;

import java.math.BigDecimal;

public record LabItemResponse(
        Long itemId,
        String name,
        String category,
        String description,
        String sampleType,
        BigDecimal price
) {
    public static LabItemResponse of(LabItem item) {
        return new LabItemResponse(
                item.getId(),
                item.getName(),
                item.getCategory(),
                item.getDescription(),
                item.getSampleType(),
                item.getPrice()
        );
    }
}
