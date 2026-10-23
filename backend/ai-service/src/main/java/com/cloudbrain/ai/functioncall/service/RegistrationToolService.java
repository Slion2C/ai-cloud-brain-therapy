package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

@Service
public class RegistrationToolService {

    private final RegistrationInternalClient registrationInternalClient;

    public RegistrationToolService(RegistrationInternalClient registrationInternalClient) {
        this.registrationInternalClient = registrationInternalClient;
    }

    @Tool(description = "Query doctor queue count and estimated waiting time")
    public AiToolResult queryQueueEstimate(Long doctorId) {
        String arguments = "doctorId=" + value(doctorId);
        if (doctorId == null) {
            return AiToolResult.failure("registration_queue_query", arguments, "doctorId 不能为空");
        }
        var estimate = registrationInternalClient.queueEstimate(doctorId);
        String result = estimate.doctorName() + "今日挂号总数 " + estimate.todayTotal()
                + "，待处理/就诊中 " + estimate.activeCount()
                + "，预计等待约 " + estimate.estimatedWaitMinutes() + " 分钟。";
        return AiToolResult.success("registration_queue_query", arguments, result);
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
