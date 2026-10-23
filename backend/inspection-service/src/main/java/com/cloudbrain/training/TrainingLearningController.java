package com.cloudbrain.training;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.training.TrainingLearningService.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/training/cases/{id}")
public class TrainingLearningController {
    private final CurrentDoctorService doctors;
    private final TrainingLearningService learning;
    public TrainingLearningController(CurrentDoctorService doctors,TrainingLearningService learning) { this.doctors=doctors;this.learning=learning; }
    @GetMapping("/learning") public Result<Capability> capability(@RequestHeader("Authorization") String auth,@PathVariable Long id) {
        return Result.success(learning.capability(doctors.requireDoctor(auth),id));
    }
    @GetMapping("/stages/{no}/reasoning") public Result<ReasoningView> get(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable int no,@RequestParam(required=false) String draftToken) {
        return Result.success(learning.get(doctors.requireDoctor(auth),id,no,draftToken));
    }
    @PutMapping("/stages/{no}/reasoning") public Result<ReasoningView> save(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable int no,@RequestParam(required=false) String draftToken,@RequestBody SaveReasoning input) {
        return Result.success(learning.save(doctors.requireDoctor(auth),id,no,draftToken,input));
    }
    @PostMapping("/stages/{no}/reasoning/generate") public Result<ReasoningView> generate(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable int no,@RequestParam(required=false) String draftToken) {
        return Result.success(learning.generate(doctors.requireDoctor(auth),id,no,draftToken));
    }
    @GetMapping("/revisions") public Result<RevisionList> list(@RequestHeader("Authorization") String auth,@PathVariable Long id) {
        return Result.success(learning.list(doctors.requireDoctor(auth),id));
    }
    @PutMapping("/revisions/draft") public Result<LearningRevision> draft(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody RevisionInput input) {
        return Result.success(learning.saveDraft(doctors.requireDoctor(auth),id,input));
    }
    @PostMapping("/revisions/submit") public Result<LearningRevision> submit(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody RevisionInput input) {
        return Result.success(learning.submitRevision(doctors.requireDoctor(auth),id,input));
    }
    @PostMapping("/revisions/{revisionId}/review") public Result<LearningRevision> review(@RequestHeader("Authorization") String auth,@PathVariable Long id,@PathVariable Long revisionId) {
        return Result.success(learning.reviewRevision(doctors.requireDoctor(auth),id,revisionId));
    }
}
