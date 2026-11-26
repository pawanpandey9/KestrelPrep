package com.kestrelprep.kestrelprep_backend.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.kestrelprep.kestrelprep_backend.dto.ApiResponse;
import com.kestrelprep.kestrelprep_backend.dto.ForgotPasswordRequest;
import com.kestrelprep.kestrelprep_backend.dto.LoginRequest;
import com.kestrelprep.kestrelprep_backend.dto.LoginResponse;
import com.kestrelprep.kestrelprep_backend.dto.ResendOtpRequest;
import com.kestrelprep.kestrelprep_backend.dto.ResetPasswordRequest;
import com.kestrelprep.kestrelprep_backend.dto.SignupRequest;
import com.kestrelprep.kestrelprep_backend.dto.TokenRefreshRequest;
import com.kestrelprep.kestrelprep_backend.dto.VerifyOtpRequest;
import com.kestrelprep.kestrelprep_backend.security.ClientIpResolver;
import com.kestrelprep.kestrelprep_backend.service.AuthService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final ClientIpResolver clientIpResolver;

    public AuthController(AuthService authService, ClientIpResolver clientIpResolver) {
        this.authService = authService;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<Void>> signup(
            @RequestBody SignupRequest request,
            HttpServletRequest servletRequest
    ) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        return ResponseEntity.ok(authService.signup(request, clientIp));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<Void>> verifyOtp(
            @RequestBody VerifyOtpRequest request
    ) {
        return ResponseEntity.ok(authService.verifyOtp(request));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<ApiResponse<Void>> resendOtp(
            @RequestBody ResendOtpRequest request
    ) {
        return ResponseEntity.ok(authService.resendOtp(request != null ? request.getEmail() : null));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @RequestBody LoginRequest request,
            @RequestHeader(value = "User-Agent", required = false) String userAgent,
            HttpServletRequest servletRequest
    ) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        return ResponseEntity.ok(
                authService.login(
                        request != null ? request.getEmail() : null,
                        request != null ? request.getPassword() : null,
                        clientIp,
                        userAgent
                )
        );
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refreshToken(
            @RequestBody TokenRefreshRequest request,
            @RequestHeader(value = "User-Agent", required = false) String userAgent
    ) {
        return ResponseEntity.ok(
                authService.refreshToken(
                        request != null ? request.getRefreshToken() : null,
                        userAgent
                )
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestBody(required = false) TokenRefreshRequest request
    ) {
        String token = request != null ? request.getRefreshToken() : null;
        return ResponseEntity.ok(authService.logout(token));
    }

    @PostMapping("/logout-all")
    public ResponseEntity<ApiResponse<Void>> logoutAll(
            Authentication authentication
    ) {
        return ResponseEntity.ok(authService.logoutAll(authentication));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @RequestBody ForgotPasswordRequest request,
            HttpServletRequest servletRequest
    ) {
        String clientIp = clientIpResolver.resolveClientIp(servletRequest);
        return ResponseEntity.ok(
                authService.forgotPassword(
                        request != null ? request.getEmail() : null,
                        clientIp
                )
        );
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @RequestBody ResetPasswordRequest request
    ) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    /**
     * Deprecated link-based verification route: routes users to OTP flow.
     */
    @GetMapping("/verify-email")
    public ResponseEntity<ApiResponse<Void>> verifyEmail(
            @RequestParam(required = false) String token
    ) {
        return ResponseEntity.ok(
                ApiResponse.error("Link verification has been replaced with 6-digit OTP verification. Please verify your OTP.")
        );
    }
}
