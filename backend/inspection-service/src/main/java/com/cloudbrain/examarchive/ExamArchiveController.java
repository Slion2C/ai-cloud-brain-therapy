package com.cloudbrain.examarchive;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import static com.cloudbrain.examarchive.ArchiveContracts.*;

@RestController
@RequestMapping("/api/exam-order/exam-doctor/archive")
public class ExamArchiveController {
    private final CurrentDoctorService doctors;
    private final ExamArchiveService archive;
    private final ExamComparisonService comparisons;
    public ExamArchiveController(CurrentDoctorService doctors,ExamArchiveService archive,ExamComparisonService comparisons){this.doctors=doctors;this.archive=archive;this.comparisons=comparisons;}
    @GetMapping("/patients") public Result<Page<PatientRow>> patients(@RequestHeader("Authorization") String auth,@RequestParam(defaultValue="") String keyword,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return Result.success(archive.patients(doctors.requireDoctor(auth),keyword,page,size));}
    @GetMapping("/patients/{id}/exams") public Result<Page<ExamRow>> timeline(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestParam(defaultValue="") String profile,@RequestParam(defaultValue="90") int days,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,@RequestParam(defaultValue="false") boolean relatedOnly){return Result.success(archive.timeline(doctors.requireDoctor(auth),id,profile,days,page,size,relatedOnly));}
    @GetMapping("/exams/{id}") public Result<Detail> detail(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(archive.detail(doctors.requireDoctor(auth),id));}
    @PostMapping("/exams/{id}/metadata") public Result<Metadata> metadata(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody Metadata input){return Result.success(archive.saveMetadata(doctors.requireDoctor(auth),id,input));}
    @GetMapping("/exams/{id}/related") public Result<List<Candidate>> related(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestParam(defaultValue="90") int days){return Result.success(archive.related(doctors.requireDoctor(auth),id,days));}
    @GetMapping("/compatibility") public Result<Compatibility> compatibility(@RequestHeader("Authorization") String auth,@RequestParam Long previous,@RequestParam Long current){return Result.success(archive.compareConditions(doctors.requireDoctor(auth),previous,current));}
    @PostMapping("/comparisons") public Result<TaskView> start(@RequestHeader("Authorization") String auth,@RequestBody Start input){return Result.success(comparisons.start(doctors.requireDoctor(auth),input));}
    @GetMapping("/comparisons/{id}") public Result<TaskView> task(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(comparisons.get(doctors.requireDoctor(auth),id));}
    @GetMapping("/exams/{id}/comparisons") public Result<List<TaskView>> tasks(@RequestHeader("Authorization") String auth,@PathVariable Long id){return Result.success(comparisons.list(doctors.requireDoctor(auth),id));}
    @PostMapping("/comparisons/{id}/confirm") public Result<TaskView> confirm(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody Review input){return Result.success(comparisons.confirm(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/comparisons/{id}/edit") public Result<TaskView> edit(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody Version input){return Result.success(comparisons.edit(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/comparisons/{id}/cancel") public Result<TaskView> cancel(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody Version input){return Result.success(comparisons.cancel(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/comparisons/{id}/apply") public Result<Applied> apply(@RequestHeader("Authorization") String auth,@PathVariable Long id,@RequestBody Version input){return Result.success(comparisons.apply(doctors.requireDoctor(auth),id,input));}
    @PostMapping("/exams/{id}/invalidate") public Result<Void> invalidate(@RequestHeader("Authorization") String auth,@PathVariable Long id){comparisons.invalidateForOrder(doctors.requireDoctor(auth),id);return Result.success(null);}
}
