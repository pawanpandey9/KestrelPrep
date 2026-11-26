package com.kestrelprep.kestrelprep_backend.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.kestrelprep.kestrelprep_backend.model.Question;

public interface QuestionRepository
        extends MongoRepository<Question, String> {

    List<Question> findByRole(String role);

    List<Question> findByDifficulty(
            String difficulty
    );

    List<Question> findByInterviewType(
            String interviewType
    );
}