package com.kestrelprep.kestrelprep_backend.dto;

public class ResetPasswordRequest {

    private String token;
    private String password;
    private String newPassword;

    public ResetPasswordRequest() {
    }

    public ResetPasswordRequest(String token, String password) {
        this.token = token;
        this.password = password;
        this.newPassword = password;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getPassword() {
        return (newPassword != null && !newPassword.isBlank()) ? newPassword : password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getNewPassword() {
        return (newPassword != null && !newPassword.isBlank()) ? newPassword : password;
    }

    public void setNewPassword(String newPassword) {
        this.newPassword = newPassword;
    }
}
