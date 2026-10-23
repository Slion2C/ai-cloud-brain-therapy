package com.cloudbrain.examai;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.examai.ExamAiContracts.ReportResult;
import com.cloudbrain.common.examai.LesionContracts.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class LesionReportController {
    private final LesionReportService service;
    public LesionReportController(LesionReportService service){this.service=service;}
    @PostMapping("/internal/ai/exam/lesion-organize")
    public Result<ComparisonOutput> organize(@RequestBody ComparisonOutput input){return Result.success(service.organize(input));}
    @PostMapping("/internal/ai/exam/lesion-compare")
    public Result<ComparisonOutput> compare(@RequestBody Comparison input){return Result.success(service.compare(input));}
}
