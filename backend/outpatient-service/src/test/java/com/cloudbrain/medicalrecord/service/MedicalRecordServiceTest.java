package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.consultation.domain.ConsultationRecord;
import com.cloudbrain.consultation.repository.ConsultationRecordRepository;
import com.cloudbrain.consultation.service.ConsultationService;
import com.cloudbrain.medicalrecord.dto.MedicalRecordSaveRequest;
import com.cloudbrain.medicalrecord.repository.MedicalRecordRepository;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.CurrentPatientContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MedicalRecordServiceTest {

    @Mock
    private MedicalRecordRepository repository;
    @Mock
    private ConsultationRecordRepository consultationRecordRepository;
    @Mock
    private ConsultationService consultationService;
    @Mock
    private MedicalRecordAiService aiService;

    private MedicalRecordService service;

    @BeforeEach
    void setUp() {
        service = new MedicalRecordService(repository, consultationRecordRepository, consultationService, aiService);
    }

    @Test
    void listByPatientReturnsRecords() {
        var patient = new CurrentPatientContext(1L, "张三", "张三", 30, "男", "13800138000", null, null, null);
        var record = mock(com.cloudbrain.medicalrecord.domain.MedicalRecord.class);
        when(repository.findByPatientIdOrderByVisitTimeDesc(1L)).thenReturn(List.of(record));

        assertThat(service.list(patient)).hasSize(1);
    }

    @Test
    void listByPatientReturnsEmpty() {
        var patient = new CurrentPatientContext(999L, "无名", "无名", 20, "女", null, null, null, null);
        when(repository.findByPatientIdOrderByVisitTimeDesc(999L)).thenReturn(List.of());

        assertThat(service.list(patient)).isEmpty();
    }

    @Test
    void detailNonExistingThrows404() {
        var patient = new CurrentPatientContext(1L, "张三", "张三", 30, "男", null, null, null, null);
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.detail(patient, 999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("病历记录不存在");
    }

    @Test
    void saveWithNullConsultationIdThrows() {
        var doctor = new CurrentDoctorContext(1L, "张医生", "张医生", "doctor", "门诊医生", "内科", "主治医师", 1L);
        var request = new MedicalRecordSaveRequest(null, "主诉", "现病史", "既往史", "体格检查", "诊断", "治疗建议", true);

        assertThatThrownBy(() -> service.save(doctor, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("问诊记录 ID 不能为空");
    }

    @Test
    void saveWithBlankChiefComplaintThrows() {
        var request = new MedicalRecordSaveRequest(1L, "  ", "现病史", null, null, "诊断", null, true);
        var doctor = new CurrentDoctorContext(1L, "张医生", "张医生", "doctor", "门诊医生", "内科", "主治医师", 1L);
        var consultation = mock(ConsultationRecord.class);
        var registration = mock(com.cloudbrain.registration.domain.Registration.class);
        var patient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(consultationRecordRepository.findById(1L)).thenReturn(Optional.of(consultation));
        when(consultation.getRegistration()).thenReturn(registration);
        when(consultation.getPatient()).thenReturn(patient);
        when(registration.getId()).thenReturn(1L);
        when(patient.getId()).thenReturn(1L);
        doNothing().when(consultationService).requireOutpatientDoctor(any());
        when(consultationService.validateRegistration(any(), any(), any())).thenReturn(null);

        assertThatThrownBy(() -> service.save(doctor, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("主诉不能为空");
    }

    @Test
    void saveWithBlankDiagnosisThrows() {
        var request = new MedicalRecordSaveRequest(1L, "主诉", "现病史", null, null, "  ", null, true);
        var doctor = new CurrentDoctorContext(1L, "张医生", "张医生", "doctor", "门诊医生", "内科", "主治医师", 1L);
        var consultation = mock(ConsultationRecord.class);
        var registration = mock(com.cloudbrain.registration.domain.Registration.class);
        var patient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(consultationRecordRepository.findById(1L)).thenReturn(Optional.of(consultation));
        when(consultation.getRegistration()).thenReturn(registration);
        when(consultation.getPatient()).thenReturn(patient);
        when(registration.getId()).thenReturn(1L);
        when(patient.getId()).thenReturn(1L);
        doNothing().when(consultationService).requireOutpatientDoctor(any());
        when(consultationService.validateRegistration(any(), any(), any())).thenReturn(null);

        assertThatThrownBy(() -> service.save(doctor, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("诊断不能为空");
    }

    @Test
    void doctorDetailNonExistingThrows404() {
        var doctor = new CurrentDoctorContext(1L, "张医生", "张医生", "doctor", "门诊医生", "内科", "主治医师", 1L);
        doNothing().when(consultationService).requireOutpatientDoctor(any());
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.doctorDetail(doctor, 999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("病历记录不存在");
    }
}
