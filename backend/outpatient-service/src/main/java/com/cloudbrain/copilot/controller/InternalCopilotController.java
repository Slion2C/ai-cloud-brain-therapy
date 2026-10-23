package com.cloudbrain.copilot.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.copilot.dto.CopilotDtos;
import com.cloudbrain.copilot.service.CopilotService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/internal/copilot")
public class InternalCopilotController {
    private final CopilotService service;
    public InternalCopilotController(CopilotService service){this.service=service;}
    @GetMapping("/registrations/{registrationId}/completion-status")
    public Result<CopilotDtos.CompleteStatus> completionStatus(@PathVariable Long registrationId,
                                                               @RequestParam Long doctorId,
                                                               @RequestParam(required=false) String sessionId,
                                                               @RequestParam(required=false) String confirmedDraftId,
                                                               @RequestParam(required=false) List<String> highRiskAlertIds){
        return Result.success(service.completionStatus(registrationId,sessionId,doctorId,confirmedDraftId,highRiskAlertIds));
    }
    @PostMapping("/registrations/{registrationId}/complete")
    public Result<Void> complete(@PathVariable Long registrationId,@RequestParam Long doctorId,@RequestParam(required=false) String sessionId){
        service.completeSession(registrationId,sessionId,doctorId); return Result.success(null);
    }
}
