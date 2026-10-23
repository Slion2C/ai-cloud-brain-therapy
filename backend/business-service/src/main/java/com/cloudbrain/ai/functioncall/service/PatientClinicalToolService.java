package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.labresult.repository.LabResultRepository;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.RegistrationRepository;
import com.cloudbrain.triage.repository.TriageResultRepository;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.util.stream.Collectors;

@Service
public class PatientClinicalToolService {

    private final PatientRepository patientRepository;
    private final RegistrationRepository registrationRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ExamResultRepository examResultRepository;
    private final LabResultRepository labResultRepository;
    private final TriageResultRepository triageResultRepository;

    public PatientClinicalToolService(PatientRepository patientRepository,
                                      RegistrationRepository registrationRepository,
                                      MedicalRecordRepository medicalRecordRepository,
                                      PrescriptionRepository prescriptionRepository,
                                      ExamResultRepository examResultRepository,
                                      LabResultRepository labResultRepository,
                                      TriageResultRepository triageResultRepository) {
        this.patientRepository = patientRepository;
        this.registrationRepository = registrationRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.examResultRepository = examResultRepository;
        this.labResultRepository = labResultRepository;
        this.triageResultRepository = triageResultRepository;
    }

    public Patient requireAuthorizedPatient(Long patientId, Long registrationId, DoctorAccount doctorAccount, boolean adminAccess) {
        if (registrationId != null) {
            Registration registration = registrationRepository.findById(registrationId)
                    .orElseThrow(() -> new BusinessException(404, "挂号记录不存在"));
            if (patientId != null && !registration.getPatient().getId().equals(patientId)) {
                throw new BusinessException(400, "patientId 与 registrationId 不匹配");
            }
            if (!adminAccess) {
                Doctor linkedDoctor = doctorAccount == null ? null : doctorAccount.getLinkedDoctor();
                if (linkedDoctor == null || !registration.getDoctor().getId().equals(linkedDoctor.getId())) {
                    throw new BusinessException(403, "不能访问非本人接诊患者上下文");
                }
            }
            return registration.getPatient();
        }
        if (patientId == null) {
            throw new BusinessException(400, "patientId 或 registrationId 至少传一个");
        }
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        if (!adminAccess) {
            Doctor linkedDoctor = doctorAccount == null ? null : doctorAccount.getLinkedDoctor();
            if (linkedDoctor == null) {
                throw new BusinessException(403, "医生账号未绑定门诊医生，不能访问患者上下文");
            }
            boolean hasRegistration = registrationRepository.findByDoctorIdAndVisitDateOrderByQueueNoAsc(
                            linkedDoctor.getId(), java.time.LocalDate.now()).stream()
                    .anyMatch(registration -> registration.getPatient().getId().equals(patient.getId()));
            if (!hasRegistration) {
                throw new BusinessException(403, "不能访问非本人今日接诊患者上下文");
            }
        }
        return patient;
    }

    @Tool(description = "Query authorized patient clinical context summary")
    public AiToolResult queryClinicalSummary(Patient patient) {
        String arguments = "patientId=" + patient.getId();
        String triage = triageResultRepository.findTopByPatientIdAndStatusOrderByCreatedAtDesc(patient.getId(), "CONFIRMED")
                .map(result -> "最近分诊：" + value(result.getRecommendedDepartment() == null ? null : result.getRecommendedDepartment().getName())
                        + "，风险：" + value(result.getRiskLevel())
                        + "，依据：" + value(result.getReason()))
                .orElse("最近分诊：暂无");
        String records = medicalRecordRepository.findByPatientIdOrderByVisitTimeDesc(patient.getId()).stream()
                .limit(2)
                .map(record -> value(record.getDiagnosis()) + "/" + value(record.getChiefComplaint()))
                .collect(Collectors.joining("；"));
        String prescriptions = prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patient.getId()).stream()
                .limit(2)
                .map(prescription -> value(prescription.getPrescriptionNo()) + "/" + value(prescription.getDiagnosis())
                        + "/" + value(prescription.getStatus()))
                .collect(Collectors.joining("；"));
        String examResults = examResultRepository.findByPatientIdOrderByExamTimeDesc(patient.getId()).stream()
                .limit(2)
                .map(result -> value(result.getExamItem()) + "/" + value(result.getSummary())
                        + "/" + value(result.getAbnormalFlags()))
                .collect(Collectors.joining("；"));
        String labResults = labResultRepository.findByPatientIdOrderByCreatedAtDesc(patient.getId()).stream()
                .limit(2)
                .map(result -> value(result.getLabItemName()) + "/" + value(result.getResultSummary())
                        + "/" + value(result.getAbnormalFlags()))
                .collect(Collectors.joining("；"));
        String summary = "患者：" + patient.getName()
                + "，年龄：" + value(patient.getAge())
                + "，性别：" + value(patient.getGender())
                + "，过敏史：" + value(patient.getAllergyHistory())
                + "，既往史：" + value(patient.getPastHistory())
                + "，当前用药：" + value(patient.getCurrentMedication())
                + "。" + triage
                + "。最近病历：" + emptyAsNone(records)
                + "。最近处方：" + emptyAsNone(prescriptions)
                + "。最近检查：" + emptyAsNone(examResults)
                + "。最近检验：" + emptyAsNone(labResults);
        return AiToolResult.success("patient_clinical_context_query", arguments, summary);
    }

    private String emptyAsNone(String value) {
        return value == null || value.isBlank() ? "暂无" : value;
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
