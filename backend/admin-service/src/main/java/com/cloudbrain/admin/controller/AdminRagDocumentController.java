package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminFacadeService;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AiInternalClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/admin/rag-documents")
public class AdminRagDocumentController {

    private final CurrentAdminService currentAdminService;
    private final AdminFacadeService adminFacadeService;

    public AdminRagDocumentController(CurrentAdminService currentAdminService,
                                      AdminFacadeService adminFacadeService) {
        this.currentAdminService = currentAdminService;
        this.adminFacadeService = adminFacadeService;
    }

    @GetMapping
    public Result<List<RagDocumentResponse>> documents(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.ragDocuments().stream().map(RagDocumentResponse::from).toList());
    }

    @GetMapping("/{documentId}")
    public Result<RagDocumentResponse> document(@RequestHeader("Authorization") String authorization,
                                                @PathVariable Long documentId) {
        requireAdmin(authorization);
        return Result.success(RagDocumentResponse.from(adminFacadeService.ragDocument(documentId)));
    }

    @GetMapping("/{documentId}/chunks")
    public Result<List<RagChunkResponse>> chunks(@RequestHeader("Authorization") String authorization,
                                                 @PathVariable Long documentId) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.ragChunks(documentId).stream().map(RagChunkResponse::from).toList());
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<RagDocumentResponse> upload(@RequestHeader("Authorization") String authorization,
                                              @RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "title", required = false) String title,
                                              @RequestParam(value = "docType", required = false) String docType,
                                              @RequestParam(value = "scene", required = false) String scene,
                                              @RequestParam(value = "version", required = false) String version,
                                              @RequestParam(value = "source", required = false) String source,
                                              @RequestParam(value = "keywords", required = false) String keywords) {
        requireAdmin(authorization);
        return Result.success(RagDocumentResponse.from(
                adminFacadeService.uploadRagDocument(file, title, docType, scene, version, source, keywords)));
    }

    @PostMapping("/{documentId}/status")
    public Result<RagDocumentResponse> updateStatus(@RequestHeader("Authorization") String authorization,
                                                    @PathVariable Long documentId,
                                                    @RequestBody RagDocumentStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(RagDocumentResponse.from(adminFacadeService.updateRagDocumentStatus(
                documentId, new AiInternalClient.RagDocumentStatusRequest(request.enabled()))));
    }

    @PostMapping("/{documentId}/resync")
    public Result<RagDocumentResponse> resync(@RequestHeader("Authorization") String authorization,
                                              @PathVariable Long documentId) {
        requireAdmin(authorization);
        return Result.success(RagDocumentResponse.from(adminFacadeService.resyncRagDocument(documentId)));
    }

    private void requireAdmin(String authorization) {
        currentAdminService.requireAdmin(authorization);
    }

    public record RagDocumentStatusRequest(Boolean enabled) {
    }

    public record RagDocumentResponse(Long documentId, String title, String docType, String scene, String version,
                                      String source, String keywords, String originalFilename, Long fileSize,
                                      Boolean enabled, String status, Integer chunkCount, String vectorStatus,
                                      LocalDateTime vectorSyncedAt, String errorMessage, LocalDateTime createdAt,
                                      LocalDateTime updatedAt) {
        static RagDocumentResponse from(AiInternalClient.RagDocumentSummary summary) {
            return new RagDocumentResponse(summary.documentId(), summary.title(), summary.docType(), summary.scene(),
                    summary.version(), summary.source(), summary.keywords(), summary.originalFilename(),
                    summary.fileSize(), summary.enabled(), summary.status(), summary.chunkCount(),
                    summary.vectorStatus(), summary.vectorSyncedAt(), summary.errorMessage(), summary.createdAt(),
                    summary.updatedAt());
        }
    }

    public record RagChunkResponse(Long chunkId, Long documentId, Integer chunkIndex, Integer startOffset,
                                   Integer endOffset, String keywords, String content, String vectorStatus,
                                   LocalDateTime vectorSyncedAt, String errorMessage) {
        static RagChunkResponse from(AiInternalClient.RagChunkSummary summary) {
            return new RagChunkResponse(summary.chunkId(), summary.documentId(), summary.chunkIndex(),
                    summary.startOffset(), summary.endOffset(), summary.keywords(), summary.content(),
                    summary.vectorStatus(), summary.vectorSyncedAt(), summary.errorMessage());
        }
    }
}
