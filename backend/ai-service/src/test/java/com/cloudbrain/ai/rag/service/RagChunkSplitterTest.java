package com.cloudbrain.ai.rag.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖文档切片逻辑
 * 正常、异常、边界三种场景
 */
class RagChunkSplitterTest {

    private RagChunkSplitter splitter;

    @BeforeEach
    void setUp() {
        splitter = new RagChunkSplitter();
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void shortContentReturnsSingleChunk() {
        String content = "这是一个简短的测试文档内容。";
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(content);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).isEqualTo(content);
        assertThat(chunks.get(0).chunkIndex()).isEqualTo(1);
        assertThat(chunks.get(0).startOffset()).isZero();
        assertThat(chunks.get(0).endOffset()).isEqualTo(content.length());
    }

    @Test
    void contentExactlyChunkSizeReturnsSingleChunk() {
        String content = "a".repeat(800);
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(content);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).hasSize(800);
    }

    @Test
    void contentExceedingChunkSizeSplitsIntoMultipleChunks() {
        // 801 字符 → 第一块 800，第二块重叠 100 字符
        String content = "x".repeat(801);
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(content);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).chunkIndex()).isEqualTo(1);
        assertThat(chunks.get(1).chunkIndex()).isEqualTo(2);
        // 第二块从 800-100=700 处开始，到 801 结束
        assertThat(chunks.get(1).startOffset()).isEqualTo(700);
        assertThat(chunks.get(1).endOffset()).isEqualTo(801);
        assertThat(chunks.get(1).content()).isEqualTo("x".repeat(101));
    }

    @Test
    void multiChunkContentHasSequentialIndices() {
        String content = "y".repeat(2500);
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(content);

        // 2500 字符会产生多块：800 + 700 + 700 + 300
        assertThat(chunks.get(0).chunkIndex()).isEqualTo(1);
        assertThat(chunks.get(1).chunkIndex()).isEqualTo(2);
        // 验证偏移量递增
        for (int i = 1; i < chunks.size(); i++) {
            assertThat(chunks.get(i).startOffset())
                    .isLessThan(chunks.get(i).endOffset());
            assertThat(chunks.get(i).startOffset())
                    .isGreaterThan(chunks.get(i - 1).startOffset());
        }
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void nullContentReturnsEmptyList() {
        assertThat(splitter.split(null)).isEmpty();
    }

    @Test
    void emptyContentReturnsEmptyList() {
        assertThat(splitter.split("")).isEmpty();
    }

    @Test
    void blankContentReturnsEmptyList() {
        assertThat(splitter.split("   ")).isEmpty();
        assertThat(splitter.split("\n\t")).isEmpty();
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void contentWithLeadingSpacesIsTrimmed() {
        String content = "   hello world   ";
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(content);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).isEqualTo("hello world");
    }

    @Test
    void contentLengthOneReturnsSingleChunk() {
        List<RagChunkSplitter.ChunkText> chunks = splitter.split("a");

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).isEqualTo("a");
    }

    @Test
    void contentSlightlyAboveChunkSizeWithOverlap() {
        // 801 字符: 第一块 800 (0-800), 第二块 1 (700-801)
        String content = "a".repeat(801);
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(content);

        assertThat(chunks).hasSize(2);
        // 第二块应该包含最后的 101 个字符（含 100 重叠）
        assertThat(chunks.get(1).content()).hasSize(101);
    }

    @Test
    void contentLengthJustAboveTwoChunks() {
        // 1601: 第一块 0-800, 第二块 700-1500, 第三块 1400-1601
        String content = "b".repeat(1601);
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(content);

        // 第三块从 1400 开始，到 1601 结束，共 201 字符
        assertThat(chunks).hasSize(3);
        assertThat(chunks.get(2).startOffset()).isEqualTo(1400);
        assertThat(chunks.get(2).endOffset()).isEqualTo(1601);
    }

    @Test
    void chunkContentMatchesOriginalSubstring() {
        String content = "The quick brown fox jumps over the lazy dog. ";
        // 重复使长度超过 800
        String longContent = content.repeat(20);
        List<RagChunkSplitter.ChunkText> chunks = splitter.split(longContent);

        for (RagChunkSplitter.ChunkText chunk : chunks) {
            String expected = longContent.substring(chunk.startOffset(), chunk.endOffset()).trim();
            assertThat(chunk.content()).isEqualTo(expected);
        }
    }
}
