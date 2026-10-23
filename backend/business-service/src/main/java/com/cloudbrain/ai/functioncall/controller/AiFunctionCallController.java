package com.cloudbrain.ai.functioncall.controller;

import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.ai.functioncall.dto.AiFunctionCallRequest;
import com.cloudbrain.ai.functioncall.dto.AiFunctionCallResponse;
import com.cloudbrain.ai.functioncall.service.AiFunctionCallingService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai/function-call")
public class AiFunctionCallController {

    private final AiFunctionCallingService aiFunctionCallingService;
    private final CurrentDoctorService currentDoctorService;
    private final CurrentAdminService currentAdminService;

    public AiFunctionCallController(AiFunctionCallingService aiFunctionCallingService,
                                    CurrentDoctorService currentDoctorService,
                                    CurrentAdminService currentAdminService) {
        this.aiFunctionCallingService = aiFunctionCallingService;
        this.currentDoctorService = currentDoctorService;
        this.currentAdminService = currentAdminService;
    }

    @PostMapping
    public Result<AiFunctionCallResponse> call(@RequestBody AiFunctionCallRequest request,
                                               HttpServletRequest httpServletRequest) {
        String authorization = httpServletRequest.getHeader("Authorization");
        try {
            DoctorAccount doctorAccount = currentDoctorService.requireDoctor(authorization);
            return Result.success(aiFunctionCallingService.callAsDoctor(request, doctorAccount));
        } catch (BusinessException doctorException) {
            if (doctorException.getCode() != 401 && doctorException.getCode() != 403) {
                throw doctorException;
            }
            try {
                currentAdminService.requireAdmin(authorization);
                return Result.success(aiFunctionCallingService.callAsAdmin(request));
            } catch (BusinessException adminException) {
                if (doctorException.getCode() == 401 && adminException.getCode() == 401) {
                    throw new BusinessException(401, "未登录或 Token 缺失");
                }
                throw new BusinessException(403, "仅医生或管理员可使用 Function Calling 调试接口");
            }
        }
    }
}
