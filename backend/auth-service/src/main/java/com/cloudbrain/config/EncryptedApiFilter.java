package com.cloudbrain.config;

import com.cloudbrain.common.security.ApiCryptoService;
import com.cloudbrain.common.security.DataIntegrityService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Optional AES-GCM envelope for sensitive auth API requests and responses.
 *
 * <p>Clients opt in by sending {@code X-Api-Encrypted: AES-GCM} and a Base64
 * encrypted JSON body. The filter decrypts the request before Spring MVC binds
 * it and encrypts the JSON response; an {@code X-Content-MD5} header carries
 * the MD5 digest of the plaintext response for integrity verification only.
 * Plaintext requests continue to work for local development and existing
 * clients; production should terminate TLS at the gateway in all cases.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class EncryptedApiFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Api-Encrypted";
    public static final String ALGORITHM = "AES-GCM";
    public static final String INTEGRITY_HEADER = "X-Content-MD5";

    private static final Set<String> PROTECTED_PATHS = Set.of(
            "/api/patient/login",
            "/api/patient/register",
            "/api/doctor/login",
            "/api/admin/login",
            "/api/patient/info",
            "/api/patient/account-security",
            "/api/patient/account-credentials"
    );

    private final ApiCryptoService cryptoService;

    /**
     * Spring 6 uses this constructor. The package-private {@link ApiCryptoService}
     * constructor is for tests; without {@code @Autowired} startup looks for a missing
     * default constructor.
     */
    @Autowired
    public EncryptedApiFilter(AuthProperties properties) {
        String secret = properties.getApiEncryptionSecret();
        this.cryptoService = secret == null || secret.isBlank() ? null : new ApiCryptoService(secret);
    }

    EncryptedApiFilter(ApiCryptoService cryptoService) {
        this.cryptoService = cryptoService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String encryptionHeader = request.getHeader(HEADER);
        if (!PROTECTED_PATHS.contains(path) || encryptionHeader == null || encryptionHeader.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!ALGORITHM.equalsIgnoreCase(encryptionHeader.trim())) {
            writeError(response, 400, "不支持的接口加密算法");
            return;
        }
        if (cryptoService == null) {
            writeError(response, 503, "接口加密未配置");
            return;
        }

        String plaintextRequest;
        try {
            byte[] encryptedBody = request.getInputStream().readAllBytes();
            plaintextRequest = cryptoService.decrypt(new String(encryptedBody, StandardCharsets.UTF_8));
        } catch (Exception exception) {
            writeError(response, 400, "请求报文解密失败");
            return;
        }

        HttpServletRequest decryptedRequest = new DecryptedRequestWrapper(request,
                plaintextRequest.getBytes(StandardCharsets.UTF_8));
        CachedResponseWrapper cachedResponse = new CachedResponseWrapper(response);
        filterChain.doFilter(decryptedRequest, cachedResponse);

        byte[] plaintextResponse = cachedResponse.getCapturedBody();
        String encryptedResponse = cryptoService.encrypt(
                new String(plaintextResponse, StandardCharsets.UTF_8));
        byte[] responseBytes = encryptedResponse.getBytes(StandardCharsets.UTF_8);

        response.setHeader(HEADER, ALGORITHM);
        response.setHeader(INTEGRITY_HEADER, DataIntegrityService.md5Hex(plaintextResponse));
        response.setContentType("text/plain;charset=UTF-8");
        response.setContentLength(responseBytes.length);
        response.getOutputStream().write(responseBytes);
        response.getOutputStream().flush();
    }

    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        response.getWriter().write("{\"code\":" + status + ",\"message\":\"" + message + "\",\"data\":null}");
        response.getWriter().flush();
    }

    private static final class DecryptedRequestWrapper extends HttpServletRequestWrapper {
        private final byte[] body;

        private DecryptedRequestWrapper(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    // Synchronous filter path; async listeners are not used here.
                }

                @Override
                public int read() {
                    return input.read();
                }

                @Override
                public int read(byte[] buffer, int offset, int length) {
                    return input.read(buffer, offset, length);
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }
    }

    private static final class CachedResponseWrapper extends HttpServletResponseWrapper {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private final ServletOutputStream outputStream = new ServletOutputStream() {
            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(WriteListener writeListener) {
                // Synchronous filter path; async listeners are not used here.
            }

            @Override
            public void write(int value) {
                buffer.write(value);
            }

            @Override
            public void write(byte[] bytes, int offset, int length) {
                buffer.write(bytes, offset, length);
            }
        };
        private PrintWriter writer;

        private CachedResponseWrapper(HttpServletResponse response) {
            super(response);
        }

        @Override
        public ServletOutputStream getOutputStream() {
            return outputStream;
        }

        @Override
        public PrintWriter getWriter() {
            if (writer == null) {
                writer = new PrintWriter(new OutputStreamWriter(buffer, StandardCharsets.UTF_8), true);
            }
            return writer;
        }

        @Override
        public void flushBuffer() {
            if (writer != null) {
                writer.flush();
            }
        }

        @Override
        public void resetBuffer() {
            buffer.reset();
        }

        private byte[] getCapturedBody() {
            if (writer != null) {
                writer.flush();
            }
            return buffer.toByteArray();
        }
    }
}
