package com.cloudbrain.examorder.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.examorder.dto.ExamItemResponse;
import com.cloudbrain.examorder.repository.ExamItemRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/exam-item")
public class ExamItemController {

    private final ExamItemRepository examItemRepository;

    public ExamItemController(ExamItemRepository examItemRepository) {
        this.examItemRepository = examItemRepository;
    }

    @GetMapping("/list")
    public Result<List<ExamItemResponse>> list() {
        return Result.success(examItemRepository.findByEnabledTrueOrderByNameAsc().stream()
                .map(ExamItemResponse::of)
                .toList());
    }
}
