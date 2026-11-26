package com.kestrelprep.kestrelprep_backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${email.from:${EMAIL_FROM:${spring.mail.username:${SMTP_USER:}}}}")
    private String fromAddress;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendPasswordResetEmail(String to, String resetLink) {
        String sender = getEffectiveSender();

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(to);
        message.setSubject("Reset your KestrelPrep password");
        message.setText(
                """
                Hi,

                We received a request to reset the password for your KestrelPrep account.

                Open this link to choose a new password:
                %s

                This link expires in 15 minutes. If you did not request a reset, you can ignore this email.

                — KestrelPrep
                """.formatted(resetLink)
        );

        try {
            mailSender.send(message);
            log.info("Password reset email dispatched to {}", EmailUtils.maskEmail(to));
        } catch (Exception e) {
            log.error("Failed to send password reset email to {}: {}", EmailUtils.maskEmail(to), e.getMessage());
            throw e;
        }
    }

    public void sendVerificationEmail(String to, String link) {
        String sender = getEffectiveSender();

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(to);
        message.setSubject("Verify your KestrelPrep email address");
        message.setText(
                """
                Hi,

                Thank you for signing up for KestrelPrep!

                Please verify your email address by clicking the link below:
                %s

                This link expires in 24 hours. If you did not create an account, you can ignore this email.

                — KestrelPrep
                """.formatted(link)
        );

        try {
            mailSender.send(message);
            log.info("Verification email dispatched to {}", EmailUtils.maskEmail(to));
        } catch (Exception e) {
            log.error("Failed to send verification email to {}: {}", EmailUtils.maskEmail(to), e.getMessage());
            throw e;
        }
    }

    private String getEffectiveSender() {
        if (fromAddress != null && !fromAddress.isBlank()
                && !fromAddress.contains("noreply@kestrelprep.com")
                && !fromAddress.contains("onboarding@resend.dev")) {
            return fromAddress.trim();
        }
        return "noreply@kestrelprep.com";
    }
}

