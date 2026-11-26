package com.kestrelprep.kestrelprep_backend.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

import jakarta.mail.internet.MimeMessage;

@Component("smtpEmailSender")
public class SmtpEmailSender implements EmailSenderProvider {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

    private final JavaMailSender mailSender;

    @Value("${email.from:${EMAIL_FROM:}}")
    private String configuredFromAddress;

    @Value("${spring.mail.username:${SMTP_USER:}}")
    private String smtpUsername;

    public SmtpEmailSender(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public void sendEmail(String to, String subject, String htmlContent, String plainTextContent) throws Exception {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        String sender = resolveSenderAddress();

        helper.setFrom(sender);
        helper.setTo(EmailUtils.normalize(to));
        helper.setSubject(subject);
        helper.setText(plainTextContent, htmlContent);

        try {
            mailSender.send(message);
            log.info("Email dispatched via SMTP to {}", EmailUtils.maskEmail(to));
        } catch (Exception e) {
            log.error("SMTP delivery failed for recipient {} from sender {}: {}",
                    EmailUtils.maskEmail(to),
                    EmailUtils.maskEmail(sender),
                    e.getMessage());
            throw e;
        }
    }

    private String resolveSenderAddress() {
        if (configuredFromAddress != null && !configuredFromAddress.isBlank()
                && !configuredFromAddress.contains("noreply@kestrelprep.com")
                && !configuredFromAddress.contains("onboarding@resend.dev")) {
            return configuredFromAddress.trim();
        }
        if (smtpUsername != null && !smtpUsername.isBlank()) {
            return smtpUsername.trim();
        }
        return (configuredFromAddress != null && !configuredFromAddress.isBlank())
                ? configuredFromAddress.trim()
                : "noreply@kestrelprep.com";
    }
}

