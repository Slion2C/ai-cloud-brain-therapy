package com.cloudbrain.common.internal;

import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties({
        InternalServiceProperties.class,
        InternalServiceEndpointsProperties.class,
        InternalMtlsProperties.class
})
public class InternalServiceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public InternalSignatureService internalSignatureService(InternalServiceProperties properties) {
        return new InternalSignatureService(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public InternalRequestInterceptor internalRequestInterceptor(InternalServiceProperties properties,
                                                                InternalSignatureService signatureService) {
        return new InternalRequestInterceptor(properties, signatureService);
    }

    @Bean
    @ConditionalOnMissingBean
    public InternalMtlsRequestFactoryProvider internalMtlsRequestFactoryProvider(InternalMtlsProperties properties) {
        return new InternalMtlsRequestFactoryProvider(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public RestClient.Builder internalRestClientBuilder(ObjectMapper objectMapper) {
        return RestClient.builder()
                .messageConverters(converters -> {
                    converters.removeIf(MappingJackson2HttpMessageConverter.class::isInstance);
                    converters.add(new MappingJackson2HttpMessageConverter(objectMapper));
                });
    }

    @Bean
    @ConditionalOnMissingBean
    public InternalRestClientFactory internalRestClientFactory(RestClient.Builder builder,
                                                              InternalRequestInterceptor interceptor,
                                                              InternalMtlsRequestFactoryProvider mtlsRequestFactoryProvider) {
        return new InternalRestClientFactory(builder, interceptor, mtlsRequestFactoryProvider);
    }

    @Bean
    @ConditionalOnMissingBean
    public AuthInternalClient authInternalClient(InternalRestClientFactory restClientFactory,
                                                InternalServiceEndpointsProperties endpoints) {
        return new AuthInternalClient(restClientFactory, endpoints);
    }

    @Bean
    @ConditionalOnMissingBean
    public RegistrationInternalClient registrationInternalClient(InternalRestClientFactory restClientFactory,
                                                                InternalServiceEndpointsProperties endpoints) {
        return new RegistrationInternalClient(restClientFactory, endpoints);
    }

    @Bean
    @ConditionalOnMissingBean
    public OutpatientInternalClient outpatientInternalClient(InternalRestClientFactory restClientFactory,
                                                            InternalServiceEndpointsProperties endpoints) {
        return new OutpatientInternalClient(restClientFactory, endpoints);
    }

    @Bean
    @ConditionalOnMissingBean
    public PrescriptionInternalClient prescriptionInternalClient(InternalRestClientFactory restClientFactory,
                                                                InternalServiceEndpointsProperties endpoints) {
        return new PrescriptionInternalClient(restClientFactory, endpoints);
    }

    @Bean
    @ConditionalOnMissingBean
    public InspectionInternalClient inspectionInternalClient(InternalRestClientFactory restClientFactory,
                                                            InternalServiceEndpointsProperties endpoints) {
        return new InspectionInternalClient(restClientFactory, endpoints);
    }

    @Bean
    @ConditionalOnMissingBean
    public AiInternalClient aiInternalClient(InternalRestClientFactory restClientFactory,
                                            InternalServiceEndpointsProperties endpoints) {
        return new AiInternalClient(restClientFactory, endpoints);
    }

    @Bean
    @ConditionalOnMissingBean
    public NotificationInternalClient notificationInternalClient(InternalRestClientFactory restClientFactory,
                                                                InternalServiceEndpointsProperties endpoints) {
        return new NotificationInternalClient(restClientFactory, endpoints);
    }
}
