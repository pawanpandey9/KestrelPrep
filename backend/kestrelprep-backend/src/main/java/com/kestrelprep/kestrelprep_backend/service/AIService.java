package com.kestrelprep.kestrelprep_backend.service;

public interface AIService {

    String generateQuestion(
            String role,
            String difficulty,
            String type
    );

    String evaluateAnswer(
            String role,
            String question,
            String answer
    );

    String reviewCode(
            String role,
            String question,
            String language,
            String code
    );
}
