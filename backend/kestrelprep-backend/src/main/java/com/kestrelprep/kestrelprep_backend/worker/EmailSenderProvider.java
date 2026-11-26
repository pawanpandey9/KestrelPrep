package com.kestrelprep.kestrelprep_backend.worker;

public interface EmailSenderProvider {

    /**
     * Dispatches an email with both HTML and plain-text fallbacks.
     */
    void sendEmail(String to, String subject, String htmlContent, String plainTextContent) throws Exception;
}
