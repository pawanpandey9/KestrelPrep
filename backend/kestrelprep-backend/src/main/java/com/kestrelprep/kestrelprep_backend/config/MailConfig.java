package com.kestrelprep.kestrelprep_backend.config;

import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

@Configuration
public class MailConfig {

    private static final Logger log = LoggerFactory.getLogger(MailConfig.class);

    @Bean
    public JavaMailSender javaMailSender(
            @Value("${spring.mail.host:${SMTP_HOST:smtp.gmail.com}}") String host,
            @Value("${spring.mail.port:${SMTP_PORT:587}}") int port,
            @Value("${spring.mail.username:${SMTP_USER:}}") String username,
            @Value("${spring.mail.password:${SMTP_PASS:}}") String password,
            @Value("${spring.mail.properties.mail.smtp.starttls.enable:${SMTP_STARTTLS:true}}") boolean starttlsEnable,
            @Value("${spring.mail.properties.mail.smtp.auth:${SMTP_AUTH:true}}") boolean smtpAuth,
            @Value("${spring.mail.properties.mail.smtp.connectiontimeout:20000}") int connectionTimeout,
            @Value("${spring.mail.properties.mail.smtp.timeout:20000}") int timeout,
            @Value("${spring.mail.properties.mail.smtp.writetimeout:20000}") int writeTimeout
    ) {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(host != null && !host.isBlank() ? host.trim() : "smtp.gmail.com");
        mailSender.setPort(port > 0 ? port : 587);
        mailSender.setDefaultEncoding("UTF-8");
        mailSender.setProtocol("smtp");

        String cleanUsername = username != null ? username.trim() : "";
        String cleanPassword = sanitizeSmtpPassword(password);

        if (!cleanUsername.isBlank()) {
            mailSender.setUsername(cleanUsername);
        }
        if (!cleanPassword.isBlank()) {
            mailSender.setPassword(cleanPassword);
        }

        Properties properties = mailSender.getJavaMailProperties();
        boolean requiresAuth = smtpAuth || !cleanUsername.isBlank();
        properties.put("mail.transport.protocol", "smtp");
        properties.put("mail.smtp.auth", String.valueOf(requiresAuth));
        properties.put("mail.smtp.starttls.enable", String.valueOf(starttlsEnable));
        properties.put("mail.smtp.starttls.required", String.valueOf(starttlsEnable));
        properties.put("mail.smtp.ssl.trust", "*");
        properties.put("mail.smtp.connectiontimeout", String.valueOf(connectionTimeout));
        properties.put("mail.smtp.timeout", String.valueOf(timeout));
        properties.put("mail.smtp.writetimeout", String.valueOf(writeTimeout));

        log.info("JavaMailSender initialized for host={}:{}, auth={}, starttls={}, senderUser={}",
                mailSender.getHost(),
                mailSender.getPort(),
                requiresAuth,
                starttlsEnable,
                EmailUtils.maskEmail(cleanUsername));

        return mailSender;
    }

    /**
     * Normalizes SMTP passwords copied from .env.example placeholders.
     * Strips wrapping {@code <>} / quotes and Gmail App Password grouping spaces.
     */
    static String sanitizeSmtpPassword(String password) {
        if (password == null) {
            return "";
        }

        String value = password.trim();
        value = unwrap(value, '<', '>');
        value = unwrap(value, '"', '"');
        value = unwrap(value, '\'', '\'');

        String compact = value.replace(" ", "");
        if (compact.length() == 16 && value.chars().filter(ch -> ch == ' ').count() == 3) {
            return compact;
        }
        return value;
    }

    private static String unwrap(String value, char open, char close) {
        if (value.length() >= 2 && value.charAt(0) == open && value.charAt(value.length() - 1) == close) {
            return value.substring(1, value.length() - 1).trim();
        }
        return value;
    }
}

