package com.cloudbrain.examorder.dto;

import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.domain.ExamItem;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.domain.LabItem;
import com.cloudbrain.laborder.dto.LabDoctorOrderDetailResponse;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DoctorOrderPhoneMaskingTest {

    @Test
    void examDoctorOrderResponseMasksPatientPhone() {
        Patient patient = mock(Patient.class);
        when(patient.getId()).thenReturn(7L);
        when(patient.getName()).thenReturn("测试患者");
        when(patient.getPhone()).thenReturn("13800138000");
        Registration registration = mock(Registration.class);
        when(registration.getId()).thenReturn(11L);
        ExamItem item = mock(ExamItem.class);
        when(item.getId()).thenReturn(3L);
        when(item.getName()).thenReturn("胸部 CT");
        Doctor doctor = mock(Doctor.class);
        when(doctor.getId()).thenReturn(5L);
        when(doctor.getName()).thenReturn("开单医生");
        Department department = mock(Department.class);
        when(department.getName()).thenReturn("影像科");
        ExamOrder order = mock(ExamOrder.class);
        when(order.getId()).thenReturn(1L);
        when(order.getStatus()).thenReturn("COMPLETED");
        when(order.getPatient()).thenReturn(patient);
        when(order.getRegistration()).thenReturn(registration);
        when(order.getExamItem()).thenReturn(item);
        when(order.getDoctor()).thenReturn(doctor);
        when(order.getDepartment()).thenReturn(department);
        when(order.getCreatedAt()).thenReturn(LocalDateTime.now());

        ExamDoctorOrderDetailResponse response = ExamDoctorOrderDetailResponse.of(order);
        assertThat(response.phone()).isEqualTo("138****8000");
    }

    @Test
    void labDoctorOrderResponseMasksPatientPhone() {
        Patient patient = mock(Patient.class);
        when(patient.getId()).thenReturn(8L);
        when(patient.getName()).thenReturn("测试患者");
        when(patient.getPhone()).thenReturn("13900139000");
        Registration registration = mock(Registration.class);
        when(registration.getId()).thenReturn(12L);
        LabItem item = mock(LabItem.class);
        when(item.getId()).thenReturn(4L);
        when(item.getName()).thenReturn("血常规");
        Doctor doctor = mock(Doctor.class);
        when(doctor.getId()).thenReturn(6L);
        when(doctor.getName()).thenReturn("开单医生");
        Department department = mock(Department.class);
        when(department.getName()).thenReturn("检验科");
        LabOrder order = mock(LabOrder.class);
        when(order.getId()).thenReturn(2L);
        when(order.getStatus()).thenReturn("COMPLETED");
        when(order.getPatient()).thenReturn(patient);
        when(order.getRegistration()).thenReturn(registration);
        when(order.getLabItem()).thenReturn(item);
        when(order.getDoctor()).thenReturn(doctor);
        when(order.getDepartment()).thenReturn(department);
        when(order.getCreatedAt()).thenReturn(LocalDateTime.now());

        LabDoctorOrderDetailResponse response = LabDoctorOrderDetailResponse.of(order);
        assertThat(response.phone()).isEqualTo("139****9000");
    }
}
