package com.cloudbrain.attachment.repository;

import com.cloudbrain.attachment.domain.ExamAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExamAttachmentRepository extends JpaRepository<ExamAttachment, Long> {

    List<ExamAttachment> findByOrderIdAndStatusOrderByCreatedAtDesc(Long orderId, String status);

    List<ExamAttachment> findByPatientIdAndStatusOrderByCreatedAtDesc(Long patientId, String status);
}
