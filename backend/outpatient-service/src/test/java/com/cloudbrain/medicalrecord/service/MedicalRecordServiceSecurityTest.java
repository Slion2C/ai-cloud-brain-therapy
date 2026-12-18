package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.consultation.repository.ConsultationRecordRepository;
import com.cloudbrain.consultation.service.ConsultationService;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.medicalrecord.domain.MedicalRecord;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.CurrentPatientContext;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MedicalRecordServiceSecurityTest {

    private MedicalRecordRepository records;
    private ConsultationService consultations;
    private MedicalRecordService service;

    @BeforeEach
    void setUp() {
        records = mock(MedicalRecordRepository.class);
        consultations = mock(ConsultationService.class);
        service = new MedicalRecordService(records,
                mock(ConsultationRecordRepository.class),
                consultations,
                mock(MedicalRecordAiService.class),
                mock(RegistrationRepository.class),
                mock(DiagnosisCodeSearch.class));
    }

    @Test
    void patientCannotReadAnotherPatientsMedicalRecord() {
        Patient otherPatient = mock(Patient.class);
        when(otherPatient.getId()).thenReturn(2L);
        MedicalRecord record = mock(MedicalRecord.class);
        when(record.getPatient()).thenReturn(otherPatient);
        when(records.findById(100L)).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service.detail(patientContext(1L), 100L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
    }

    @Test
    void patientCanReadOwnMedicalRecord() {
        Patient ownPatient = mock(Patient.class);
        when(ownPatient.getId()).thenReturn(1L);
        MedicalRecord record = mock(MedicalRecord.class);
        when(record.getPatient()).thenReturn(ownPatient);
        when(records.findById(100L)).thenReturn(Optional.of(record));

        assertThat(service.detail(patientContext(1L), 100L)).isNotNull();
    }

    @Test
    void doctorCannotReadAnotherDoctorsMedicalRecord() {
        Doctor otherDoctor = mock(Doctor.class);
        when(otherDoctor.getId()).thenReturn(99L);
        MedicalRecord record = mock(MedicalRecord.class);
        when(record.getDoctor()).thenReturn(otherDoctor);
        when(records.findById(100L)).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service.doctorDetail(doctorContext(88L), 100L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
    }

    @Test
    void doctorCannotReadRecordWithoutOwnership() {
        MedicalRecord record = mock(MedicalRecord.class);
        when(record.getDoctor()).thenReturn(null);
        when(records.findById(100L)).thenReturn(Optional.of(record));

        assertThatThrownBy(() -> service.doctorDetail(doctorContext(88L), 100L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
    }

    @Test
    void missingRecordReturns404() {
        when(records.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(patientContext(1L), 999L))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(404));
    }

    private static CurrentPatientContext patientContext(Long id) {
        return new CurrentPatientContext(id, "patient" + id, "患者" + id, 30, "男",
                "138****0000", "无", "无", "无");
    }

    private static CurrentDoctorContext doctorContext(Long linkedDoctorId) {
        return new CurrentDoctorContext(7L, "doctor001", "医生", "doctor", "门诊医生",
                "内科", "主治医师", linkedDoctorId);
    }
}
