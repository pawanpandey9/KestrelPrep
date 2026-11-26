package com.kestrelprep.kestrelprep_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class TtsRequest {

    @NotBlank
    @Size(max = 4000)
    private String text;

    public TtsRequest() {
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
