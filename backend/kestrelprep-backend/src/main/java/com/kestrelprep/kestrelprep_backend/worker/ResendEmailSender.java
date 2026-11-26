package com.kestrelprep.kestrelprep_backend.worker;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kestrelprep.kestrelprep_backend.util.EmailUtils;

@Component("resendEmailSender")
public class ResendEmailSender implements EmailSenderProvider {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailSender.class);
    private static final String RESEND_API_URL = "https://api.resend.com/emails";

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${resend.api.key:}")
    private String resendApiKey;

    @Value("${email.from:noreply@kestrelprep.com}")
    private String fromAddress;

    public ResendEmailSender(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public void sendEmail(String to, String subject, String htmlContent, String plainTextContent) throws Exception {
        if (resendApiKey == null || resendApiKey.isBlank()) {
            throw new IllegalStateException("RESEND_API_KEY is not configured.");
        }

        String sender = (fromAddress != null && !fromAddress.isBlank() && !fromAddress.contains("noreply@kestrelprep.com"))
                ? fromAddress
                : "onboarding@resend.dev";

        Map<String, Object> body = new HashMap<>();
        body.put("from", sender);
        body.put("to", List.of(EmailUtils.normalize(to)));
        body.put("subject", subject);
        body.put("html", htmlContent);
        body.put("text", plainTextContent);

        String jsonPayload = objectMapper.writeValueAsString(body);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(RESEND_API_URL))
                .header("Authorization", "Bearer " + resendApiKey.trim())
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new RuntimeException("Resend API rejected email with status " + response.statusCode() + ": " + response.body());
        }

        log.info("Email dispatched via Resend to {}", EmailUtils.maskEmail(to));
    }
}
