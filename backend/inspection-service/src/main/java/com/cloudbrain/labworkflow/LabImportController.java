package com.cloudbrain.labworkflow;
import com.cloudbrain.common.*;
import com.cloudbrain.common.lab.LabProfile;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import static com.cloudbrain.labworkflow.LabImportContracts.*;
@RestController @RequestMapping("/api/lab-order/lab-doctor")
public class LabImportController {
    private final CurrentDoctorService doctors;private final LabImportService service;private final LabImportParser parser;
    public LabImportController(CurrentDoctorService doctors,LabImportService service,LabImportParser parser){this.doctors=doctors;this.service=service;this.parser=parser;}
    @GetMapping("/import-template") public ResponseEntity<byte[]> template(@RequestHeader("Authorization")String auth,@RequestParam String profile,@RequestParam String format){LabWorkflowService.authorize(doctors.requireDoctor(auth));byte[] bytes=parser.template(LabProfile.require(profile),format);return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=lab-"+profile+"."+format).contentType(MediaType.parseMediaType(format.equals("csv")?"text/csv;charset=UTF-8":"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).body(bytes);}
    @PostMapping("/orders/{id}/imports/preview") public Result<View> preview(@RequestHeader("Authorization")String auth,@PathVariable Long id,@RequestParam("file")MultipartFile file)throws java.io.IOException{var d=doctors.requireDoctor(auth);LabWorkflowService.authorize(d);if(file.isEmpty()||file.getSize()>10L*1024*1024)throw new BusinessException("导入文件最大10MB，不能为空");return Result.success(service.preview(d,id,file.getOriginalFilename(),file.getBytes()));}
    @GetMapping("/orders/{id}/imports") public Result<List<View>> list(@RequestHeader("Authorization")String auth,@PathVariable Long id){return Result.success(service.list(doctors.requireDoctor(auth),id));}
    @GetMapping("/orders/{id}/imports/{importId}") public Result<View> get(@RequestHeader("Authorization")String auth,@PathVariable Long id,@PathVariable Long importId){return Result.success(service.get(doctors.requireDoctor(auth),id,importId));}
    @PostMapping("/orders/{id}/imports/{importId}/confirm") public Result<Applied> confirm(@RequestHeader("Authorization")String auth,@PathVariable Long id,@PathVariable Long importId,@RequestBody Confirm body){
        try{return Result.success(service.confirm(doctors.requireDoctor(auth),id,importId,body));}
        catch(org.springframework.dao.DataIntegrityViolationException e){throw new BusinessException(409,"来源报告版本已被其他请求接收，请刷新核对其归属，不会重复导入");}
    }
}
