package com.cloudbrain.examai;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/ai/exam")
public class ExamAiInternalController {
    private final ExamAiService service;
    public ExamAiInternalController(ExamAiService service) { this.service = service; }
    @PostMapping("/analyze") public Result<AnalysisResult> analyze(@RequestBody AnalysisRequest request) { return Result.success(service.analyze(request)); }
    @PostMapping("/report") public Result<ReportResult> report(@RequestBody ReportRequest request) { return Result.success(service.report(request)); }
}
