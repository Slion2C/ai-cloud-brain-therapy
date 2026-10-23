package com.cloudbrain.ai.prompt.service;

import com.cloudbrain.ai.prompt.repository.AiPromptTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiPromptTemplateService {

    private final AiPromptTemplateRepository repository;

    public AiPromptTemplateService(AiPromptTemplateRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public String getTemplateOrDefault(String scene, String defaultTemplate) {
        return repository.findBySceneAndEnabledTrue(scene)
                .map(template -> template.getTemplateContent() == null ? "" : template.getTemplateContent().trim())
                .filter(content -> !content.isBlank())
                .orElse(defaultTemplate);
    }
}
