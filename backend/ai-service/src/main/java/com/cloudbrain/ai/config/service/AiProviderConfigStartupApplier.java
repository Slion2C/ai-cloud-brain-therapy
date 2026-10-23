package com.cloudbrain.ai.config.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AiProviderConfigStartupApplier implements ApplicationRunner {

    private final AiProviderConfigService aiProviderConfigService;

    public AiProviderConfigStartupApplier(AiProviderConfigService aiProviderConfigService) {
        this.aiProviderConfigService = aiProviderConfigService;
    }

    @Override
    public void run(ApplicationArguments args) {
        aiProviderConfigService.applyPersistedConfigOnStartup();
    }
}
