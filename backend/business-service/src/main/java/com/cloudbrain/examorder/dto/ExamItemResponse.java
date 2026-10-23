package com.cloudbrain.examorder.dto;

import com.cloudbrain.examorder.domain.ExamItem;

import java.math.BigDecimal;

public record ExamItemResponse(
        Long itemId,
        String name,
        String category,
        String description,
        String bodyPart,
        BigDecimal price
) {
    public static ExamItemResponse of(ExamItem item) {
        return new ExamItemResponse(
                item.getId(),
                item.getName(),
                item.getCategory(),
                item.getDescription(),
                item.getBodyPart(),
                item.getPrice()
        );
    }
}
