package com.cloudbrain.examai;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/exam-order/exam-doctor/ai/{orderId}")
public class ExamWorkflowController {
    private final CurrentDoctorService doctors;
    private final ExamWorkflowService service;
    public ExamWorkflowController(CurrentDoctorService doctors,ExamWorkflowService service){this.doctors=doctors;this.service=service;}
    @PostMapping("/analysis") public Result<ExamWorkflowService.TaskView> analyze(@RequestHeader("Authorization") String auth,@PathVariable Long orderId,@RequestBody ExamWorkflowService.Start input){return Result.success(service.analyze(doctors.requireDoctor(auth),orderId,input));}
    @GetMapping("/tasks") public Result<List<ExamWorkflowService.TaskView>> list(@RequestHeader("Authorization") String auth,@PathVariable Long orderId){return Result.success(service.list(doctors.requireDoctor(auth),orderId));}
    @GetMapping("/tasks/{id}") public Result<ExamWorkflowService.TaskView> get(@RequestHeader("Authorization") String auth,@PathVariable Long orderId,@PathVariable Long id){return Result.success(service.get(doctors.requireDoctor(auth),orderId,id));}
    @PostMapping("/tasks/{id}/confirm") public Result<ExamWorkflowService.TaskView> confirm(@RequestHeader("Authorization") String auth,@PathVariable Long orderId,@PathVariable Long id,@RequestBody ExamWorkflowService.Review input){return Result.success(service.confirm(doctors.requireDoctor(auth),orderId,id,input));}
    public record Version(int version){}
    @PostMapping("/tasks/{id}/review-edit") public Result<ExamWorkflowService.TaskView> edit(@RequestHeader("Authorization") String auth,@PathVariable Long orderId,@PathVariable Long id){return Result.success(service.editReview(doctors.requireDoctor(auth),orderId,id));}
    @PostMapping("/tasks/{id}/report") public Result<ExamWorkflowService.TaskView> report(@RequestHeader("Authorization") String auth,@PathVariable Long orderId,@PathVariable Long id,@RequestBody Version input){return Result.success(service.report(doctors.requireDoctor(auth),orderId,id,input.version()));}
    @PostMapping("/tasks/{id}/adopt") public Result<ExamWorkflowService.TaskView> adopt(@RequestHeader("Authorization") String auth,@PathVariable Long orderId,@PathVariable Long id){return Result.success(service.adopt(doctors.requireDoctor(auth),orderId,id));}
    @PostMapping("/invalidate") public Result<Void> invalidate(@RequestHeader("Authorization") String auth,@PathVariable Long orderId){service.invalidate(doctors.requireDoctor(auth),orderId);return Result.success(null);}
    @GetMapping("/attachments/{id}/preview") public Result<ExamMediaService.Preview> preview(@RequestHeader("Authorization") String auth,@PathVariable Long orderId,@PathVariable Long id,@RequestParam(defaultValue="1") int page){return Result.success(service.preview(doctors.requireDoctor(auth),orderId,id,page));}
}
