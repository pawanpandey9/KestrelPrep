package com.kestrelprep.kestrelprep_backend.dto;

public class SignupRequest {

    private String name;
    private String username;
    private String email;
    private String password;
    private String targetRole;

    public SignupRequest() {
    }

    public SignupRequest(String name, String email, String password, String targetRole) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.targetRole = targetRole;
    }

    public SignupRequest(String email, String password) {
        this.name = "Student";
        this.email = email;
        this.password = password;
        this.targetRole = "Software Engineer";
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getTargetRole() {
        return targetRole;
    }

    public void setTargetRole(String targetRole) {
        this.targetRole = targetRole;
    }
}
