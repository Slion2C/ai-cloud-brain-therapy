package com.cloudbrain.training;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.training.TrainingService.*;
import com.cloudbrain.common.training.TrainingDraftContracts;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/training")
public class TrainingController {
    private final CurrentDoctorService doctors;
    private final TrainingService service;
    private final TrainingTutorService tutor;
    private final TrainingMedicalReview reviews;
    public TrainingController(CurrentDoctorService doctors,TrainingService service,TrainingTutorService tutor,TrainingMedicalReview reviews){this.doctors=doctors;this.service=service;this.tutor=tutor;this.reviews=reviews;}

    @GetMapping("/teacher/reviews") public Result<List<TrainingMedicalReview.CaseReview>> reviews(@RequestHeader("Authorization") String auth){return Result.success(reviews.list(doctors.requireDoctor(auth)));}
    @GetMapping("/teacher/reviews/coverage") public Result<TrainingMedicalReview.Coverage> coverage(@RequestHeader("Authorization") String auth){return Result.success(reviews.coverage(doctors.requireDoctor(auth)));}
    @GetMapping("/teacher/cases/{id}/reviews") public Result<List<TrainingMedicalReview.Review>> reviewHistory(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(reviews.history(doctors.requireDoctor(auth),id));}
    @PostMapping("/teacher/cases/{id}/reviews") public Result<TrainingMedicalReview.CaseReview> review(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody TrainingMedicalReview.Input input){return Result.success(reviews.review(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/teacher/cases/{id}/review-request") public Result<TrainingMedicalReview.Notice> requestReview(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.requestMedicalReview(doctors.requireDoctor(auth),id));}

    @GetMapping("/cases") public Result<List<CaseSummary>> list(@RequestHeader("Authorization") String auth){return Result.success(service.list(doctors.requireDoctor(auth)));}
    @GetMapping("/cases/{id}") public Result<CaseDetail> detail(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.detail(doctors.requireDoctor(auth),id));}
    @PostMapping("/cases/{id}/attempt") public Result<CaseDetail> start(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.start(doctors.requireDoctor(auth),id));}
    @PutMapping("/cases/{id}/answers/{index}") public Result<CaseDetail> answer(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable int index,@RequestBody AnswerInput input){return Result.success(service.answer(doctors.requireDoctor(auth),id,index,input));}
    @PostMapping("/cases/{id}/submit") public Result<CaseDetail> submit(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.submit(doctors.requireDoctor(auth),id));}
    @PostMapping("/cases/{id}/events") public Result<Void> event(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody EventInput input){service.event(doctors.requireDoctor(auth),id,input);return Result.success(null);}
    @GetMapping("/cases/{id}/sources/{ref}/preview") public Result<ExamMediaService.Preview> preview(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable String ref){return Result.success(service.preview(doctors.requireDoctor(auth),id,ref));}

    @GetMapping("/leaderboard") public Result<Leaderboard> leaderboard(@RequestHeader("Authorization") String auth,@RequestParam(required=false) String track,@RequestParam(required=false) String group){return Result.success(service.leaderboard(doctors.requireDoctor(auth),track,group));}

