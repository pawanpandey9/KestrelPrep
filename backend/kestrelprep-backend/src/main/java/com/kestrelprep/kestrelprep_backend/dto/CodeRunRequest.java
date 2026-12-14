package com.kestrelprep.kestrelprep_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CodeRunRequest {

    @NotBlank(message = "Language is required.")
    @Size(max = 32)
    private String language;

    @NotBlank(message = "Code cannot be empty.")
    @Size(max = 80000, message = "Code exceeds maximum allowed size.")
    private String code;

    @Size(max = 10000, message = "Standard input exceeds maximum allowed size.")
    private String stdin;

    public CodeRunRequest() {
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

    public String getStdin() {
        return stdin;
    }

    public void setStdin(String stdin) {
        this.stdin = stdin;
    }
}
