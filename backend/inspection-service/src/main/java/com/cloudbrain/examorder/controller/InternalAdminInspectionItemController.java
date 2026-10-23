package com.cloudbrain.examorder.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.examorder.domain.ExamItem;
import com.cloudbrain.examorder.repository.ExamItemRepository;
import com.cloudbrain.laborder.domain.LabItem;
import com.cloudbrain.laborder.repository.LabItemRepository;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/internal/admin")
public class InternalAdminInspectionItemController {

    private final ExamItemRepository examItemRepository;
    private final LabItemRepository labItemRepository;

    public InternalAdminInspectionItemController(ExamItemRepository examItemRepository,
                                                LabItemRepository labItemRepository) {
        this.examItemRepository = examItemRepository;
        this.labItemRepository = labItemRepository;
    }

    @GetMapping("/exam-items")
    public Result<List<ExamItemSummaryResponse>> examItems() {
        return Result.success(examItemRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(ExamItemSummaryResponse::from)
                .toList());
    }

    @GetMapping("/lab-items")
    public Result<List<LabItemSummaryResponse>> labItems() {
        return Result.success(labItemRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(LabItemSummaryResponse::from)
                .toList());
    }

    public record ExamItemSummaryResponse(Long examItemId, String name, String category, String description,
                                          String bodyPart, String price, Boolean enabled) {
        static ExamItemSummaryResponse from(ExamItem item) {
            return new ExamItemSummaryResponse(item.getId(), item.getName(), item.getCategory(),
                    item.getDescription(), item.getBodyPart(),
                    item.getPrice() == null ? null : item.getPrice().toPlainString(), item.getEnabled());
        }
    }

    public record LabItemSummaryResponse(Long labItemId, String name, String category, String description,
                                         String sampleType, String price, Boolean enabled) {
        static LabItemSummaryResponse from(LabItem item) {
            return new LabItemSummaryResponse(item.getId(), item.getName(), item.getCategory(),
                    item.getDescription(), item.getSampleType(),
                    item.getPrice() == null ? null : item.getPrice().toPlainString(), item.getEnabled());
        }
    }
}
