package com.cloudbrain.ai.config.service;

import com.cloudbrain.ai.config.domain.AiProviderConfig;
import com.cloudbrain.ai.config.repository.AiProviderConfigRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class AiProviderConfigService {

    public static final String TYPE_LLM = "LLM";
    public static final String TYPE_EMBEDDING = "EMBEDDING";
    public static final String TYPE_RAG = "RAG";
    public static final String TYPE_CHROMA = "CHROMA";
    public static final String TYPE_ASR = "ASR";

    private final AiProviderConfigRepository repository;
    private final AiRagProperties properties;

    public AiProviderConfigService(AiProviderConfigRepository repository, AiRagProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public EffectiveAiConfig effectiveConfig() {
        AiProviderConfig llm = repository.findByConfigType(TYPE_LLM).orElse(null);
        AiProviderConfig embedding = repository.findByConfigType(TYPE_EMBEDDING).orElse(null);
        AiProviderConfig rag = repository.findByConfigType(TYPE_RAG).orElse(null);
        AiProviderConfig chroma = repository.findByConfigType(TYPE_CHROMA).orElse(null);
        AiProviderConfig asr = repository.findByConfigType(TYPE_ASR).orElse(null);
        return EffectiveAiConfig.from(properties, llm, embedding, rag, chroma, asr);
    }

    @Transactional
    public EffectiveAiConfig save(AiProviderConfigSaveCommand command) {
        validate(command);
        updateRag(command.rag());
        updateLlm(command.llm());
        updateEmbedding(command.embedding());
        updateChroma(command.chroma());
        updateAsr(command.asr());
        return effectiveConfig();
    }

    private void updateRag(RagCommand command) {
        if (command == null) {
            return;
        }
        AiProviderConfig config = getOrCreate(TYPE_RAG);
        config.updateRag(command.enabled(), command.syncOnStartup(), command.topK());
        repository.save(config);
        applyRag(config);
    }

    private void updateLlm(LlmCommand command) {
        if (command == null) {
            return;
        }
        AiProviderConfig config = getOrCreate(TYPE_LLM);
        config.updateLlm(command.enabled(), command.baseUrl(), normalizeApiKey(command.apiKey()), command.model(),
                command.timeoutSeconds());
        repository.save(config);
        applyLlm(config);
    }

    private void updateEmbedding(EmbeddingCommand command) {
        if (command == null) {
            return;
        }
        AiProviderConfig config = getOrCreate(TYPE_EMBEDDING);
        config.updateEmbedding(command.baseUrl(), normalizeApiKey(command.apiKey()), command.model(),
                command.timeoutSeconds());
        repository.save(config);
        applyEmbedding(config);
    }

    private void updateChroma(ChromaCommand command) {
        if (command == null) {
            return;
        }
        AiProviderConfig config = getOrCreate(TYPE_CHROMA);
        config.updateChroma(command.baseUrl(), command.collectionName());
        repository.save(config);
        applyChroma(config);
    }

    private void updateAsr(AsrCommand command) {
        if (command == null) {
            return;
        }
        AiProviderConfig config = getOrCreate(TYPE_ASR);
        config.updateAsr(command.baseUrl(), normalizeApiKey(command.apiKey()), command.model(),
                command.timeoutSeconds());
        repository.save(config);
    }

    private AiProviderConfig getOrCreate(String type) {
        return repository.findByConfigType(type).orElseGet(() -> new AiProviderConfig(type));
    }

    private void validate(AiProviderConfigSaveCommand command) {
        if (command == null) {
            throw new BusinessException(400, "AI 配置不能为空");
        }
        Optional.ofNullable(command.rag()).map(RagCommand::topK).ifPresent(topK -> {
            if (topK <= 0 || topK > 20) {
                throw new BusinessException(400, "RAG topK 必须在 1 到 20 之间");
            }
        });
        validateTimeout(Optional.ofNullable(command.llm()).map(LlmCommand::timeoutSeconds).orElse(null),
                "LLM timeoutSeconds 必须在 1 到 120 之间");
        validateTimeout(Optional.ofNullable(command.embedding()).map(EmbeddingCommand::timeoutSeconds).orElse(null),
                "Embedding timeoutSeconds 必须在 1 到 120 之间");
    }

    private void validateTimeout(Integer timeoutSeconds, String message) {
        if (timeoutSeconds != null && (timeoutSeconds <= 0 || timeoutSeconds > 120)) {
            throw new BusinessException(400, message);
        }
    }

    private String normalizeApiKey(String apiKey) {
        if (apiKey == null) {
            return null;
        }
        String trimmed = apiKey.trim();
        if (trimmed.isEmpty() || trimmed.contains("*")) {
            return null;
        }
        return trimmed;
    }

    public void applyPersistedConfigOnStartup() {
        repository.findByConfigType(TYPE_RAG).ifPresent(this::applyRag);
        repository.findByConfigType(TYPE_LLM).ifPresent(this::applyLlm);
        repository.findByConfigType(TYPE_EMBEDDING).ifPresent(this::applyEmbedding);
        repository.findByConfigType(TYPE_CHROMA).ifPresent(this::applyChroma);
        // ASR 配置不需要 apply 到 properties
    }

    private void applyRag(AiProviderConfig config) {
        if (config.getEnabled() != null) {
            properties.getRag().setEnabled(config.getEnabled());
        }
        if (config.getSyncOnStartup() != null) {
            properties.getRag().setSyncOnStartup(config.getSyncOnStartup());
        }
        if (config.getTopK() != null) {
            properties.getRag().setTopK(config.getTopK());
        }
    }

    private void applyLlm(AiProviderConfig config) {
        if (config.getEnabled() != null) {
            properties.getLlm().setEnabled(config.getEnabled());
        }
        if (config.getBaseUrl() != null) {
            properties.getLlm().setBaseUrl(config.getBaseUrl());
        }
        if (config.getApiKey() != null) {
            properties.getLlm().setApiKey(config.getApiKey());
        }
        if (config.getModel() != null) {
            properties.getLlm().setModel(config.getModel());
        }
        if (config.getTimeoutSeconds() != null) {
            properties.getLlm().setTimeoutSeconds(config.getTimeoutSeconds());
        }
    }

    private void applyEmbedding(AiProviderConfig config) {
        if (config.getBaseUrl() != null) {
            properties.getEmbedding().setBaseUrl(config.getBaseUrl());
        }
        if (config.getApiKey() != null) {
            properties.getEmbedding().setApiKey(config.getApiKey());
        }
        if (config.getModel() != null) {
            properties.getEmbedding().setModel(config.getModel());
        }
        if (config.getTimeoutSeconds() != null) {
            properties.getEmbedding().setTimeoutSeconds(config.getTimeoutSeconds());
        }
    }

    private void applyChroma(AiProviderConfig config) {
        if (config.getBaseUrl() != null) {
            properties.getChroma().setBaseUrl(config.getBaseUrl());
        }
        if (config.getCollectionName() != null) {
            properties.getChroma().setCollectionName(config.getCollectionName());
        }
    }

    public record AiProviderConfigSaveCommand(RagCommand rag, LlmCommand llm, EmbeddingCommand embedding,
                                              ChromaCommand chroma, AsrCommand asr) {
        public AiProviderConfigSaveCommand {
            // 保持向后兼容：从旧有调用中继承默认值
        }
    }

    public record RagCommand(Boolean enabled, Boolean syncOnStartup, Integer topK) {
    }

    public record LlmCommand(Boolean enabled, String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
    }

    public record EmbeddingCommand(String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
    }

    public record ChromaCommand(String baseUrl, String collectionName) {
    }

    public record AsrCommand(String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
    }

    public record EffectiveAiConfig(boolean ragPersisted, boolean llmPersisted, boolean embeddingPersisted,
                                    boolean chromaPersisted, boolean asrPersisted,
                                    String asrBaseUrl, String asrModel, String asrApiKey,
                                    AiRagProperties properties) {
        static EffectiveAiConfig from(AiRagProperties properties,
                                      AiProviderConfig llm,
                                      AiProviderConfig embedding,
                                      AiProviderConfig rag,
                                      AiProviderConfig chroma,
                                      AiProviderConfig asr) {
            return new EffectiveAiConfig(rag != null, llm != null, embedding != null, chroma != null,
                    asr != null,
                    asr == null ? null : asr.getBaseUrl(),
                    asr == null ? null : asr.getModel(),
                    asr == null ? null : asr.getApiKey(),
                    properties);
        }
    }
}
