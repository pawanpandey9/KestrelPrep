package com.kestrelprep.kestrelprep_backend.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;

import com.kestrelprep.kestrelprep_backend.model.Question;
import com.kestrelprep.kestrelprep_backend.repository.QuestionRepository;

@Service
public class QuestionService {

    private final QuestionRepository questionRepository;

    public QuestionService(
            QuestionRepository questionRepository
    ) {
        this.questionRepository =
                questionRepository;
    }

    public List<Question> getAllQuestions() {
        return questionRepository.findAll();
    }

    public Question getQuestion(String id) {

        return questionRepository
                .findById(id)
                .orElseThrow(
                        () -> new RuntimeException(
                                "Question not found"
                        )
                );
    }

    public Question createQuestion(
            Question question
    ) {

        question.setId(null);

        if (question.getCreatedAt() == null) {
            question.setCreatedAt(
                    LocalDateTime.now()
            );
        }

        return questionRepository.save(question);
    }

    public Question updateQuestion(
            String id,
            Question updatedQuestion
    ) {

        Question existing =
                getQuestion(id);

        existing.setQuestion(
                updatedQuestion.getQuestion()
        );

        existing.setRole(
                updatedQuestion.getRole()
        );

        existing.setCategory(
                updatedQuestion.getCategory()
        );

        existing.setDifficulty(
                updatedQuestion.getDifficulty()
        );

        existing.setInterviewType(
                updatedQuestion.getInterviewType()
        );

        existing.setExpectedAnswer(
                updatedQuestion.getExpectedAnswer()
        );

        existing.setTags(
                updatedQuestion.getTags()
        );

        existing.setActive(
                updatedQuestion.isActive()
        );

        return questionRepository.save(
                existing
        );
    }

    public void deleteQuestion(
            String id
    ) {

        if (!questionRepository.existsById(id)) {
            throw new RuntimeException(
                    "Question not found"
            );
        }

        questionRepository.deleteById(id);
    }
}