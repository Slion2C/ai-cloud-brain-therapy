package com.cloudbrain.config;

import com.cloudbrain.common.security.ApiCryptoService;
import com.cloudbrain.common.security.DataIntegrityService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class EncryptedApiFilterTest {

    private static final String SECRET = "unit-test-api-encryption-secret";

    private ApiCryptoService crypto;
    private EncryptedApiFilter filter;

    @BeforeEach
    void setUp() {
        AuthProperties properties = new AuthProperties();
        properties.setApiEncryptionSecret(SECRET);
        filter = new EncryptedApiFilter(properties);
        crypto = new ApiCryptoService(SECRET);
    }

    @Test
    void decryptsRequestAndEncryptsResponseWithIntegrityDigest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/patient/login");
        request.setContentType("application/json");
        request.addHeader(EncryptedApiFilter.HEADER, EncryptedApiFilter.ALGORITHM);
        request.setContent(crypto.encrypt("{\"username\":\"patient001\",\"password\":\"secret\"}")
                .getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] seenBody = new String[1];

        filter.doFilter(request, response, (req, res) -> {
            seenBody[0] = new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":200,\"data\":{\"token\":\"jwt\"}}");
        });

        assertThat(seenBody[0]).isEqualTo("{\"username\":\"patient001\",\"password\":\"secret\"}");
        assertThat(response.getHeader(EncryptedApiFilter.HEADER)).isEqualTo(EncryptedApiFilter.ALGORITHM);
        String plainResponse = "{\"code\":200,\"data\":{\"token\":\"jwt\"}}";
        assertThat(response.getHeader(EncryptedApiFilter.INTEGRITY_HEADER))
                .isEqualTo(DataIntegrityService.md5Hex(plainResponse));
        assertThat(crypto.decrypt(response.getContentAsString())).isEqualTo(plainResponse);
        assertThat(response.getContentAsString()).doesNotContain("token");
    }

    @Test
    void plaintextRequestStillPassesThroughWhenHeaderIsAbsent() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/patient/login");
        request.setContent("{\"username\":\"u\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] seenBody = new String[1];

        filter.doFilter(request, response, (req, res) -> {
            seenBody[0] = new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            res.getWriter().write("plain-response");
        });

        assertThat(seenBody[0]).isEqualTo("{\"username\":\"u\"}");
        assertThat(response.getContentAsString()).isEqualTo("plain-response");
        assertThat(response.getHeader(EncryptedApiFilter.HEADER)).isNull();
    }

    @Test
    void rejectsTamperedEncryptedRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/patient/login");
        request.addHeader(EncryptedApiFilter.HEADER, EncryptedApiFilter.ALGORITHM);
        request.setContent("not-a-valid-cipher".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] chainCalled = {false};

        filter.doFilter(request, response, (req, res) -> chainCalled[0] = true);

        assertThat(chainCalled[0]).isFalse();
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("请求报文解密失败");
    }

    @Test
    void rejectsUnsupportedEncryptionAlgorithm() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/patient/login");
        request.addHeader(EncryptedApiFilter.HEADER, "DES");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            throw new AssertionError("chain must not be called");
        });

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("不支持的接口加密算法");
    }

    @Test
    void ignoresProtectedPathWhenHeaderNotEncryptedOrPathNotSelected() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/doctor/list");
        request.addHeader(EncryptedApiFilter.HEADER, EncryptedApiFilter.ALGORITHM);
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] chainCalled = {false};

        filter.doFilter(request, response, (req, res) -> {
            chainCalled[0] = true;
            res.getWriter().write("ok");
        });

        assertThat(chainCalled[0]).isTrue();
        assertThat(response.getContentAsString()).isEqualTo("ok");
    }
}
