package com.kestrelprep.kestrelprep_backend.dto;

public class InterviewQuestionRequest {

    private String role;
    private String difficulty;
    private String type;

    public InterviewQuestionRequest() {
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }
}