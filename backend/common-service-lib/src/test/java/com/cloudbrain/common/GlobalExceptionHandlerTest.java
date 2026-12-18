package com.cloudbrain.common;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("GlobalExceptionHandler unit tests")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;

    @Mock
    private BindingResult bindingResult;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
    }

    @Test
    @DisplayName("handleBusiness returns fail Result with BusinessException code and message")
    void handleBusiness() {
        BusinessException exception = new BusinessException(400, "bad request");
        Result<Void> result = handler.handleBusiness(exception);
        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).isEqualTo("bad request");
        assertThat(result.data()).isNull();
    }

    @Test
    @DisplayName("handleBusiness preserves custom business code")
    void handleBusiness_customCode() {
        BusinessException exception = new BusinessException(403, "forbidden");
        Result<Void> result = handler.handleBusiness(exception);
        assertThat(result.code()).isEqualTo(403);
        assertThat(result.message()).isEqualTo("forbidden");
    }

    @Test
    @DisplayName("handleBusiness with single-arg constructor uses 400 code")
    void handleBusiness_singleArgConstructor() {
        BusinessException exception = new BusinessException("business error");
        Result<Void> result = handler.handleBusiness(exception);
        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).isEqualTo("business error");
    }

    @Test
    @DisplayName("handleBusiness redacts sensitive identifiers from error responses")
    void handleBusiness_redactsSensitiveMessage() {
        BusinessException exception = new BusinessException("患者手机号 13800138000 身份证 11010119900307123X 校验失败");
        Result<Void> result = handler.handleBusiness(exception);
        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).doesNotContain("13800138000", "11010119900307123X")
                .contains("[电话已隐去]", "[身份证号已隐去]");
    }

    @Test
    @DisplayName("handleValidation returns fail with field error message")
    void handleValidation() {
        FieldError fieldError = new FieldError("obj", "name", "name must not be empty");
        when(bindingResult.getFieldError()).thenReturn(fieldError);

        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(null, bindingResult);
        Result<Void> result = handler.handleValidation(exception);
        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).isEqualTo("name must not be empty");
    }

    @Test
    @DisplayName("handleValidation returns default message when no field error")
    void handleValidation_noFieldError() {
        when(bindingResult.getFieldError()).thenReturn(null);

        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(null, bindingResult);
        Result<Void> result = handler.handleValidation(exception);
        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).isEqualTo("请求参数错误");
    }

    @Test
    @DisplayName("handleTypeMismatch returns fail with parameter name in message")
    void handleTypeMismatch() {
        MethodArgumentTypeMismatchException exception =
                new MethodArgumentTypeMismatchException("abc", Integer.class, "age", null, null);
        Result<Void> result = handler.handleTypeMismatch(exception);
        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).contains("age");
    }

    @Test
    @DisplayName("handleUnreadableMessage returns 400 fail")
    void handleUnreadableMessage() {
        HttpMessageNotReadableException exception =
                new HttpMessageNotReadableException("request body is malformed");
        Result<Void> result = handler.handleUnreadableMessage(exception);
        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).isEqualTo("请求体格式错误");
    }

    @Test
    @DisplayName("handleUnexpected returns 500 fail")
    void handleUnexpected() {
        Exception exception = new RuntimeException("unexpected error");
        Result<Void> result = handler.handleUnexpected(exception);
        assertThat(result.code()).isEqualTo(500);
        assertThat(result.message()).isEqualTo("系统异常");
    }
}
