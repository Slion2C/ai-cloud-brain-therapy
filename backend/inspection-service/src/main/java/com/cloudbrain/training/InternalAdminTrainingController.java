package com.cloudbrain.training;

import com.cloudbrain.common.Result;
import com.cloudbrain.training.TrainingService.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

/** Admin supervision of training, reached only through admin-service. Case authoring stays in the doctor workstation. */
@RestController
@RequestMapping("/internal/admin/training")
public class InternalAdminTrainingController {
    private final TrainingService service;
    public InternalAdminTrainingController(TrainingService service){this.service=service;}

    @GetMapping("/overview") public Result<AdminOverview> overview(){return Result.success(service.adminOverview());}
    @GetMapping("/cases") public Result<List<AdminCase>> cases(){return Result.success(service.adminCases());}
    @PostMapping("/cases/{id}/retire") public Result<AdminCase> retire(@PathVariable Long id){return Result.success(service.retireCase(id));}
    @GetMapping("/invites") public Result<List<InviteView>> invites(){return Result.success(service.allInvites());}
    @PostMapping("/invites") public Result<InviteView> createInvite(@RequestParam Long adminId,@RequestBody CreateInvite input){return Result.success(service.createInvite(adminId,TrainingInvite.ADMIN,input));}
    @PutMapping("/invites/{id}") public Result<InviteView> updateInvite(@PathVariable Long id,@RequestBody UpdateInvite input){return Result.success(service.updateInvite(id,input));}
    @GetMapping("/export.csv") public Result<String> export(){return Result.success(service.exportCsv());}
}
