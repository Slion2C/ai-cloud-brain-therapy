package com.cloudbrain.attachment.service;

import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.StorageProperties;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.patient.domain.Patient;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ExamAttachmentServiceTest {

    private final ExamAttachmentRepository attachments = mock(ExamAttachmentRepository.class);
    private final ExamOrderRepository orders = mock(ExamOrderRepository.class);
    private final AttachmentStorageService storage = mock(AttachmentStorageService.class);
    private final AttachmentAccessAuditStore audit = mock(AttachmentAccessAuditStore.class);
    private final ExamAttachmentService service = new ExamAttachmentService(
            attachments, orders, storage, new StorageProperties(), audit);

    @Test
    void sharedExamDoctorCanReadAttachmentsForAnotherOutpatientDoctorOrder() {
        DoctorAccount examDoctor = mock(DoctorAccount.class);
        ExamOrder order = orderOwnedBy(8L);
        Patient patient = mock(Patient.class);
        when(patient.getId()).thenReturn(3L);
        when(order.getPatient()).thenReturn(patient);
        when(orders.findWithDetailById(6L)).thenReturn(Optional.of(order));
        when(attachments.findByOrderIdAndStatusOrderByCreatedAtDesc(6L, "READY")).thenReturn(List.of());
        when(examDoctor.getEnabled()).thenReturn(true);
        when(examDoctor.getRoleId()).thenReturn("exam");

        assertThat(service.listByOrder(examDoctor, 6L)).isEmpty();
        verify(audit).record(0L, "READ", 6L, 3L, "doctor");
    }

    @Test
    void outpatientDoctorCannotReadAnotherDoctorsOrder() {
        DoctorAccount outpatientDoctor = mock(DoctorAccount.class);
        Doctor linkedDoctor = mock(Doctor.class);
        ExamOrder order = orderOwnedBy(8L);
        when(outpatientDoctor.getEnabled()).thenReturn(true);
        when(outpatientDoctor.getRoleId()).thenReturn("doctor");
        when(outpatientDoctor.getLinkedDoctor()).thenReturn(linkedDoctor);
        when(linkedDoctor.getId()).thenReturn(5L);
        when(orders.findWithDetailById(6L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.listByOrder(outpatientDoctor, 6L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无权访问该检查订单");
        verifyNoInteractions(attachments, audit);
    }

    private ExamOrder orderOwnedBy(Long doctorId) {
        ExamOrder order = mock(ExamOrder.class);
        Doctor owner = mock(Doctor.class);
        when(owner.getId()).thenReturn(doctorId);
        when(order.getDoctor()).thenReturn(owner);
        return order;
    }
}
