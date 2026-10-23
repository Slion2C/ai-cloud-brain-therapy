package com.cloudbrain.examai;

import com.cloudbrain.ai.rag.repository.RagDocumentRepository;
import com.cloudbrain.ai.rag.service.RagDocumentVectorSyncService;
import com.cloudbrain.config.AiRagProperties;
import com.fasterxml.jackson.core.StreamReadConstraints;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.*;
import org.springframework.context.event.EventListener;
import java.util.concurrent.*;

@Configuration
public class ExamAiConfiguration {
    private final ExecutorService indexer=Executors.newSingleThreadExecutor(r -> {Thread t=new Thread(r,"exam-knowledge-index");t.setDaemon(true);return t;});
    private final RagDocumentRepository documents;
    private final RagDocumentVectorSyncService sync;
    private final AiRagProperties config;
    public ExamAiConfiguration(RagDocumentRepository documents,RagDocumentVectorSyncService sync,AiRagProperties config){this.documents=documents;this.sync=sync;this.config=config;}
    @Bean static Jackson2ObjectMapperBuilderCustomizer examImageJsonLimits() {
        // A valid 50 MB attachment expands to ~67 MB in base64; Jackson's default 20 MB string limit is too small.
        return builder -> builder.postConfigurer(mapper -> mapper.getFactory().setStreamReadConstraints(
                StreamReadConstraints.builder().maxStringLength(72*1024*1024).build()));
    }
    @EventListener(ApplicationReadyEvent.class) public void indexExamKnowledge() {
        if(!config.getRag().isEnabled() || !config.getRag().isSyncOnStartup()) return;
        indexer.execute(() -> documents.findAllByOrderByCreatedAtDescIdDesc().stream()
                .filter(d -> (d.getScene().startsWith("EXAM_")||d.getScene().startsWith("LAB_")) && Boolean.TRUE.equals(d.getEnabled()) && !"SYNCED".equals(d.getVectorStatus()))
                .forEach(d -> {try{sync.syncDocument(d.getId());}catch(Exception ignored){/* Sync stores failures; explicit resync remains available. */}}));
    }
    @PreDestroy void stop(){indexer.shutdownNow();}
}