    @GetMapping("/cases/{id}/staged") public Result<StagedDetail> stagedDetail(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.stagedDetail(doctors.requireDoctor(auth),id));}
    @PostMapping("/cases/{id}/staged/attempt") public Result<StagedDetail> startStaged(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.startStaged(doctors.requireDoctor(auth),id));}
    @PutMapping("/cases/{id}/stages/{no}/answer") public Result<StagedDetail> saveStage(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable int no,@RequestBody JsonNode body){return Result.success(service.saveStage(doctors.requireDoctor(auth),id,no,body));}
    @PostMapping("/cases/{id}/stages/{no}/submit") public Result<StagedDetail> submitStage(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable int no){return Result.success(service.submitStage(doctors.requireDoctor(auth),id,no));}
    @PostMapping("/cases/{id}/stages/1/questions/{questionId}") public Result<StagedDetail> ask(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable String questionId){return Result.success(service.askQuestion(doctors.requireDoctor(auth),id,questionId));}
    @PostMapping("/cases/{id}/stages/1/step") public Result<StagedDetail> step(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody StagedContracts.StepChoice input){return Result.success(service.stepLabReading(doctors.requireDoctor(auth),id,input));}

    // AI tutor: never part of scoring; explanations only after the student's own submission.
    @PostMapping("/cases/{id}/stages/1/ask") public Result<TrainingTutorService.AskResult> askFree(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody TrainingTutorService.AskInput input){return Result.success(tutor.ask(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/cases/{id}/stages/3/synthesis") public Result<TrainingTutorService.ResultSynthesis> resultSynthesis(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(tutor.synthesizeResult(doctors.requireDoctor(auth),id));}
    @GetMapping("/cases/{id}/ai/notes") public Result<TrainingTutorService.Notes> aiNotes(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestParam(required=false) Integer stage){return Result.success(tutor.notes(doctors.requireDoctor(auth),id,stage));}
    @PostMapping("/cases/{id}/ai/explain") public Result<TrainingTutorService.Notes> aiExplain(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody(required=false) TrainingTutorService.ExplainInput input){return Result.success(tutor.explain(doctors.requireDoctor(auth),id,input==null?null:input.stageNo()));}
    @PostMapping("/cases/{id}/ai/follow-up") public Result<TrainingTutorService.Notes> aiFollowUp(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody TrainingTutorService.FollowUpInput input){return Result.success(tutor.followUp(doctors.requireDoctor(auth),id,input));}
    @GetMapping("/me/profile") public Result<StudentProfile> profile(@RequestHeader("Authorization") String auth){return Result.success(service.profile(doctors.requireDoctor(auth)));}
    @PutMapping("/me/profile") public Result<StudentProfile> updateProfile(@RequestHeader("Authorization") String auth,@RequestBody ProfileEdit input){return Result.success(service.updateProfile(doctors.requireDoctor(auth),input));}
    @GetMapping("/me/report") public Result<TrainingTutorService.Report> report(@RequestHeader("Authorization") String auth){return Result.success(tutor.report(doctors.requireDoctor(auth)));}
    @PostMapping("/me/report") public Result<TrainingTutorService.Report> generateReport(@RequestHeader("Authorization") String auth){return Result.success(tutor.generateReport(doctors.requireDoctor(auth)));}

    @PostMapping("/teacher/cases/staged") public Result<TeacherCase> createStaged(@RequestHeader("Authorization") String auth,@RequestBody CreateStaged input){return Result.success(service.createStaged(doctors.requireDoctor(auth),input));}
    @GetMapping("/teacher/source-visits") public Result<List<SourceVisitView>> sourceVisits(@RequestHeader("Authorization") String auth,
            @RequestParam(required=false) String keyword,@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="50") int size,
            @RequestParam(defaultValue="ALL") String completion){return Result.success(service.sourceVisits(doctors.requireDoctor(auth),keyword,from,to,page,size,completion));}
    @PostMapping("/teacher/capture") public Result<CaptureJobView> capture(@RequestHeader("Authorization") String auth,@RequestBody CaptureRequest input){return Result.success(service.startCapture(doctors.requireDoctor(auth),input));}
    @GetMapping("/teacher/capture/{jobId}") public Result<CaptureJobView> captureStatus(@RequestHeader("Authorization") String auth,@PathVariable Long jobId){return Result.success(service.capture(doctors.requireDoctor(auth),jobId));}
    @GetMapping("/teacher/capture/registration/{registrationId}") public Result<CaptureJobView> captureForRegistration(@RequestHeader("Authorization") String auth,@PathVariable Long registrationId){return Result.success(service.captureForRegistration(doctors.requireDoctor(auth),registrationId));}
    @PostMapping("/teacher/capture/{jobId}/retry") public Result<CaptureJobView> captureRetry(@RequestHeader("Authorization") String auth,@PathVariable Long jobId){return Result.success(service.retryCapture(doctors.requireDoctor(auth),jobId));}
    @PostMapping("/teacher/cases/lab-reading") public Result<TeacherCase> createLabReading(@RequestHeader("Authorization") String auth,@RequestBody CreateLabReading input){return Result.success(service.createLabReading(doctors.requireDoctor(auth),input));}
    @PutMapping("/teacher/cases/{id}/stages/{no}") public Result<TeacherCase> updateStage(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable int no,@RequestBody StageEdit input){return Result.success(service.updateStage(doctors.requireDoctor(auth),id,no,input));}
    @PutMapping("/teacher/cases/{id}/media-review") public Result<TeacherCase> mediaReview(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody MediaReviewInput input){return Result.success(service.updateMediaReview(doctors.requireDoctor(auth),id,input));}
    @GetMapping("/teacher/cases/{id}/sources/{ref}/preview") public Result<ExamMediaService.Preview> teacherMediaPreview(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable String ref){return Result.success(service.teacherMediaPreview(doctors.requireDoctor(auth),id,ref));}
    @GetMapping("/teacher/drafts") public Result<List<TrainingDraftSummary>> teacherDrafts(@RequestHeader("Authorization") String auth){return Result.success(service.teacherDrafts(doctors.requireDoctor(auth)));}
    @GetMapping("/teacher/cases/{id}") public Result<TeacherCase> teacherCase(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.teacherCase(doctors.requireDoctor(auth),id));}
    @GetMapping("/teacher/cases") public Result<List<TeacherCase>> teacherCases(@RequestHeader("Authorization") String auth){return Result.success(service.teacherCases(doctors.requireDoctor(auth)));}
    @PostMapping("/teacher/cases") public Result<TeacherCase> createCase(@RequestHeader("Authorization") String auth,@RequestBody CreateCase input){return Result.success(service.createCase(doctors.requireDoctor(auth),input));}
    @PutMapping("/teacher/cases/{id}") public Result<TeacherCase> updateCase(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody UpdateCase input){return Result.success(service.updateCase(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/teacher/cases/{id}/difficulty/ai") public Result<TeacherCase> aiDifficulty(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.aiDifficulty(doctors.requireDoctor(auth),id));}
    @PostMapping("/teacher/cases/{id}/ai-draft") public Result<TrainingDraftContracts.Result> aiDraft(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.generateAiDraft(doctors.requireDoctor(auth),id));}
    @PostMapping("/teacher/cases/{id}/lab-panel") public Result<TeacherCase> labPanel(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.fillLabPanel(doctors.requireDoctor(auth),id));}
    @PostMapping("/teacher/cases/{id}/ai-draft/apply") public Result<TeacherCase> applyAiDraft(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody TrainingDraftContracts.ApplyRequest input){return Result.success(service.applyAiDraft(doctors.requireDoctor(auth),id,input));}
    @GetMapping("/teacher/invites") public Result<List<InviteView>> invites(@RequestHeader("Authorization") String auth){return Result.success(service.invites(doctors.requireDoctor(auth)));}
    @PostMapping("/teacher/invites") public Result<InviteView> createInvite(@RequestHeader("Authorization") String auth,@RequestBody CreateInvite input){return Result.success(service.createInvite(doctors.requireDoctor(auth),input));}
    @PutMapping("/teacher/invites/{id}") public Result<InviteView> updateInvite(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody UpdateInvite input){return Result.success(service.updateInvite(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/teacher/invites/{id}/code") public Result<InviteView> rotateInviteCode(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(service.rotateInviteCode(doctors.requireDoctor(auth),id));}
    @GetMapping("/teacher/case-assignments") public Result<List<CaseAssignment>> caseAssignments(@RequestHeader("Authorization") String auth){return Result.success(service.caseAssignments(doctors.requireDoctor(auth)));}
    @PutMapping("/teacher/cases/{id}/assignments") public Result<TeacherCase> updateCaseAssignments(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody CaseAssignmentUpdate input){return Result.success(service.updateCaseAssignments(doctors.requireDoctor(auth),id,input));}
    @GetMapping("/teacher/export.csv") public ResponseEntity<byte[]> export(@RequestHeader("Authorization") String auth){
        byte[] body=service.exportCsv(doctors.requireDoctor(auth)).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"training-"+LocalDate.now()+".csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8")).body(body);
    }
}
