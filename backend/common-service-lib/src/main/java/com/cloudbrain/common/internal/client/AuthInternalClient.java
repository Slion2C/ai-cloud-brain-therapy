package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;

import java.util.List;

public class AuthInternalClient extends AbstractInternalClient {

    public AuthInternalClient(InternalRestClientFactory restClientFactory,
                              InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("auth-service"));
    }

    public PatientSummary patient(Long patientId) {
        return get("/internal/auth/patients/" + patientId, new ParameterizedTypeReference<Result<PatientSummary>>() {});
    }

    public DoctorAccountSummary doctorAccount(Long doctorAccountId) {
        return get("/internal/auth/doctor-accounts/" + doctorAccountId,
                new ParameterizedTypeReference<Result<DoctorAccountSummary>>() {});
    }

    public AdminAccountSummary adminAccount(Long adminAccountId) {
        return get("/internal/auth/admin-accounts/" + adminAccountId,
                new ParameterizedTypeReference<Result<AdminAccountSummary>>() {});
    }

    public List<PatientSummary> adminPatients() {
        return get("/internal/admin/patients", new ParameterizedTypeReference<Result<List<PatientSummary>>>() {});
    }

    public PatientSummary adminSavePatient(PatientSaveRequest request) {
        return post("/internal/admin/patients/save", request,
                new ParameterizedTypeReference<Result<PatientSummary>>() {});
    }

    public PatientSummary adminUpdatePatientStatus(PatientStatusRequest request) {
        return post("/internal/admin/patients/status", request,
                new ParameterizedTypeReference<Result<PatientSummary>>() {});
    }

    public List<DoctorAccountSummary> adminDoctorAccounts() {
        return get("/internal/admin/doctor-accounts",
                new ParameterizedTypeReference<Result<List<DoctorAccountSummary>>>() {});
    }

    public DoctorAccountSummary adminSaveDoctorAccount(DoctorAccountSaveRequest request) {
        return post("/internal/admin/doctor-accounts/save", request,
                new ParameterizedTypeReference<Result<DoctorAccountSummary>>() {});
    }

    public DoctorAccountSummary adminUpdateDoctorAccountStatus(DoctorAccountStatusRequest request) {
        return post("/internal/admin/doctor-accounts/status", request,
                new ParameterizedTypeReference<Result<DoctorAccountSummary>>() {});
    }

    public List<AdminAccountSummary> adminAccounts() {
        return get("/internal/admin/admin-accounts",
                new ParameterizedTypeReference<Result<List<AdminAccountSummary>>>() {});
    }

    public record PatientSummary(Long patientId, String username, String name, Integer age, String gender,
                                 String phone, String allergyHistory, String pastHistory, String currentMedication,
                                 Boolean enabled) {
    }

    public record DoctorAccountSummary(Long doctorAccountId, String username, String name, String roleId,
                                       String roleName, String departmentName, String title, Long linkedDoctorId,
                                       Boolean enabled) {
    }

    public record AdminAccountSummary(Long adminAccountId, String username, String name, String roleId,
                                      String roleName, Boolean enabled) {
    }

    public record PatientSaveRequest(Long patientId, String username, String password, String name, String phone,
                                     Integer age, String gender, String allergyHistory, String pastHistory,
                                     String currentMedication) {
    }

    public record PatientStatusRequest(Long patientId, Boolean enabled) {
    }

    public record DoctorAccountSaveRequest(Long doctorAccountId, String username, String password, String name,
                                           String roleId, String roleName, String departmentName, String title,
                                           Long linkedDoctorId) {
    }

    public record DoctorAccountStatusRequest(Long doctorAccountId, Boolean enabled) {
    }
}
