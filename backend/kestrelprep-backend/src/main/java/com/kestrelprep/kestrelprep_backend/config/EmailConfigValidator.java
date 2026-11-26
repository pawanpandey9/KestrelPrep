package com.kestrelprep.kestrelprep_backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

import jakarta.annotation.PostConstruct;

/**
 * Validates email provider configuration on startup to fail fast if required secrets are missing.
 * For SMTP, logs diagnostic information (masking sensitive values) without exposing credentials.
 */
@Component
public class EmailConfigValidator {

    private static final Logger log = LoggerFactory.getLogger(EmailConfigValidator.class);

    @Value("${email.provider:smtp}")
    private String emailProvider;

    @Value("${resend.api.key:}")
    private String resendApiKey;

    @Value("${sendgrid.api.key:}")
    private String sendgridApiKey;

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String smtpHost;

    @Value("${spring.mail.port:587}")
    private int smtpPort;

    @Value("${spring.mail.username:}")
    private String smtpUsername;

    @Value("${spring.mail.properties.mail.smtp.auth:true}")
    private boolean smtpAuth;

    @Value("${spring.mail.properties.mail.smtp.starttls.enable:true}")
    private boolean starttlsEnabled;

    @Value("${email.from:}")
    private String emailFrom;

    @PostConstruct
    public void validateEmailProviderConfig() {
        String provider = emailProvider != null ? emailProvider.trim().toLowerCase() : "smtp";

        if ("resend".equals(provider)) {
            if (resendApiKey == null || resendApiKey.trim().isEmpty()) {
                throw new IllegalStateException(
                        "RESEND_API_KEY environment variable is required when email.provider is set to 'resend'."
                );
            }
            log.info("Email provider: Resend (API key configured)");

        } else if ("sendgrid".equals(provider)) {
            if (sendgridApiKey == null || sendgridApiKey.trim().isEmpty()) {
                throw new IllegalStateException(
                        "SENDGRID_API_KEY environment variable is required when email.provider is set to 'sendgrid'."
                );
            }
            log.info("Email provider: SendGrid (API key configured)");

        } else {
            // SMTP (default — covers Gmail, Mailpit, Brevo, etc.)
            boolean hasCredentials = smtpUsername != null && !smtpUsername.isBlank();
            String maskedUser = EmailUtils.maskEmail(smtpUsername != null ? smtpUsername.trim() : "");
            String effectiveFrom = (emailFrom != null && !emailFrom.isBlank())
                    ? EmailUtils.maskEmail(emailFrom.trim())
                    : maskedUser;

            log.info("Email provider: SMTP — host={}:{}, auth={}, starttls={}, senderUser={}, emailFrom={}",
                    smtpHost, smtpPort, smtpAuth, starttlsEnabled, maskedUser, effectiveFrom);

            if (!hasCredentials && smtpAuth) {
                log.warn("SMTP authentication is enabled (SMTP_AUTH=true) but SMTP_USER is not configured. " +
                        "Gmail will reject the connection. Set SMTP_USER and SMTP_PASS in your .env file.");
            }

            if (smtpHost != null && smtpHost.contains("gmail.com") && !starttlsEnabled) {
                log.warn("SMTP_HOST is set to Gmail (smtp.gmail.com) but SMTP_STARTTLS is false. " +
                        "Gmail requires STARTTLS on port 587. Set SMTP_STARTTLS=true.");
            }

            if (smtpHost != null && smtpHost.contains("gmail.com") && hasCredentials) {
                log.info("Gmail SMTP detected with credentials. Ensure SMTP_PASS is a 16-character App Password " +
                        "(not your Gmail login password). Generate at: https://myaccount.google.com/apppasswords");
            }
        }
    }
}
