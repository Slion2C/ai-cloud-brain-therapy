package com.cloudbrain.examai;

import com.cloudbrain.ai.rag.domain.RagChunk;
import com.cloudbrain.ai.rag.repository.RagChunkRepository;
import com.cloudbrain.ai.rag.service.ChromaClient;
import com.cloudbrain.ai.rag.service.SiliconFlowEmbeddingClient;
import com.cloudbrain.common.examai.ExamAiContracts.Citation;
import com.cloudbrain.common.examai.ExamProfile;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class ExamRagService {
    public record Context(List<Citation> citations, String template, String status) {}
    private final RagChunkRepository repository;
    private final SiliconFlowEmbeddingClient embedding;
    private final ChromaClient chroma;
    private final AiRagProperties properties;
    public ExamRagService(RagChunkRepository repository, SiliconFlowEmbeddingClient embedding,
                          ChromaClient chroma, AiRagProperties properties) {
        this.repository = repository; this.embedding = embedding; this.chroma = chroma; this.properties = properties;
    }

    @Transactional(readOnly = true)
    public Context retrieve(ExamProfile profile, String query, List<String> structures) {
        if (!properties.getRag().isEnabled()) return new Context(List.of(), profile.outline(), "DISABLED");
        List<RagChunk> active = repository.findExamChunks(profile.scene()).stream()
                .filter(c -> profile.scene().equals(c.getDocument().getScene()) && profile.scene().equals(c.getScene()))
                .filter(c -> Boolean.TRUE.equals(c.getEnabled()) && Boolean.TRUE.equals(c.getDocument().getEnabled()))
                .filter(c -> "READY".equals(c.getDocument().getStatus()))
                .filter(c -> c.getDocument().getSource() != null && !c.getDocument().getSource().isBlank())
                .filter(c -> c.getDocument().getVersion() != null && !c.getDocument().getVersion().isBlank())
                .filter(c -> organApplicable(profile,c,structures))
                .toList();
        String template = active.stream().filter(c -> "REPORT_TEMPLATE".equals(c.getDocument().getDocType()))
                .map(RagChunk::getContent).reduce((a, b) -> a + "\n" + b).orElse(profile.outline());
        List<RagChunk> knowledge = active.stream().filter(c -> !"REPORT_TEMPLATE".equals(c.getDocument().getDocType())).toList();
        Map<Long, Double> scores = new HashMap<>();
        List<RagChunk> keyword = knowledge.stream().filter(c -> overlap(query, c) > 0)
                .sorted(Comparator.comparingInt((RagChunk c) -> overlap(query, c)).reversed().thenComparing(RagChunk::getId)).limit(12).toList();
        for (int i = 0; i < keyword.size(); i++) scores.put(keyword.get(i).getId(), 1.0 / (60 + i + 1));
        boolean vectorAvailable = false;
        try {
            if (embedding.configured()) {
                var matches = chroma.queryExam(embedding.embed(query), profile.scene(), 12);
                vectorAvailable = true;
                Set<Long> valid = new HashSet<>(knowledge.stream().map(RagChunk::getId).toList());
                for (int i = 0; i < matches.size(); i++) {
                    var match = matches.get(i);
                    if (valid.contains(match.chunkId()) && match.distance() < 0.5)
                        scores.merge(match.chunkId(), 1.0 / (60 + i + 1), Double::sum);
                }
            }
        } catch (Exception ignored) { /* Explicit keyword-only status; never use triage/general knowledge. */ }
        List<Citation> hits = knowledge.stream().filter(c -> scores.containsKey(c.getId()))
                .sorted(Comparator.comparingDouble((RagChunk c) -> scores.get(c.getId())).reversed().thenComparing(RagChunk::getId))
                .limit(5).map(c -> new Citation(c.getId(), c.getDocument().getTitle(), c.getDocument().getSource(),
                        c.getDocument().getVersion(), c.getContent(), c.getDocument().getDocType(), null, null,
                        null, null, c.getDocument().getReviewStatus())).toList();
        return new Context(hits, template, hits.isEmpty() ? "NO_MATCH" : vectorAvailable ? "HYBRID" : "KEYWORD_ONLY");
    }

    private boolean organApplicable(ExamProfile profile,RagChunk chunk,List<String> structures) {
        if(profile!=ExamProfile.ABDOMINAL_US) return true;
        List<String> tags=Arrays.stream(Objects.toString(chunk.getKeywords(),"").split("[,，;；\\s]+"))
                .filter(k -> k.startsWith("organ:")).map(k -> k.substring(6)).toList();
        // Organ-specific knowledge is opt-in. Untagged documents are not treated as abdominal-wide rules.
        return tags.contains("GENERAL") || tags.stream().anyMatch(tag -> structures.stream().anyMatch(s -> s.contains(tag)));
    }

    private int overlap(String query, RagChunk chunk) {
        String text = chunk.getKeywords() == null ? "" : chunk.getKeywords();
        // Explicit curated keywords avoid matching every document on generic phrases like “检查结果”.
        return (int) Arrays.stream(text.split("[,，;；\\s]+"))
                .filter(w -> !w.isBlank() && query.toLowerCase(Locale.ROOT).contains(w.toLowerCase(Locale.ROOT))).distinct().count();
    }
}
