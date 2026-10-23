package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.ai.rag.service.RagDocumentManagementService;
import com.cloudbrain.ai.rag.service.RagDocumentManagementService.RagChunkResponse;
import com.cloudbrain.ai.rag.service.RagDocumentManagementService.RagDocumentResponse;
import com.cloudbrain.common.Result;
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

import java.util.List;

@RestController
@RequestMapping("/api/admin/rag-documents")
public class AdminRagDocumentController {

    private final CurrentAdminService currentAdminService;
    private final RagDocumentManagementService ragDocumentManagementService;

    public AdminRagDocumentController(CurrentAdminService currentAdminService,
                                      RagDocumentManagementService ragDocumentManagementService) {
        this.currentAdminService = currentAdminService;
        this.ragDocumentManagementService = ragDocumentManagementService;
    }

    @GetMapping
    public Result<List<RagDocumentResponse>> documents(@RequestHeader("Authorization") String authorization) {
        requireAdmin(authorization);
        return Result.success(ragDocumentManagementService.listDocuments());
    }

    @GetMapping("/{documentId}")
    public Result<RagDocumentResponse> document(@RequestHeader("Authorization") String authorization,
                                                @PathVariable Long documentId) {
        requireAdmin(authorization);
        return Result.success(ragDocumentManagementService.getDocument(documentId));
    }

    @GetMapping("/{documentId}/chunks")
    public Result<List<RagChunkResponse>> chunks(@RequestHeader("Authorization") String authorization,
                                                 @PathVariable Long documentId) {
        requireAdmin(authorization);
        return Result.success(ragDocumentManagementService.listChunks(documentId));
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
        return Result.success(ragDocumentManagementService.upload(file, title, docType, scene, version, source, keywords));
    }

    @PostMapping("/{documentId}/status")
    public Result<RagDocumentResponse> updateStatus(@RequestHeader("Authorization") String authorization,
                                                    @PathVariable Long documentId,
                                                    @RequestBody RagDocumentStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(ragDocumentManagementService.updateStatus(documentId, request.enabled()));
    }

    @PostMapping("/{documentId}/resync")
    public Result<RagDocumentResponse> resync(@RequestHeader("Authorization") String authorization,
                                              @PathVariable Long documentId) {
        requireAdmin(authorization);
        return Result.success(ragDocumentManagementService.resync(documentId));
    }

    private void requireAdmin(String authorization) {
        currentAdminService.requireAdmin(authorization);
    }

    public record RagDocumentStatusRequest(Boolean enabled) {
    }
}
