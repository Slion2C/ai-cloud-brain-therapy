package com.cloudbrain.triage.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.triage.TriageContracts.BatchRequest;
import com.cloudbrain.common.triage.TriageContracts.Handoff;
import com.cloudbrain.triage.service.TriageHandoffService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/internal/ai/triage")
public class TriageInternalController {
    private final TriageHandoffService service;

    public TriageInternalController(TriageHandoffService service) {
        this.service = service;
    }

    @PostMapping("/handoffs")
    public Result<List<Handoff>> handoffs(@RequestBody BatchRequest request) {
        return Result.success(service.handoffs(request == null ? null : request.refs()));
    }
}
