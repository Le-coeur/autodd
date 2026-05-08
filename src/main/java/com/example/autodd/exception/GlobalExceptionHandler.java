package com.example.autodd.exception;

import com.example.autodd.common.ApiResult;
import com.example.autodd.common.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handle @Valid / @Validated validation errors on @RequestBody
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResult<Void> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        log.warn("[GlobalExceptionHandler] Validation failed: {}", message);
        return ApiResult.error(ResultCode.PARAM_ERROR, message);
    }

    /**
     * Handle @Valid validation errors on method parameters (e.g., @RequestParam, @PathVariable)
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ApiResult<Void> handleConstraintViolation(ConstraintViolationException e) {
        String message = e.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.joining("; "));
        log.warn("[GlobalExceptionHandler] Constraint violation: {}", message);
        return ApiResult.error(ResultCode.PARAM_ERROR, message);
    }

    /**
     * Handle binding errors (e.g., type mismatch)
     */
    @ExceptionHandler(BindException.class)
    public ApiResult<Void> handleBindException(BindException e) {
        String message = e.getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("[GlobalExceptionHandler] Bind error: {}", message);
        return ApiResult.error(ResultCode.PARAM_ERROR, message);
    }

    /**
     * Handle custom business exceptions
     */
    @ExceptionHandler(BusinessException.class)
    public ApiResult<Void> handleBusinessException(BusinessException e) {
        log.warn("[GlobalExceptionHandler] Business exception: {}", e.getMessage());
        return ApiResult.error(e.getResultCode(), e.getMessage());
    }

    /**
     * Catch-all for unexpected exceptions
     */
    @ExceptionHandler(Exception.class)
    public ApiResult<Void> handleException(Exception e) {
        log.error("[GlobalExceptionHandler] Unexpected error", e);
        return ApiResult.error(ResultCode.INTERNAL_SERVER_ERROR, "System error, please try again later");
    }
}
