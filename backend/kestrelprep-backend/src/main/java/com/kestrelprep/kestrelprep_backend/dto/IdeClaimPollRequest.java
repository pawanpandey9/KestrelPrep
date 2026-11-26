package com.kestrelprep.kestrelprep_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class IdeClaimPollRequest {

    @NotBlank
    @Size(max = 128)
    private String claimToken;

    public IdeClaimPollRequest() {
    }

    public String getClaimToken() {
        return claimToken;
    }

    public void setClaimToken(String claimToken) {
        this.claimToken = claimToken;
    }
}
