package com.cloudbrain.laborder.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.laborder.dto.LabItemResponse;
import com.cloudbrain.laborder.repository.LabItemRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/lab-item")
public class LabItemController {

    private final LabItemRepository labItemRepository;

    public LabItemController(LabItemRepository labItemRepository) {
        this.labItemRepository = labItemRepository;
    }

    @GetMapping("/list")
    public Result<List<LabItemResponse>> list() {
        return Result.success(labItemRepository.findByEnabledTrueOrderByNameAsc().stream()
                .map(LabItemResponse::of)
                .toList());
    }
}
