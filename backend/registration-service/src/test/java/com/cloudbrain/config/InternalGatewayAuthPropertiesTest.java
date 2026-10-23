package com.cloudbrain.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Regression test for the {@code cloudbrain.internal-auth} configuration binding.
 *
 * <p>The key coverage is {@link #realApplicationYmlFirstDocumentBindsSecretAndResolvesRedisHost()}:
 * it loads the real {@code application.yml} (first document) from the classpath, so a future
 * regression that writes the old keys ({@code secret}/{@code service-name}/{@code max-skew-seconds})
 * or drops the Redis host/port configuration is caught even though the unit tests pass.</p>
 */
class InternalGatewayAuthPropertiesTest {

    /** The in-code default secret the filter silently used before the binding fix. */
    private static final String OLD_DEFAULT_SECRET = "cloudbrain-demo-internal-secret-please-change";

    private static final String NON_DEFAULT_SECRET = "my-custom-secret";

    @Configuration
    @EnableConfigurationProperties(InternalGatewayAuthProperties.class)
    static class EnableProperties {
    }

    @Test
    void realApplicationYmlFirstDocumentBindsSecretAndResolvesRedisHost() {
        applicationYmlContextRunner(NON_DEFAULT_SECRET).run(context -> {
            InternalGatewayAuthProperties props = context.getBean(InternalGatewayAuthProperties.class);

            assertThat(props.isEnabled()).isTrue();
            assertThat(props.getTrustedServiceName()).isEqualTo("gateway-service");
            assertThat(props.getSharedSecret()).isEqualTo(NON_DEFAULT_SECRET);
            assertThat(props.getTimestampToleranceSeconds()).isEqualTo(300L);

            assertThat(context.getEnvironment().getProperty("spring.data.redis.host")).isEqualTo("redis");
            assertThat(context.getEnvironment().getProperty("spring.data.redis.port")).isEqualTo("6379");
        });
    }

    @Test
    void filterRejectsOldDefaultSecretAndAcceptsBoundSecret() throws Exception {
        InternalGatewayAuthProperties[] holder = new InternalGatewayAuthProperties[1];
        applicationYmlContextRunner(NON_DEFAULT_SECRET)
                .run(context -> holder[0] = context.getBean(InternalGatewayAuthProperties.class));

        InternalGatewayAuthenticationFilter filter = new InternalGatewayAuthenticationFilter(holder[0]);

        assertOutcome(filter, NON_DEFAULT_SECRET, 200, true);
        assertOutcome(filter, OLD_DEFAULT_SECRET, 403, false);
    }

    private static ApplicationContextRunner applicationYmlContextRunner(String secret) {
        return new ApplicationContextRunner()
                .withInitializer(context -> context.getEnvironment().getPropertySources()
                        .addLast(loadFirstYamlDocument("application.yml")))
                .withUserConfiguration(EnableProperties.class)
                .withPropertyValues(
                        "INTERNAL_AUTH_ENABLED=true",
                        "INTERNAL_AUTH_SECRET=" + secret,
                        "REDIS_HOST=redis");
    }

    private static PropertySource<?> loadFirstYamlDocument(String resourcePath) {
        try {
            List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                    .load(resourcePath, new ClassPathResource(resourcePath));
            assertThat(sources).isNotEmpty();
            return sources.get(0);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load " + resourcePath, ex);
        }
    }

    private static void assertOutcome(InternalGatewayAuthenticationFilter filter,
                                      String secret,
                                      int expectedStatus,
                                      boolean expectedChainInvoked) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/doctor/list");
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        request.addHeader("X-Internal-Service", "gateway-service");
        request.addHeader("X-Internal-Timestamp", timestamp);
        request.addHeader("X-Internal-Signature", hmac(secret, payload("GET", "/api/doctor/list", timestamp)));

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(expectedStatus);
        if (expectedChainInvoked) {
            assertThat(chain.getRequest()).isNotNull();
        } else {
            assertThat(chain.getRequest()).isNull();
        }
    }

    private static String payload(String method, String path, String timestamp) {
        return method + "\n" + path + "\n" + timestamp;
    }

    private static String hmac(String secret, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
