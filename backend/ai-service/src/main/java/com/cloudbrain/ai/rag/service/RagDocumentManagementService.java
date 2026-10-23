package com.cloudbrain.ai.rag.service;

import com.cloudbrain.ai.rag.domain.RagChunk;
import com.cloudbrain.ai.rag.domain.RagDocument;
import com.cloudbrain.ai.rag.repository.RagChunkRepository;
import com.cloudbrain.ai.rag.repository.RagDocumentRepository;
import com.cloudbrain.common.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class RagDocumentManagementService {

    private final RagDocumentRepository documentRepository;
    private final RagChunkRepository chunkRepository;
    private final RagTextExtractor textExtractor;
    private final RagChunkSplitter chunkSplitter;
    private final RagDocumentVectorSyncService vectorSyncService;

    public RagDocumentManagementService(RagDocumentRepository documentRepository,
                                        RagChunkRepository chunkRepository,
                                        RagTextExtractor textExtractor,
                                        RagChunkSplitter chunkSplitter,
                                        RagDocumentVectorSyncService vectorSyncService) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.textExtractor = textExtractor;
        this.chunkSplitter = chunkSplitter;
        this.vectorSyncService = vectorSyncService;
    }

    public List<RagDocumentResponse> listDocuments() {
        return documentRepository.findAllByOrderByCreatedAtDescIdDesc()
                .stream()
                .map(RagDocumentResponse::from)
                .toList();
    }

    public RagDocumentResponse getDocument(Long documentId) {
        return RagDocumentResponse.from(requireDocument(documentId));
    }

    public List<RagChunkResponse> listChunks(Long documentId) {
        requireDocument(documentId);
        return chunkRepository.findByDocument_IdOrderByChunkIndexAscIdAsc(documentId)
                .stream()
                .map(RagChunkResponse::from)
                .toList();
    }

    @Transactional
    public RagDocumentResponse upload(MultipartFile file,
                                      String title,
                                      String docType,
                                      String scene,
                                      String version,
                                      String source,
                                      String keywords) {
        RagTextExtractor.ExtractedText extractedText = textExtractor.extract(file);
        String normalizedTitle = normalizeTitle(title, extractedText.originalFilename());
        String normalizedDocType = valueOrDefault(docType, extractedText.inferredDocType()).toUpperCase();
        String normalizedScene = valueOrDefault(scene, "GENERAL").toUpperCase();
        String normalizedVersion = valueOrDefault(version, "v1");
        if(normalizedScene.startsWith("LAB_")){
            com.cloudbrain.common.lab.LabProfile.require(normalizedScene.substring(4));
            if(source==null||source.isBlank()||version==null||version.isBlank())throw new BusinessException("检验知识必须填写真实来源、版本及正文适用范围");
            if(!java.util.Set.of("GUIDELINE","TERMINOLOGY","SUFFICIENCY","REPORT_TEMPLATE","WORKFLOW_POLICY").contains(normalizedDocType))throw new BusinessException("检验知识类型无效");
        }
        // Teaching material for the training tutor: same provenance rule as clinical knowledge.
        if ("TEACHING".equals(normalizedScene) && (source == null || source.isBlank() || version == null || version.isBlank()))
            throw new BusinessException("教学资料必须填写真实来源（教材、指南或讲义名称）和版本");
        if (normalizedScene.startsWith("EXAM_")) {
            try { com.cloudbrain.common.examai.ExamProfile.valueOf(normalizedScene.substring(5)); }
            catch(IllegalArgumentException e) { throw new BusinessException("检查知识仅支持四种EXAM配置"); }
            if(source==null || source.isBlank() || version==null || version.isBlank()) throw new BusinessException("检查知识必须填写真实来源、版本及正文适用范围");
            if(!java.util.Set.of("GUIDELINE","TERMINOLOGY","SUFFICIENCY","REPORT_TEMPLATE","WORKFLOW_POLICY").contains(normalizedDocType))
                throw new BusinessException("检查知识类型须为规范、术语、充分性要求、报告模板或工作流约束");
            if("EXAM_ABDOMINAL_US".equals(normalizedScene) && (keywords==null || !keywords.contains("organ:")))
                throw new BusinessException("腹部超声知识须标记organ:器官，通用规则使用organ:GENERAL");
        }
        List<RagChunkSplitter.ChunkText> chunkTexts = chunkSplitter.split(extractedText.content());
        if (chunkTexts.isEmpty()) {
            throw new BusinessException("文档内容为空，无法切片");
        }

        RagDocument document = documentRepository.findByTitle(normalizedTitle)
                .orElseGet(() -> new RagDocument(normalizedTitle, normalizedDocType, source));
        document.updateUpload(
                normalizedTitle,
                normalizedDocType,
                source,
                normalizedVersion,
                normalizedScene,
                extractedText.originalFilename(),
                extractedText.fileSize(),
                chunkTexts.size()
        );
        document = documentRepository.save(document);
        chunkRepository.deleteByDocument_Id(document.getId());
        RagDocument savedDocument = document;
        List<RagChunk> chunks = chunkTexts.stream()
                .map(chunkText -> new RagChunk(
                        savedDocument,
                        chunkText.content(),
                        keywords,
                        normalizedScene,
                        chunkText.chunkIndex(),
                        chunkText.startOffset(),
                        chunkText.endOffset()
                ))
                .toList();
        chunkRepository.saveAll(chunks);
        RagDocument synced = vectorSyncService.syncDocument(document.getId());
        return RagDocumentResponse.from(synced);
    }

    @Transactional
    public RagDocumentResponse updateStatus(Long documentId, Boolean enabled) {
        RagDocument document = requireDocument(documentId);
        document.updateEnabled(Boolean.TRUE.equals(enabled));
        List<RagChunk> chunks = chunkRepository.findByDocument_IdOrderByChunkIndexAscIdAsc(documentId);
        for (RagChunk chunk : chunks) {
            chunk.updateEnabled(Boolean.TRUE.equals(enabled));
        }
        chunkRepository.saveAll(chunks);
        return RagDocumentResponse.from(documentRepository.save(document));
    }

    @Transactional
    public RagDocumentResponse resync(Long documentId) {
        RagDocument document = requireDocument(documentId);
        document.markVectorPending();
        List<RagChunk> chunks = chunkRepository.findByDocument_IdOrderByChunkIndexAscIdAsc(documentId);
        for (RagChunk chunk : chunks) {
            chunk.markVectorPending();
        }
        chunkRepository.saveAll(chunks);
        documentRepository.save(document);
        return RagDocumentResponse.from(vectorSyncService.syncDocument(documentId));
    }

    private RagDocument requireDocument(Long documentId) {
        return documentRepository.findById(documentId)
                .orElseThrow(() -> new BusinessException(404, "RAG 文档不存在"));
    }

    private String normalizeTitle(String title, String originalFilename) {
        String value = valueOrDefault(title, originalFilename);
        if (value.length() > 128) {
            throw new BusinessException("标题不能超过 128 个字符");
        }
        return value;
    }

    private String valueOrDefault(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value.trim();
    }

    public record RagDocumentResponse(Long id,
                                      String title,
                                      String docType,
                                      String source,
                                      String originalFilename,
                                      Long fileSize,
                                      String scene,
                                      String status,
                                      Integer chunkCount,
                                      String vectorStatus,
                                      LocalDateTime vectorSyncedAt,
                                      String vectorErrorMessage,
                                      String version,
                                      Boolean enabled,
                                      LocalDateTime createdAt,
                                      LocalDateTime updatedAt) {
        static RagDocumentResponse from(RagDocument document) {
            return new RagDocumentResponse(
                    document.getId(),
                    document.getTitle(),
                    document.getDocType(),
                    document.getSource(),
                    document.getOriginalFilename(),
                    document.getFileSize(),
                    document.getScene(),
                    document.getStatus(),
                    document.getChunkCount(),
                    document.getVectorStatus(),
                    document.getVectorSyncedAt(),
                    document.getVectorErrorMessage(),
                    document.getVersion(),
                    document.getEnabled(),
                    document.getCreatedAt(),
                    document.getUpdatedAt()
            );
        }
    }

    public record RagChunkResponse(Long id,
                                   Long documentId,
                                   Integer chunkIndex,
                                   Integer startOffset,
                                   Integer endOffset,
                                   String content,
                                   String keywords,
                                   String scene,
                                   String vectorId,
                                   Boolean vectorSynced,
                                   LocalDateTime vectorSyncedAt,
                                   String vectorErrorMessage,
                                   Boolean enabled,
                                   LocalDateTime createdAt,
                                   LocalDateTime updatedAt) {
        static RagChunkResponse from(RagChunk chunk) {
            return new RagChunkResponse(
                    chunk.getId(),
                    chunk.getDocument().getId(),
                    chunk.getChunkIndex(),
                    chunk.getStartOffset(),
                    chunk.getEndOffset(),
                    chunk.getContent(),
                    chunk.getKeywords(),
                    chunk.getScene(),
                    chunk.getVectorId(),
                    chunk.getVectorSynced(),
                    chunk.getVectorSyncedAt(),
                    chunk.getVectorErrorMessage(),
                    chunk.getEnabled(),
                    chunk.getCreatedAt(),
                    chunk.getUpdatedAt()
            );
        }
    }
}
