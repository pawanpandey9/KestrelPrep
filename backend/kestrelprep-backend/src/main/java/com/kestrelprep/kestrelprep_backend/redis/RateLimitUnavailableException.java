package com.kestrelprep.kestrelprep_backend.redis;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Thrown by {@link RateLimitService} when Redis is unavailable and the rate
 * limiter cannot make a safe decision. Fails closed with HTTP 503.
 */
public class RateLimitUnavailableException extends ResponseStatusException {

    public RateLimitUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE,
                "Service is temporarily unavailable. Please try again in a moment.");
    }
}
