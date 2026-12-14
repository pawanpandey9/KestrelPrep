package com.kestrelprep.kestrelprep_backend.dto;

public class AuthResponse {

    private String id;
    private String name;
    private String username;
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
        this(id, name, null, email, targetRole, role);
    }

    public AuthResponse(
            String id,
            String name,
            String username,
            String email,
            String targetRole,
            String role
    ) {
        this.id = id;
        this.name = name;
        this.username = username;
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

    public String getUsername() {
        return username;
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