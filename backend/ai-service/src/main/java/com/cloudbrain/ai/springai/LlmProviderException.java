package com.cloudbrain.ai.springai;

public class LlmProviderException extends RuntimeException {

    public enum Kind {
        AUTHENTICATION,
        RATE_LIMIT,
        NETWORK,
        TIMEOUT,
        HTTP,
        RESPONSE_FORMAT,
        EMPTY_RESPONSE
    }

    private final Kind kind;

    public LlmProviderException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public LlmProviderException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }
}
