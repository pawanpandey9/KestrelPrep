package com.kestrelprep.kestrelprep_backend.config;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;

import com.kestrelprep.kestrelprep_backend.model.Question;
import com.kestrelprep.kestrelprep_backend.repository.QuestionRepository;
import com.kestrelprep.kestrelprep_backend.service.FallbackAIService;

@Configuration
public class QuestionDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(QuestionDataInitializer.class);

    private final QuestionRepository questionRepository;

    public QuestionDataInitializer(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Override
    public void run(String... args) {
        try {
            if (questionRepository.count() == 0) {
                log.info("Seeding initial interview questions for DSA, Mechanical, CA/Finance, Sales, and Data Science...");

                for (Map.Entry<String, List<String>> entry : FallbackAIService.ROLE_QUESTIONS.entrySet()) {
                    String role = entry.getKey();
                    for (String text : entry.getValue()) {
                        Question q = new Question();
                        q.setQuestion(text);
                        q.setRole(role);
                        q.setCategory(role.equals("tech") ? "DSA / Algorithms" : role.toUpperCase());
                        q.setDifficulty("Medium");
                        q.setInterviewType("Technical");
                        q.setActive(true);
                        q.setCreatedAt(LocalDateTime.now());
                        q.setTags(List.of(role, "interview-prep", "core-concepts"));
                        questionRepository.save(q);
                    }
                }
                log.info("Successfully seeded question bank in MongoDB.");
            }
        } catch (Exception e) {
            log.warn("Database question seeding skipped (DB may be offline during boot): {}", e.getMessage());
        }
    }
}
