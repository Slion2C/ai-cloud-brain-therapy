package com.cloudbrain.common.internal;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = InternalServiceAutoConfiguration.class)
@ConditionalOnClass(name = "jakarta.servlet.Filter")
@ConditionalOnWebApplication(type = Type.SERVLET)
public class InternalServiceServletAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public InternalSignatureAuthenticationFilter internalSignatureAuthenticationFilter(
            InternalServiceProperties properties,
            InternalSignatureService signatureService) {
        return new InternalSignatureAuthenticationFilter(properties, signatureService);
    }
}
