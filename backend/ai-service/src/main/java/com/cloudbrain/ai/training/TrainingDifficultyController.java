package com.cloudbrain.ai.training;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.training.DifficultyContracts.Request;
import com.cloudbrain.common.training.TrainingDraftContracts;
import com.cloudbrain.common.training.TutorContracts.*;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/internal/ai/training")
public class TrainingDifficultyController {
    private final TrainingDifficultyService service;
    private final TrainingDraftService draftService;
    private final TrainingDeidentifyService deidentifyService;
    private final TrainingTutorService tutor;
    public TrainingDifficultyController(TrainingDifficultyService service,TrainingDraftService draftService,TrainingDeidentifyService deidentifyService,TrainingTutorService tutor){this.service=service;this.draftService=draftService;this.deidentifyService=deidentifyService;this.tutor=tutor;}
    @PostMapping("/difficulty") public Result<com.cloudbrain.common.training.DifficultyContracts.Result> difficulty(@RequestBody Request r){return Result.success(service.rate(r));}
    @PostMapping("/draft") public Result<TrainingDraftContracts.Result> draft(@RequestBody TrainingDraftContracts.Request r){return Result.success(draftService.draft(r));}
    @PostMapping("/deidentify") public Result<com.cloudbrain.common.training.TrainingDeidentifyContracts.Result> deidentify(@RequestBody com.cloudbrain.common.training.TrainingDeidentifyContracts.Request r){return Result.success(deidentifyService.deidentify(r));}
    @PostMapping("/match") public Result<MatchResult> match(@RequestBody MatchRequest r){return Result.success(tutor.match(r));}
    @PostMapping("/explain") public Result<ExplainResult> explain(@RequestBody ExplainRequest r){return Result.success(tutor.explain(r));}
    @PostMapping("/result-review") public Result<ReviewResult> reviewResult(@RequestBody ReviewRequest r){return Result.success(tutor.reviewResult(r));}
    @PostMapping("/reasoning") public Result<com.cloudbrain.common.training.LearningContracts.ReasoningDocument> organize(@RequestBody com.cloudbrain.common.training.LearningContracts.ReasoningRequest r){return Result.success(tutor.organize(r));}
    @PostMapping("/follow-up") public Result<FollowUpResult> followUp(@RequestBody FollowUpRequest r){return Result.success(tutor.followUp(r));}
    @PostMapping("/report") public Result<ReportResult> report(@RequestBody ReportRequest r){return Result.success(tutor.report(r));}
}
