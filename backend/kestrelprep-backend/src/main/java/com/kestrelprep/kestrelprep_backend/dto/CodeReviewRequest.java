package com.kestrelprep.kestrelprep_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CodeReviewRequest {

    @Size(max = 80)
    private String role;

    @Size(max = 4000)
    private String question;

    @Size(max = 64)
    private String language;

    @NotBlank(message = "Code cannot be empty.")
    @Size(max = 80000)
    private String code;

    public CodeReviewRequest() {
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }
}
