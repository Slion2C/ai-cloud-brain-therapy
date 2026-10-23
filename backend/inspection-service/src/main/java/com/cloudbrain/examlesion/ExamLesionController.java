package com.cloudbrain.examlesion;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/exam-order/exam-doctor/ai/{orderId}/lesions")
public class ExamLesionController {
    private final CurrentDoctorService doctors;private final ExamLesionWorkflow service;
    public ExamLesionController(CurrentDoctorService doctors,ExamLesionWorkflow service){this.doctors=doctors;this.service=service;}
    public record Version(int version){}
    @GetMapping public Result<Object> get(@RequestHeader("Authorization")String auth,@PathVariable Long orderId){return Result.success(service.status(doctors.requireDoctor(auth),orderId));}
    @PostMapping("/import") public Result<Object> upload(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@RequestPart MultipartFile[] files){return Result.success(service.upload(doctors.requireDoctor(auth),orderId,files));}
    @PostMapping("/select") public Result<Object> select(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@RequestBody ExamLesionWorkflow.Select body){return Result.success(service.select(doctors.requireDoctor(auth),orderId,body));}
    @GetMapping("/series/{series}/slices/{index}") public Result<Object> preview(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@PathVariable String series,@PathVariable int index,@RequestParam(defaultValue="1500")double width,@RequestParam(defaultValue="-600")double center){return Result.success(service.preview(doctors.requireDoctor(auth),orderId,series,index,width,center));}
    @PostMapping("/detect") public Result<Object> detect(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@RequestBody Version v){return Result.success(service.detect(doctors.requireDoctor(auth),orderId,v.version()));}
    @PostMapping("/confirm") public Result<Object> confirm(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@RequestBody ExamLesionWorkflow.Review body){return Result.success(service.confirm(doctors.requireDoctor(auth),orderId,body));}
    @PostMapping("/retrieve") public Result<Object> retrieve(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@RequestBody Version v){return Result.success(service.retrieve(doctors.requireDoctor(auth),orderId,v.version()));}
    @PostMapping("/cancel") public Result<Object> cancel(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@RequestBody Version v){return Result.success(service.cancel(doctors.requireDoctor(auth),orderId,v.version()));}
    @GetMapping("/cases/{lesionId}") public Result<Object> cases(@RequestHeader("Authorization")String auth,@PathVariable Long orderId,@PathVariable String lesionId){return Result.success(service.cases(doctors.requireDoctor(auth),orderId,lesionId));}
}
