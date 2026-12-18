package com.cloudbrain.common;


import com.cloudbrain.common.security.SensitiveDataRedactor;
import com.cloudbrain.common.internal.InternalServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleBusiness(BusinessException exception) {
        return Result.fail(exception.getCode(), SensitiveDataRedactor.redact(exception.getMessage()));
    }

    @ExceptionHandler(InternalServiceException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public Result<Void> handleInternalService(InternalServiceException exception) {
        log.warn("Internal service call failed: {}", SensitiveDataRedactor.redact(exception.getMessage()));
        return Result.fail(502, "内部服务调用失败：" + SensitiveDataRedactor.redact(exception.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleValidation(MethodArgumentNotValidException exception) {
        FieldError fieldError = exception.getBindingResult().getFieldError();
        String message = fieldError == null ? "请求参数错误" : SensitiveDataRedactor.redact(fieldError.getDefaultMessage());
        return Result.fail(400, message);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return Result.fail(400, "请求参数格式错误：" + SensitiveDataRedactor.redact(exception.getName()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> handleUnreadableMessage(HttpMessageNotReadableException exception) {
        return Result.fail(400, "请求体格式错误");
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleUnexpected(Exception exception) {
        log.error("Unexpected prescription-service error: type={}, message={}", exception.getClass().getName(), SensitiveDataRedactor.redact(exception.getMessage()));
        return Result.fail(500, "系统异常");
    }
}
