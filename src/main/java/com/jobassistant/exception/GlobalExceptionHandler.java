package com.jobassistant.exception;

import com.jobassistant.filter.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleConcurrentEdit(org.springframework.orm.ObjectOptimisticLockingFailureException ex, HttpServletRequest request) {
        return buildErrorResponse(new IllegalArgumentException("This document changed in another session. Reopen the latest version before saving."), HttpStatus.CONFLICT, request);
    }

    @ExceptionHandler(CustomException.class)
    public ResponseEntity<ErrorResponse> handleCustomException(CustomException ex, HttpServletRequest request) {
        logger.warn("Business Exception Occurred: {}", ex.getMessage());
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleAllExceptions(Exception ex, HttpServletRequest request) {
        logger.error("Unexpected Exception Occurred", ex);
        return buildErrorResponse(new Exception("An unexpected server error occurred. Contact support with the correlation ID."), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }
    @ExceptionHandler(java.util.concurrent.RejectedExecutionException.class)
    public ResponseEntity<ErrorResponse> handleBusy(java.util.concurrent.RejectedExecutionException ex,HttpServletRequest request){
        return buildErrorResponse(new Exception("This service is busy. Please retry shortly."),HttpStatus.SERVICE_UNAVAILABLE,request);
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleConflict(Exception ex, HttpServletRequest request) {
        return buildErrorResponse(new Exception("This action conflicts with an existing or referenced record."), HttpStatus.CONFLICT, request);
    }
    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleMalformed(Exception ex, HttpServletRequest request) {
        return buildErrorResponse(new Exception("Invalid request format."), HttpStatus.BAD_REQUEST, request);
    }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleDenied(Exception ex, HttpServletRequest request) {
        return buildErrorResponse(new Exception("This action is not permitted."), HttpStatus.FORBIDDEN, request);
    }

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(org.springframework.web.bind.MethodArgumentNotValidException ex, HttpServletRequest request) {
        String message=ex.getBindingResult().getFieldErrors().stream().map(error -> error.getField()+": "+error.getDefaultMessage()).collect(java.util.stream.Collectors.joining("; "));
        return buildErrorResponse(new IllegalArgumentException(message),HttpStatus.BAD_REQUEST,request);
    }
    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(org.springframework.security.core.AuthenticationException ex,HttpServletRequest request) {
        return buildErrorResponse(new IllegalArgumentException("Email or password is incorrect"),HttpStatus.UNAUTHORIZED,request);
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleStatusException(
            org.springframework.web.server.ResponseStatusException ex, HttpServletRequest request) {
        return buildErrorResponse(new IllegalArgumentException(ex.getReason()==null?"This request could not be completed.":ex.getReason()), HttpStatus.valueOf(ex.getStatusCode().value()), request);
    }

    private ResponseEntity<ErrorResponse> buildErrorResponse(Exception ex, HttpStatus status, HttpServletRequest request) {
        String correlationId = MDC.get(CorrelationIdFilter.CORRELATION_ID_LOG_VAR);

        ErrorResponse errorResponse = ErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(ex.getMessage())
                .path(request.getRequestURI())
                .correlationId(correlationId)
                .build();

        return new ResponseEntity<>(errorResponse, status);
    }
}
