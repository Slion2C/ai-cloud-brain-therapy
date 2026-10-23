package com.cloudbrain.ai.lab;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.lab.LabContracts.*;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/internal/ai/lab")
public class LabInternalController {
    private final LabModelService service;
    public LabInternalController(LabModelService service){this.service=service;}
    @PostMapping("/analyze") public Result<Analysis> analyze(@RequestBody AnalysisRequest r){return Result.success(service.analyze(r));}
    @PostMapping("/report") public Result<Report> report(@RequestBody ReportRequest r){return Result.success(service.report(r));}
    @PostMapping("/compare") public Result<Comparison> compare(@RequestBody ComparisonRequest r){return Result.success(service.compare(r));}
}
