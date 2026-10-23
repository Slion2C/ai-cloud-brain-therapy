package com.cloudbrain.examai;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.examai.ExamComparisonContracts.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/ai/exam/comparison")
public class ExamComparisonInternalController {
    private final ExamComparisonModelService service;
    public ExamComparisonInternalController(ExamComparisonModelService service){this.service=service;}
    @PostMapping public Result<Response> compare(@RequestBody Request request){return Result.success(service.compare(request));}
}
