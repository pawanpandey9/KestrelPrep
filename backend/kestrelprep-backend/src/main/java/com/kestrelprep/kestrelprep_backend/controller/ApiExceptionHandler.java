package com.kestrelprep.kestrelprep_backend.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import com.kestrelprep.kestrelprep_backend.dto.ApiResponse;
import com.kestrelprep.kestrelprep_backend.exception.EmailNotVerifiedException;
import com.kestrelprep.kestrelprep_backend.redis.RateLimitExceededException;
import com.kestrelprep.kestrelprep_backend.redis.RateLimitUnavailableException;
import com.kestrelprep.kestrelprep_backend.util.EmailUtils;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(EmailNotVerifiedException.class)
    public ResponseEntity<ApiResponse<Object>> handleEmailNotVerified(EmailNotVerifiedException ex) {
        log.warn("Login attempt for unverified email: {}", EmailUtils.maskEmail(ex.getEmail()));
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.success(
                        ex.getMessage(),
                        Map.of("email", ex.getEmail(), "unverified", true)
                ));
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleRateLimitExceeded(RateLimitExceededException ex) {
        log.warn("Rate limit exceeded: {}", ex.getReason());
        String reason = ex.getReason() != null ? ex.getReason() : "Too many requests. Please try again later.";
        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .header(org.springframework.http.HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(ApiResponse.error(reason));
    }

    @ExceptionHandler(RateLimitUnavailableException.class)
    public ResponseEntity<ApiResponse<Void>> handleRateLimitUnavailable(RateLimitUnavailableException ex) {
        log.error("Rate limiter unavailable: {}", ex.getReason());
        String reason = ex.getReason() != null ? ex.getReason() : "Service temporarily unavailable. Please try again later.";
        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.error(reason));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handleResponseStatus(ResponseStatusException ex) {
        log.warn("API returned status {}: {}", ex.getStatusCode(), ex.getReason());
        String reason = ex.getReason() != null ? ex.getReason() : "Request could not be processed.";
        return ResponseEntity
                .status(ex.getStatusCode())
                .body(ApiResponse.error(reason));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneralException(Exception ex) {
        log.error("Internal application error: {}", ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("An unexpected error occurred. Please try again later."));
    }
}
