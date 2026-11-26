package com.kestrelprep.kestrelprep_backend.dto;

public class AuthResponse {

    private String id;
    private String name;
    private String email;
    private String targetRole;
    private String role;

    public AuthResponse(
            String id,
            String name,
            String email,
            String targetRole,
            String role
    ) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.targetRole = targetRole;
        this.role = role;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getTargetRole() {
        return targetRole;
    }

    public String getRole() {
        return role;
    }
}