package com.cloudbrain.ai.rag.service;

import com.cloudbrain.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * JUnit 5 测试 — 覆盖 RAG 文档提取校验逻辑
 * 正常、异常、边界三种场景
 *
 * 使用 Mockito 模拟 MultipartFile 对象
 */
@ExtendWith(MockitoExtension.class)
class RagTextExtractorTest {

    private final RagTextExtractor extractor = new RagTextExtractor();

    @Mock
    private MultipartFile mockFile;

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void extractValidTxtFile() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(100L);
        when(mockFile.getOriginalFilename()).thenReturn("symptoms.txt");
        when(mockFile.getBytes()).thenReturn("患者出现发热、头痛症状。".getBytes());

        RagTextExtractor.ExtractedText result = extractor.extract(mockFile);

        assertThat(result.originalFilename()).isEqualTo("symptoms.txt");
        assertThat(result.fileSize()).isEqualTo(100L);
        assertThat(result.inferredDocType()).isEqualTo("TXT");
        assertThat(result.content()).isEqualTo("患者出现发热、头痛症状。");
    }

    @Test
    void extractValidMdFile() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(200L);
        when(mockFile.getOriginalFilename()).thenReturn("guide.md");
        when(mockFile.getBytes()).thenReturn("# 分诊指南\n\n1. 发热患者需测量体温".getBytes());

        RagTextExtractor.ExtractedText result = extractor.extract(mockFile);

        assertThat(result.originalFilename()).isEqualTo("guide.md");
        assertThat(result.inferredDocType()).isEqualTo("MD");
        assertThat(result.content()).contains("分诊指南");
    }

    @Test
    void extractFileWithBomStripsBom() throws Exception {
        byte[] bytes = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        String content = "无BOM内容";
        byte[] fullBytes = new byte[bytes.length + content.getBytes().length];
        System.arraycopy(bytes, 0, fullBytes, 0, bytes.length);
        System.arraycopy(content.getBytes(), 0, fullBytes, bytes.length, content.getBytes().length);

        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn((long) fullBytes.length);
        when(mockFile.getOriginalFilename()).thenReturn("test.txt");
        when(mockFile.getBytes()).thenReturn(fullBytes);

        RagTextExtractor.ExtractedText result = extractor.extract(mockFile);

        assertThat(result.content()).isEqualTo("无BOM内容");
    }

    @Test
    void extractFileWithWindowsLineEndings() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(50L);
        when(mockFile.getOriginalFilename()).thenReturn("notes.txt");
        when(mockFile.getBytes()).thenReturn("line1\r\nline2\r\nline3".getBytes());

        RagTextExtractor.ExtractedText result = extractor.extract(mockFile);

        assertThat(result.content()).isEqualTo("line1\nline2\nline3");
    }

    @Test
    void extractFileWithMacLineEndings() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(30L);
        when(mockFile.getOriginalFilename()).thenReturn("notes.txt");
        when(mockFile.getBytes()).thenReturn("line1\rline2\rline3".getBytes());

        RagTextExtractor.ExtractedText result = extractor.extract(mockFile);

        assertThat(result.content()).isEqualTo("line1\nline2\nline3");
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void extractNullFileThrowsException() {
        assertThatThrownBy(() -> extractor.extract(null))
                .isInstanceOf(BusinessException.class)
                .hasMessage("上传文件不能为空");
    }

    @Test
    void extractEmptyFileThrowsException() throws Exception {
        when(mockFile.isEmpty()).thenReturn(true);

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessage("上传文件不能为空");
    }

    @Test
    void extractFileOver5MbThrowsException() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(6L * 1024 * 1024); // 6MB

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("5MB");
    }

    @Test
    void extractNonTxtMdFileThrowsException() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(100L);
        when(mockFile.getOriginalFilename()).thenReturn("document.pdf");

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(".txt / .md");
    }

    @Test
    void extractFileNoExtensionThrowsException() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(100L);
        when(mockFile.getOriginalFilename()).thenReturn("README");

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(".txt / .md");
    }

    @Test
    void extractBlankContentThrowsException() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(10L);
        when(mockFile.getOriginalFilename()).thenReturn("empty.txt");
        when(mockFile.getBytes()).thenReturn("   \n  ".getBytes());

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessage("文档内容为空，无法切片");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void extractFileExactly5Mb() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(5L * 1024 * 1024); // 恰好 5MB
        when(mockFile.getOriginalFilename()).thenReturn("large.txt");
        when(mockFile.getBytes()).thenReturn("content".getBytes());

        RagTextExtractor.ExtractedText result = extractor.extract(mockFile);

        assertThat(result.originalFilename()).isEqualTo("large.txt");
    }

    @Test
    void extractFileWithDotInNameButWrongExtension() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(100L);
        when(mockFile.getOriginalFilename()).thenReturn("data.csv");

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(".txt / .md");
    }

    @Test
    void extractFileWithUppercaseExtension() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(50L);
        when(mockFile.getOriginalFilename()).thenReturn("SYMPTOMS.TXT");
        when(mockFile.getBytes()).thenReturn("test".getBytes());

        RagTextExtractor.ExtractedText result = extractor.extract(mockFile);

        assertThat(result.inferredDocType()).isEqualTo("TXT");
    }

    @Test
    void extractFileExtensionOnlyDot() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(50L);
        when(mockFile.getOriginalFilename()).thenReturn(".");

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(".txt / .md");
    }

    @Test
    void extractFileNullOriginalFilename() throws Exception {
        when(mockFile.isEmpty()).thenReturn(false);
        when(mockFile.getSize()).thenReturn(50L);
        when(mockFile.getOriginalFilename()).thenReturn(null);

        assertThatThrownBy(() -> extractor.extract(mockFile))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(".txt / .md");
    }
}
