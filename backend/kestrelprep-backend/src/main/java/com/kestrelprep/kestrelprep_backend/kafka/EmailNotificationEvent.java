package com.kestrelprep.kestrelprep_backend.kafka;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class EmailNotificationEvent {

    private String eventId;
    private EmailEventType type;
    private String to;
    private Map<String, String> payload;
    private String createdAt;

    public EmailNotificationEvent() {
    }

    public EmailNotificationEvent(EmailEventType type, String to, Map<String, String> payload) {
        this.eventId = UUID.randomUUID().toString();
        this.type = type;
        this.to = to;
        this.payload = payload != null ? payload : Collections.emptyMap();
        this.createdAt = Instant.now().toString();
    }

    public EmailNotificationEvent(String eventId, EmailEventType type, String to, Map<String, String> payload) {
        this.eventId = eventId;
        this.type = type;
        this.to = to;
        this.payload = payload != null ? payload : Collections.emptyMap();
        this.createdAt = Instant.now().toString();
    }

    public EmailNotificationEvent(String eventId, EmailEventType type, String to, Map<String, String> payload, Instant createdAt) {
        this.eventId = eventId;
        this.type = type;
        this.to = to;
        this.payload = payload != null ? payload : Collections.emptyMap();
        this.createdAt = (createdAt != null ? createdAt : Instant.now()).toString();
    }

    public EmailNotificationEvent(String eventId, EmailEventType type, String to, Map<String, String> payload, String createdAt) {
        this.eventId = eventId;
        this.type = type;
        this.to = to;
        this.payload = payload != null ? payload : Collections.emptyMap();
        this.createdAt = createdAt != null ? createdAt : Instant.now().toString();
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public EmailEventType getType() {
        return type;
    }

    public void setType(EmailEventType type) {
        this.type = type;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public Map<String, String> getPayload() {
        return payload;
    }

    public void setPayload(Map<String, String> payload) {
        this.payload = payload;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    @JsonIgnore
    public Instant getCreatedAtInstant() {
        if (createdAt == null || createdAt.isBlank()) {
            return Instant.now();
        }
        try {
            return Instant.parse(createdAt);
        } catch (Exception e) {
            return Instant.now();
        }
    }
}
