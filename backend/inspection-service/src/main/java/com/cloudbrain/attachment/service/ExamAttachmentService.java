package com.cloudbrain.attachment.service;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.dto.AttachmentConfirmRequest;
import com.cloudbrain.attachment.dto.AttachmentPresignRequest;
import com.cloudbrain.attachment.dto.AttachmentPresignResponse;
import com.cloudbrain.attachment.dto.AttachmentResponse;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.StorageProperties;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ExamAttachmentService {

    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private final ExamAttachmentRepository repository;
    private final ExamOrderRepository examOrderRepository;
    private final AttachmentStorageService storageService;
    private final StorageProperties properties;

    public ExamAttachmentService(ExamAttachmentRepository repository,
                                 ExamOrderRepository examOrderRepository,
                                 AttachmentStorageService storageService,
                                 StorageProperties properties) {
        this.repository = repository;
        this.examOrderRepository = examOrderRepository;
        this.storageService = storageService;
        this.properties = properties;
    }

    @Transactional
    public AttachmentPresignResponse presignUpload(DoctorAccount doctor, AttachmentPresignRequest request) {
        if (request == null || request.orderId() == null) {
            throw new BusinessException("orderId 不能为空");
        }
        if (isBlank(request.originalName())) {
            throw new BusinessException("文件名不能为空");
        }
        if (isBlank(request.mimeType())) {
            throw new BusinessException("mimeType 不能为空");
        }
        StorageProperties.Minio cfg = properties.getMinio();
        if (!cfg.getAllowedMimeTypes().contains(request.mimeType())) {
            throw new BusinessException("不支持的文件类型: " + request.mimeType());
        }
        if (request.sizeBytes() == null || request.sizeBytes() <= 0) {
            throw new BusinessException("sizeBytes 不合法");
        }
        if (request.sizeBytes() > cfg.getMaxFileSizeBytes()) {
            throw new BusinessException("文件超过大小限制 " + (cfg.getMaxFileSizeBytes() / 1024 / 1024) + " MB");
        }
        ExamOrder order = examOrderRepository.lock(request.orderId())
                .orElseThrow(() -> new BusinessException(404, "检查申请不存在"));

        String fileType = isBlank(request.fileType()) ? resolveFileTypeFromMime(request.mimeType()) : request.fileType();
        String objectKey = generateObjectKey(order.getId(), request.originalName());
        ExamAttachment attachment = new ExamAttachment(
                order.getId(),
                order.getPatient().getId(),
                doctor.getId(),
                fileType,
                cfg.getExamBucket(),
                objectKey,
                sanitizeName(request.originalName()),
                request.mimeType(),
                request.sizeBytes(),
                request.description()
        );
        ExamAttachment saved = repository.save(attachment);
        String uploadUrl = storageService.presignedUploadUrl(cfg.getExamBucket(), objectKey, request.mimeType());
        return new AttachmentPresignResponse(
                saved.getId(),
                uploadUrl,
                objectKey,
                cfg.getExamBucket(),
                cfg.getPresignedUploadExpiryMinutes(),
                request.mimeType()
        );
    }

    @Transactional
    public AttachmentResponse confirmUpload(DoctorAccount doctor, AttachmentConfirmRequest request) {
        if (request == null || request.attachmentId() == null) {
            throw new BusinessException("attachmentId 不能为空");
        }
        ExamAttachment attachment = repository.findById(request.attachmentId())
                .orElseThrow(() -> new BusinessException(404, "附件不存在"));
        requireMutableOrder(attachment.getOrderId());
        if (attachment.isDeleted()) {
            throw new BusinessException("附件已删除");
        }
        if (attachment.isReady()) {
            return AttachmentResponse.of(attachment, storageService.presignedDownloadUrl(attachment.getBucketName(), attachment.getObjectKey()));
        }
        long actualSize = storageService.statObjectSize(attachment.getBucketName(), attachment.getObjectKey())
                .orElseThrow(() -> new BusinessException("文件尚未上传或已丢失"));
        if(actualSize<=0 || actualSize>50L*1024*1024) throw new BusinessException("附件必须为1字节至50MB");
        String sealed=storageService.sealObject(attachment.getBucketName(),attachment.getObjectKey());
        long sealedSize=storageService.statObjectSize(attachment.getBucketName(),sealed).orElseThrow();
        if(sealedSize<=0 || sealedSize>50L*1024*1024) throw new BusinessException("附件超过50MB");
        attachment.seal(sealed);
        attachment.markReady(sealedSize);
        return AttachmentResponse.of(attachment, storageService.presignedDownloadUrl(attachment.getBucketName(), attachment.getObjectKey()));
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> listByOrder(Long orderId) {
        if (orderId == null) {
            throw new BusinessException("orderId 不能为空");
        }
        return repository.findByOrderIdAndStatusOrderByCreatedAtDesc(orderId, ExamAttachment.STATUS_READY).stream()
                .map(a -> AttachmentResponse.of(a, storageService.presignedDownloadUrl(a.getBucketName(), a.getObjectKey())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> listByPatient(Long patientId) {
        if (patientId == null) {
            throw new BusinessException("patientId 不能为空");
        }
        return repository.findByPatientIdAndStatusOrderByCreatedAtDesc(patientId, ExamAttachment.STATUS_READY).stream()
                .map(a -> AttachmentResponse.of(a, storageService.presignedDownloadUrl(a.getBucketName(), a.getObjectKey())))
                .toList();
    }

    @Transactional
    public void delete(DoctorAccount doctor, Long attachmentId) {
        ExamAttachment attachment = repository.findById(attachmentId)
                .orElseThrow(() -> new BusinessException(404, "附件不存在"));
        requireMutableOrder(attachment.getOrderId());
        if (attachment.isDeleted()) {
            return;
        }
        attachment.markDeleted();
        storageService.deleteObject(attachment.getBucketName(), attachment.getObjectKey());
    }

    private void requireMutableOrder(Long id) {
        ExamOrder o=examOrderRepository.lock(id).orElseThrow(() -> new BusinessException("订单不存在"));
        if(ExamOrder.STATUS_COMPLETED.equals(o.getStatus()) || ExamOrder.STATUS_CANCELLED.equals(o.getStatus()))
            throw new BusinessException("已完成或取消的检查不能修改附件");
    }

    private String generateObjectKey(Long orderId, String originalName) {
        String datePath = LocalDate.now().format(DATE_PATH);
        String ext = extractExtension(originalName);
        return String.format("orders/%d/%s/%s%s", orderId, datePath, UUID.randomUUID(), ext);
    }

    private String extractExtension(String name) {
        int idx = name == null ? -1 : name.lastIndexOf('.');
        if (idx < 0 || idx >= name.length() - 1) {
            return "";
        }
        String ext = name.substring(idx).toLowerCase(Locale.ROOT);
        return ext.length() > 10 ? "" : ext;
    }

    private String sanitizeName(String name) {
        if (name == null) {
            return "";
        }
        String cleaned = name.replaceAll("[\\r\\n\\t]", "").trim();
        return cleaned.length() > 250 ? cleaned.substring(0, 250) : cleaned;
    }

    private String resolveFileTypeFromMime(String mime) {
        if (mime == null) {
            return ExamAttachment.FILE_TYPE_OTHER;
        }
        if (mime.startsWith("image/")) {
            return ExamAttachment.FILE_TYPE_IMAGE;
        }
        if ("application/pdf".equals(mime)) {
            return ExamAttachment.FILE_TYPE_PDF;
        }
        return ExamAttachment.FILE_TYPE_OTHER;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
