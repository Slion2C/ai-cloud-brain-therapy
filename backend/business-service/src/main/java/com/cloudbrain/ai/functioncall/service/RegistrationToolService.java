package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class RegistrationToolService {

    private static final int DEFAULT_INTERVAL_MINUTES = 8;

    private final DoctorRepository doctorRepository;
    private final RegistrationRepository registrationRepository;

    public RegistrationToolService(DoctorRepository doctorRepository,
                                   RegistrationRepository registrationRepository) {
        this.doctorRepository = doctorRepository;
        this.registrationRepository = registrationRepository;
    }

    @Tool(description = "Query doctor queue count and estimated waiting time")
    public AiToolResult queryQueueEstimate(Long doctorId) {
        String arguments = "doctorId=" + value(doctorId);
        if (doctorId == null) {
            return AiToolResult.failure("registration_queue_query", arguments, "doctorId 不能为空");
        }
        Doctor doctor = doctorRepository.findById(doctorId).orElse(null);
        if (doctor == null || !Boolean.TRUE.equals(doctor.getEnabled())) {
            return AiToolResult.failure("registration_queue_query", arguments, "医生不存在或未启用");
        }
        LocalDate today = LocalDate.now();
        long activeCount = registrationRepository.countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(
                doctorId,
                today,
                "上午",
                List.of("PENDING", "IN_PROGRESS")
        ) + registrationRepository.countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(
                doctorId,
                today,
                "下午",
                List.of("PENDING", "IN_PROGRESS")
        );
        long allToday = registrationRepository.countByDoctorIdAndVisitDateAndTimeSlot(doctorId, today, "上午")
                + registrationRepository.countByDoctorIdAndVisitDateAndTimeSlot(doctorId, today, "下午");
        long estimatedWait = activeCount * DEFAULT_INTERVAL_MINUTES;
        String result = doctor.getName() + "今日挂号总数 " + allToday
                + "，待处理/就诊中 " + activeCount
                + "，默认按每人 " + DEFAULT_INTERVAL_MINUTES
                + " 分钟估算，预计等待约 " + estimatedWait + " 分钟。";
        return AiToolResult.success("registration_queue_query", arguments, result);
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
