package com.cloudbrain.patient.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.examresult.dto.ExamResultResponse;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.medicalrecord.dto.MedicalRecordResponse;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.domain.PatientHealthTrend;
import com.cloudbrain.patient.dto.HealthTrendResponse;
import com.cloudbrain.patient.dto.HomeSummaryResponse;
import com.cloudbrain.patient.dto.PatientInfoResponse;
import com.cloudbrain.patient.dto.PatientInfoUpdateRequest;
import com.cloudbrain.patient.repository.PatientHealthTrendRepository;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
public class PatientProfileService {

    private final PatientHealthTrendRepository healthTrendRepository;
    private final PatientRepository patientRepository;
    private final RegistrationRepository registrationRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final ExamResultRepository examResultRepository;

    public PatientProfileService(PatientHealthTrendRepository healthTrendRepository,
                                 PatientRepository patientRepository,
                                 RegistrationRepository registrationRepository,
                                 MedicalRecordRepository medicalRecordRepository,
                                 PrescriptionRepository prescriptionRepository,
                                 ExamResultRepository examResultRepository) {
        this.healthTrendRepository = healthTrendRepository;
        this.patientRepository = patientRepository;
        this.registrationRepository = registrationRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.examResultRepository = examResultRepository;
    }

    public PatientInfoResponse getInfo(Patient patient) {
        return PatientInfoResponse.from(patient);
    }

    @Transactional
    public PatientInfoResponse updateInfo(Patient patient, PatientInfoUpdateRequest request) {
        String gender = normalizeGender(request.gender());
        patient.updateProfile(
                request.name(),
                request.age(),
                gender,
                request.phone(),
                request.allergyHistory(),
                request.pastHistory(),
                request.currentMedication()
        );
        return PatientInfoResponse.from(patientRepository.save(patient));
    }

    @Transactional(readOnly = true)
    public HomeSummaryResponse getHomeSummary(Patient patient) {
        List<HealthTrendResponse> trends = getHealthTrend(patient);
        HomeSummaryResponse.HealthTrendSummary trendSummary = trends.isEmpty()
                ? new HomeSummaryResponse.HealthTrendSummary(null, "暂无健康趋势数据")
                : new HomeSummaryResponse.HealthTrendSummary(
                trends.get(trends.size() - 1).recordDate(),
                trends.get(trends.size() - 1).summary()
        );
        int pendingRegistrationCount = (int) registrationRepository.countByPatientIdAndStatusIn(
                patient.getId(), Set.of("PENDING", "IN_PROGRESS")
        );
        List<HomeSummaryResponse.RecentMedicalRecord> recentMedicalRecords = medicalRecordRepository
                .findTop2ByPatientIdOrderByVisitTimeDesc(patient.getId()).stream()
                .map(MedicalRecordResponse::of)
                .map(record -> new HomeSummaryResponse.RecentMedicalRecord(
                        record.recordId(),
                        record.chiefComplaint(),
                        record.diagnosis(),
                        record.departmentName(),
                        record.doctorName(),
                        record.visitTime(),
                        record.aiGenerated(),
                        record.doctorConfirmed()
                ))
                .toList();
        List<HomeSummaryResponse.RecentPrescription> recentPrescriptions = prescriptionRepository
                .findTop2ByPatientIdOrderByCreatedAtDesc(patient.getId()).stream()
                .map(PrescriptionResponse::of)
                .map(prescription -> new HomeSummaryResponse.RecentPrescription(
                        prescription.prescriptionId(),
                        prescription.prescriptionNo(),
                        prescription.diagnosis(),
                        prescription.reviewRiskLevel(),
                        prescription.statusLabel(),
                        prescription.createdAt()
                ))
                .toList();
        List<HomeSummaryResponse.RecentCheckResult> recentCheckResults = examResultRepository
                .findTop2ByPatientIdOrderByExamTimeDesc(patient.getId()).stream()
                .map(ExamResultResponse::of)
                .map(result -> new HomeSummaryResponse.RecentCheckResult(
                        result.examId(),
                        result.examItem(),
                        result.examType(),
                        result.summary(),
                        result.abnormalFlags(),
                        result.examTime(),
                        result.sourceLabel()
                ))
                .toList();
        return new HomeSummaryResponse(
                new HomeSummaryResponse.HomePatient(patient.getId(), patient.getName(), maskPhone(patient.getPhone())),
                pendingRegistrationCount,
                recentMedicalRecords,
                recentPrescriptions,
                recentCheckResults,
                trendSummary,
                List.of("AI分诊", "在线挂号", "我的病历", "我的处方", "检查结果", "健康建议")
        );
    }

    public List<HealthTrendResponse> getHealthTrend(Patient patient) {
        return healthTrendRepository.findTop7ByPatientIdOrderByRecordDateDesc(patient.getId())
                .stream()
                .sorted(Comparator.comparing(PatientHealthTrend::getRecordDate))
                .map(HealthTrendResponse::from)
                .toList();
    }

    private String normalizeGender(String gender) {
        if (gender == null || gender.isBlank()) {
            return "未知";
        }
        if (!List.of("男", "女", "未知").contains(gender)) {
            throw new BusinessException("性别只能是男、女或未知");
        }
        return gender;
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
