package com.cloudbrain.ai.rag.service;

import com.cloudbrain.common.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class RagTextExtractor {

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;

    public ExtractedText extract(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("文件过大，第一版仅支持 5MB 以内的 TXT / MD 文档");
        }
        String originalFilename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String extension = extensionOf(originalFilename);
        if (!"txt".equals(extension) && !"md".equals(extension)) {
            throw new BusinessException("暂只支持 .txt / .md 文档");
        }
        try {
            String content = new String(file.getBytes(), StandardCharsets.UTF_8)
                    .replace("\uFEFF", "")
                    .replace("\r\n", "\n")
                    .replace('\r', '\n')
                    .trim();
            if (content.isBlank()) {
                throw new BusinessException("文档内容为空，无法切片");
            }
            return new ExtractedText(originalFilename, file.getSize(), extension.toUpperCase(Locale.ROOT), content);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("读取上传文档失败：" + exception.getMessage());
        }
    }

    private String extensionOf(String filename) {
        int index = filename.lastIndexOf('.');
        if (index < 0 || index == filename.length() - 1) {
            return "";
        }
        return filename.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    public record ExtractedText(String originalFilename, Long fileSize, String inferredDocType, String content) {
    }
}
