package com.kestrelprep.kestrelprep_backend.dto;

public class LoginResponse {

    private String token;
    private String refreshToken;
    private String tokenType = "Bearer";
    private long expiresIn = 900L; // 15 minutes
    private AuthResponse user;

    public LoginResponse() {
    }

    public LoginResponse(String token, AuthResponse user) {
        this.token = token;
        this.user = user;
    }

    public LoginResponse(String token, String refreshToken, AuthResponse user) {
        this.token = token;
        this.refreshToken = refreshToken;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public long getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(long expiresIn) {
        this.expiresIn = expiresIn;
    }

    public AuthResponse getUser() {
        return user;
    }

    public void setUser(AuthResponse user) {
        this.user = user;
    }
}