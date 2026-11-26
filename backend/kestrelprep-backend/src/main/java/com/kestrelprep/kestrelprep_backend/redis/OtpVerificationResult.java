package com.kestrelprep.kestrelprep_backend.redis;

public class OtpVerificationResult {

    public enum Status {
        SUCCESS,
        INVALID_OTP,
        EXPIRED_OR_NOT_FOUND,
        LOCKED_OUT
    }

    private final Status status;
    private final String message;
    private final int remainingAttempts;

    public OtpVerificationResult(Status status, String message, int remainingAttempts) {
        this.status = status;
        this.message = message;
        this.remainingAttempts = remainingAttempts;
    }

    public static OtpVerificationResult success() {
        return new OtpVerificationResult(Status.SUCCESS, "OTP verified successfully.", 5);
    }

    public static OtpVerificationResult invalid(int remainingAttempts) {
        return new OtpVerificationResult(
                Status.INVALID_OTP,
                "Invalid verification code. " + remainingAttempts + " attempt(s) remaining.",
                remainingAttempts
        );
    }

    public static OtpVerificationResult expired() {
        return new OtpVerificationResult(
                Status.EXPIRED_OR_NOT_FOUND,
                "Verification code has expired or does not exist. Please request a new code.",
                0
        );
    }

    public static OtpVerificationResult lockedOut(long remainingSeconds) {
        long minutes = (remainingSeconds + 59) / 60;
        return new OtpVerificationResult(
                Status.LOCKED_OUT,
                "Too many failed attempts. Account verification is locked for " + minutes + " minute(s).",
                0
        );
    }

    public Status getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    public int getRemainingAttempts() {
        return remainingAttempts;
    }

    public boolean isSuccess() {
        return status == Status.SUCCESS;
    }
}
