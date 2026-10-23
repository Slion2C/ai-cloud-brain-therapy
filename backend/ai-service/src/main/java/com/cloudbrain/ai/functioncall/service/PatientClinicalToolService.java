package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.AiToolResult;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.util.stream.Collectors;

@Service
public class PatientClinicalToolService {

    private final AuthInternalClient authInternalClient;
    private final RegistrationInternalClient registrationInternalClient;
    private final OutpatientInternalClient outpatientInternalClient;
    private final PrescriptionInternalClient prescriptionInternalClient;
    private final InspectionInternalClient inspectionInternalClient;

    public PatientClinicalToolService(AuthInternalClient authInternalClient,
                                      RegistrationInternalClient registrationInternalClient,
                                      OutpatientInternalClient outpatientInternalClient,
                                      PrescriptionInternalClient prescriptionInternalClient,
                                      InspectionInternalClient inspectionInternalClient) {
        this.authInternalClient = authInternalClient;
        this.registrationInternalClient = registrationInternalClient;
        this.outpatientInternalClient = outpatientInternalClient;
        this.prescriptionInternalClient = prescriptionInternalClient;
        this.inspectionInternalClient = inspectionInternalClient;
    }

    public AuthInternalClient.PatientSummary requireAuthorizedPatient(Long patientId,
                                                                      Long registrationId,
                                                                      DoctorAccount doctorAccount,
                                                                      boolean adminAccess) {
        Long resolvedPatientId = patientId;
        if (registrationId != null) {
            RegistrationInternalClient.RegistrationSummary registration = registrationInternalClient.registration(registrationId);
            if (registration == null) {
                throw new BusinessException(404, "挂号记录不存在");
            }
            if (patientId != null && !patientId.equals(registration.patientId())) {
                throw new BusinessException(400, "patientId 与 registrationId 不匹配");
            }
            resolvedPatientId = registration.patientId();
            if (!adminAccess) {
                requireDoctorAccessByRegistration(registrationId, doctorAccount);
            }
        }
        if (resolvedPatientId == null) {
            throw new BusinessException(400, "patientId 或 registrationId 至少传一个");
        }
        if (!adminAccess && registrationId == null) {
            requireDoctorAccessByPatient(resolvedPatientId, doctorAccount);
        }
        AuthInternalClient.PatientSummary patient = authInternalClient.patient(resolvedPatientId);
        if (patient == null || !Boolean.TRUE.equals(patient.enabled())) {
            throw new BusinessException(404, "患者不存在或不可用");
        }
        return patient;
    }

    @Tool(description = "Query authorized patient clinical context summary")
    public AiToolResult queryClinicalSummary(AuthInternalClient.PatientSummary patient) {
        String arguments = "patientId=" + patient.patientId();
        String records = outpatientInternalClient.recentMedicalRecords(patient.patientId(), 2).stream()
                .map(record -> value(record.diagnosis()) + "/" + value(record.chiefComplaint()))
                .collect(Collectors.joining("；"));
        String prescriptions = prescriptionInternalClient.recentPrescriptions(patient.patientId(), 2).stream()
                .map(prescription -> value(prescription.prescriptionNo()) + "/" + value(prescription.diagnosis())
                        + "/" + value(prescription.status()))
                .collect(Collectors.joining("；"));
        String clinicalResults = inspectionInternalClient.recentClinicalResults(patient.patientId(), 4).stream()
                .map(result -> value(result.resultType()) + "/" + value(result.itemName()) + "/"
                        + value(result.summary()) + "/" + value(result.abnormalFlags()))
                .collect(Collectors.joining("；"));
        // The model only needs clinical context; a patient's name is never useful
        // for a tool answer and must not be sent to the external provider.
        String summary = "患者基本信息："
                + "年龄：" + value(patient.age())
                + "，性别：" + value(patient.gender())
                + "，过敏史：" + value(patient.allergyHistory())
                + "，既往史：" + value(patient.pastHistory())
                + "，当前用药：" + value(patient.currentMedication())
                + "。最近病历：" + emptyAsNone(records)
                + "。最近处方：" + emptyAsNone(prescriptions)
                + "。最近检查/检验：" + emptyAsNone(clinicalResults);
        return AiToolResult.success("patient_clinical_context_query", arguments, summary);
    }

    private void requireDoctorAccessByRegistration(Long registrationId, DoctorAccount doctorAccount) {
        if (doctorAccount == null || doctorAccount.getId() == null) {
            throw new BusinessException(403, "缺少医生身份");
        }
        var access = registrationInternalClient.doctorAccess(registrationId, doctorAccount.getId());
        if (access == null || !access.allowed()) {
            throw new BusinessException(403, access == null ? "不能访问该挂号上下文" : access.reason());
        }
    }

    private void requireDoctorAccessByPatient(Long patientId, DoctorAccount doctorAccount) {
        if (doctorAccount == null || doctorAccount.getId() == null) {
            throw new BusinessException(403, "缺少医生身份");
        }
        var access = registrationInternalClient.doctorPatientAccess(patientId, doctorAccount.getId());
        if (access == null || !access.allowed()) {
            throw new BusinessException(403, access == null ? "不能访问该患者上下文" : access.reason());
        }
    }

    private String emptyAsNone(String value) {
        return value == null || value.isBlank() ? "暂无" : value;
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
