package com.kestrelprep.kestrelprep_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class IdeClaimRequest {

    @NotBlank
    @Size(min = 6, max = 12)
    private String pairingCode;

    @Size(max = 80)
    private String deviceName;

    public IdeClaimRequest() {
    }

    public String getPairingCode() {
        return pairingCode;
    }

    public void setPairingCode(String pairingCode) {
        this.pairingCode = pairingCode;
    }

    public String getDeviceName() {
        return deviceName;
    }

    public void setDeviceName(String deviceName) {
        this.deviceName = deviceName;
    }
}
