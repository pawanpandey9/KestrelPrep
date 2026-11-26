package com.kestrelprep.kestrelprep_backend.worker;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class EmailSenderConfig {

    @Value("${email.provider:smtp}")
    private String providerName;

    @Bean
    @Primary
    public EmailSenderProvider activeEmailSenderProvider(ApplicationContext context) {
        String clean = providerName != null ? providerName.trim().toLowerCase() : "smtp";
        return switch (clean) {
            case "resend" -> context.getBean("resendEmailSender", EmailSenderProvider.class);
            case "sendgrid" -> context.getBean("sendgridEmailSender", EmailSenderProvider.class);
            case "ses" -> context.getBean("sesEmailSender", EmailSenderProvider.class);
            default -> context.getBean("smtpEmailSender", EmailSenderProvider.class);
        };
    }
}
