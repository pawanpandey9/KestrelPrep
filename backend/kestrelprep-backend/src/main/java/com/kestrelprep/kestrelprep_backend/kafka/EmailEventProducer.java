package com.kestrelprep.kestrelprep_backend.kafka;

import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.kestrelprep.kestrelprep_backend.util.EmailUtils;
import com.kestrelprep.kestrelprep_backend.worker.EmailSenderProvider;
import com.kestrelprep.kestrelprep_backend.worker.EmailTemplateService;

@Service
public class EmailEventProducer {

    private static final Logger log = LoggerFactory.getLogger(EmailEventProducer.class);

    private final EmailTemplateService emailTemplateService;
    private final EmailSenderProvider emailSenderProvider;

    public EmailEventProducer(
            EmailTemplateService emailTemplateService,
            EmailSenderProvider emailSenderProvider
    ) {
        this.emailTemplateService = emailTemplateService;
        this.emailSenderProvider = emailSenderProvider;
    }

    /**
     * Publishes email notification event asynchronously.
     * Direct dispatch without Kafka dependency.
     */
    public boolean publishEmailEvent(EmailNotificationEvent event) {
        if (event == null || event.getTo() == null || event.getTo().isBlank()) {
            log.warn("Cannot publish email event with empty recipient.");
            return false;
        }

        String normalizedEmail = EmailUtils.normalize(event.getTo());
        event.setTo(normalizedEmail);

        CompletableFuture.runAsync(() -> {
            try {
                EmailTemplateService.RenderedEmail rendered = emailTemplateService.render(event);
                emailSenderProvider.sendEmail(
                        normalizedEmail,
                        rendered.subject(),
                        rendered.htmlContent(),
                        rendered.plainTextContent()
                );
                log.info("Email dispatched successfully to {}", EmailUtils.maskEmail(normalizedEmail));
            } catch (Exception sendEx) {
                log.error("Email dispatch failed ({}) for {}: {}",
                        sendEx.getClass().getSimpleName(), EmailUtils.maskEmail(normalizedEmail), sendEx.getMessage());
            }
        });

        return true;
    }
}
