package com.kestrelprep.kestrelprep_backend.worker;

import org.springframework.stereotype.Component;

@Component("sesEmailSender")
public class SesEmailSender implements EmailSenderProvider {

    @Override
    public void sendEmail(String to, String subject, String htmlContent, String plainTextContent) {
        throw new UnsupportedOperationException(
                "AWS SES email provider is not yet enabled. Please set email.provider to 'smtp' or 'resend'."
        );
    }
}
