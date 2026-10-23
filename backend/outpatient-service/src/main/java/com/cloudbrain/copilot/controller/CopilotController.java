package com.cloudbrain.copilot.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.copilot.dto.CopilotDtos;
import com.cloudbrain.copilot.service.CopilotService;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.OutpatientCurrentUserService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/doctor/copilot")
public class CopilotController {
    private final OutpatientCurrentUserService users; private final CopilotService service;
    public CopilotController(OutpatientCurrentUserService users,CopilotService service){this.users=users;this.service=service;}
    @PostMapping("/sessions")
    public Result<CopilotDtos.SessionResponse> create(@RequestHeader(value="Authorization",required=false) String auth,@RequestBody CopilotDtos.SessionRequest request){return Result.success(service.resume(users.requireDoctor(auth),request));}
    @GetMapping("/sessions/{sessionId}")
    public Result<CopilotDtos.SessionResponse> get(@RequestHeader(value="Authorization",required=false) String auth,@PathVariable String sessionId){return Result.success(service.resumeExisting(users.requireDoctor(auth),sessionId));}
    @GetMapping("/context")
    public Result<CopilotDtos.ContextResponse> context(@RequestHeader(value="Authorization",required=false) String auth,@RequestParam Long registrationId){return Result.success(service.context(users.requireDoctor(auth),registrationId));}
    @PostMapping("/sessions/{sessionId}/segments")
    public Result<CopilotDtos.SegmentResponse> segment(@RequestHeader(value="Authorization",required=false) String auth,@PathVariable String sessionId,@RequestBody CopilotDtos.SegmentRequest request){return Result.success(service.append(users.requireDoctor(auth),sessionId,request));}
    @PutMapping("/sessions/{sessionId}/segments/{segmentId}")
    public Result<CopilotDtos.SegmentResponse> editSegment(@RequestHeader(value="Authorization",required=false) String auth,@PathVariable String sessionId,@PathVariable String segmentId,@RequestBody CopilotDtos.SegmentRequest request){return Result.success(service.editSegment(users.requireDoctor(auth),sessionId,segmentId,request));}
    @PostMapping("/sessions/{sessionId}/draft")
    public Result<CopilotDtos.DraftResponse> draft(@RequestHeader(value="Authorization",required=false) String auth,@PathVariable String sessionId,@RequestBody CopilotDtos.DraftRequest request){return Result.success(service.generate(users.requireDoctor(auth),sessionId,request));}
    @PostMapping("/sessions/{sessionId}/draft/confirm")
    public Result<CopilotDtos.DraftResponse> confirm(@RequestHeader(value="Authorization",required=false) String auth,@PathVariable String sessionId,@RequestBody CopilotDtos.DraftRequest request){return Result.success(service.confirm(users.requireDoctor(auth),sessionId,request));}
    @PostMapping("/sessions/{sessionId}/alerts/{alertId}")
    public Result<CopilotDtos.SessionResponse> acknowledge(@RequestHeader(value="Authorization",required=false) String auth,@PathVariable String sessionId,@PathVariable String alertId,@RequestBody CopilotDtos.AlertRequest request){return Result.success(service.acknowledge(users.requireDoctor(auth),sessionId,alertId,request));}
}
