package com.cloudbrain.ai.rag.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class RagChunkSplitter {

    private static final int DEFAULT_CHUNK_SIZE = 800;
    private static final int DEFAULT_OVERLAP = 100;

    public List<ChunkText> split(String content) {
        String normalized = content == null ? "" : content.trim();
        if (normalized.isBlank()) {
            return List.of();
        }
        List<ChunkText> chunks = new ArrayList<>();
        int start = 0;
        int index = 1;
        while (start < normalized.length()) {
            int end = Math.min(normalized.length(), start + DEFAULT_CHUNK_SIZE);
            String chunk = normalized.substring(start, end).trim();
            if (!chunk.isBlank()) {
                chunks.add(new ChunkText(index++, chunk, start, end));
            }
            if (end >= normalized.length()) {
                break;
            }
            start = Math.max(0, end - DEFAULT_OVERLAP);
        }
        return chunks;
    }

    public record ChunkText(Integer chunkIndex, String content, Integer startOffset, Integer endOffset) {
    }
}
