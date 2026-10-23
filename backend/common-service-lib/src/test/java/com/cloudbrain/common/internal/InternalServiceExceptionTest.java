package com.cloudbrain.common.internal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("InternalServiceException unit tests")
class InternalServiceExceptionTest {

    @Test
    @DisplayName("single-arg constructor sets the message")
    void singleArgConstructor_setsMessage() {
        InternalServiceException exception = new InternalServiceException("service unavailable");
        assertThat(exception.getMessage()).isEqualTo("service unavailable");
        assertThat(exception.getCause()).isNull();
    }

    @Test
    @DisplayName("two-arg constructor sets message and cause")
    void twoArgConstructor_setsMessageAndCause() {
        Throwable cause = new RuntimeException("connection timeout");
        InternalServiceException exception = new InternalServiceException("service unavailable", cause);
        assertThat(exception.getMessage()).isEqualTo("service unavailable");
        assertThat(exception.getCause()).isSameAs(cause);
    }

    @Test
    @DisplayName("single-arg constructor with null message stores null")
    void singleArgConstructor_nullMessage() {
        InternalServiceException exception = new InternalServiceException(null);
        assertThat(exception.getMessage()).isNull();
    }

    @Test
    @DisplayName("two-arg constructor with null cause stores null cause")
    void twoArgConstructor_nullCause() {
        InternalServiceException exception = new InternalServiceException("message", null);
        assertThat(exception.getMessage()).isEqualTo("message");
        assertThat(exception.getCause()).isNull();
    }

    @Test
    @DisplayName("two-arg constructor with null message stores null message")
    void twoArgConstructor_nullMessage() {
        Throwable cause = new RuntimeException("cause");
        InternalServiceException exception = new InternalServiceException(null, cause);
        assertThat(exception.getMessage()).isNull();
        assertThat(exception.getCause()).isSameAs(cause);
    }

    @Test
    @DisplayName("exception is a RuntimeException")
    void exceptionIsRuntimeException() {
        InternalServiceException exception = new InternalServiceException("test");
        assertThat(exception).isInstanceOf(RuntimeException.class);
    }
}
