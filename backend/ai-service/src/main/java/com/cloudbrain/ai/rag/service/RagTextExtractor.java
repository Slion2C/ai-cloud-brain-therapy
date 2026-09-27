package com.cloudbrain.ai.rag.service;

import com.cloudbrain.common.BusinessException;
import org.apache.tika.config.TikaConfig;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** Extracts common clinical document formats into text before chunking and vector indexing. */
@Service
public class RagTextExtractor {

    private static final long MAX_FILE_SIZE = 20 * 1024 * 1024;
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("txt", "md", "markdown", "html", "htm", "pdf", "doc", "docx", "xls", "xlsx", "csv", "json", "ndjson", "xml", "rtf");

    public ExtractedText extract(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BusinessException("上传文件不能为空");
        if (file.getSize() > MAX_FILE_SIZE) throw new BusinessException("文件过大，知识库导入限制为 20MB");
        String originalFilename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String extension = extensionOf(originalFilename);
        if (!SUPPORTED_EXTENSIONS.contains(extension)) throw new BusinessException("暂支持 TXT、Markdown、HTML、PDF、Word、Excel、CSV、JSON、XML 和 RTF 文档");
        try {
            String content = isPlainText(extension) ? readPlainText(file) : extractWithTika(file, originalFilename);
            content = normalize(content);
            if (content.isBlank()) throw new BusinessException("文档未识别出可用文字，扫描版 PDF 请先 OCR 后再导入");
            return new ExtractedText(originalFilename, file.getSize(), extension.toUpperCase(Locale.ROOT), content);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException("读取文档失败，请确认文件未损坏且包含可识别文字");
        }
    }

    private String readPlainText(MultipartFile file) throws Exception {
        return new String(file.getBytes(), StandardCharsets.UTF_8).replace("\uFEFF", "");
    }

    private String extractWithTika(MultipartFile file, String originalFilename) throws Exception {
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, originalFilename);
        BodyContentHandler handler = new BodyContentHandler(-1);
        AutoDetectParser parser = new AutoDetectParser(TikaConfig.getDefaultConfig());
        try (InputStream input = file.getInputStream()) {
            parser.parse(input, handler, metadata, new ParseContext());
        }
        return handler.toString();
    }

    private boolean isPlainText(String extension) { return "txt".equals(extension) || "md".equals(extension) || "markdown".equals(extension) || "csv".equals(extension) || "json".equals(extension) || "ndjson".equals(extension) || "xml".equals(extension); }

    private String normalize(String content) {
        return content == null ? "" : content.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n').replaceAll("[ \\t]+\\n", "\n").trim();
    }

    private String extensionOf(String filename) {
        int index = filename.lastIndexOf('.');
        if (index < 0 || index == filename.length() - 1) return "";
        return filename.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    public record ExtractedText(String originalFilename, Long fileSize, String inferredDocType, String content) {}
}
