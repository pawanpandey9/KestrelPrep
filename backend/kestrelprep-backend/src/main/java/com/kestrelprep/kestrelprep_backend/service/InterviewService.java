package com.kestrelprep.kestrelprep_backend.service;

import com.kestrelprep.kestrelprep_backend.kafka.EmailEventProducer;
import com.kestrelprep.kestrelprep_backend.kafka.EmailEventType;
import com.kestrelprep.kestrelprep_backend.kafka.EmailNotificationEvent;
import com.kestrelprep.kestrelprep_backend.model.Interview;
import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.repository.InterviewRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);

    private final InterviewRepository interviewRepository;
    private final EmailEventProducer emailEventProducer;
    private final UserRepository userRepository;

    public InterviewService(
            InterviewRepository interviewRepository,
            EmailEventProducer emailEventProducer,
            UserRepository userRepository
    ) {
        this.interviewRepository = interviewRepository;
        this.emailEventProducer = emailEventProducer;
        this.userRepository = userRepository;
    }

    public Interview saveInterview(Interview interview) {

        if (interview.getCreatedAt() == null) {
            interview.setCreatedAt(LocalDateTime.now());
        }

        Interview saved = interviewRepository.save(interview);

        // Send interview result email via Kafka
        try {
            String email = saved.getUserEmail();
            if (email != null && !email.isBlank()) {
                User user = userRepository.findByEmail(email);
                String name = (user != null && user.getName() != null && !user.getName().isBlank())
                        ? user.getName() : "there";

                String dateFormatted = saved.getCreatedAt() != null
                        ? saved.getCreatedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm")) + " UTC"
                        : "";

                emailEventProducer.publishEmailEvent(new EmailNotificationEvent(
                        EmailEventType.INTERVIEW_RESULT,
                        email,
                        Map.of(
                                "name",          name,
                                "role",          saved.getRole() != null          ? saved.getRole()          : "",
                                "difficulty",    saved.getDifficulty() != null    ? saved.getDifficulty()    : "",
                                "interviewType", saved.getInterviewType() != null ? saved.getInterviewType() : "",
                                "overallScore",  String.valueOf(saved.getOverallScore()),
                                "date",          dateFormatted
                        )
                ));
            }
        } catch (Exception e) {
            // Email is best-effort — do not fail the save if Kafka is unavailable
            log.warn("Failed to publish INTERVIEW_RESULT email event for user {}: {}", saved.getUserEmail(), e.getMessage());
        }

        return saved;
    }

    public List<Interview> getUserInterviews(String userEmail) {

        return interviewRepository
                .findByUserEmailOrderByCreatedAtDesc(userEmail);
    }
}