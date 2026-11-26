package com.kestrelprep.kestrelprep_backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.kestrelprep.kestrelprep_backend.model.Question;
import com.kestrelprep.kestrelprep_backend.service.QuestionService;

@RestController
@RequestMapping("/api/admin/questions")
public class AdminQuestionController {

    private final QuestionService questionService;

    public AdminQuestionController(
            QuestionService questionService
    ) {
        this.questionService =
                questionService;
    }

    @GetMapping
    public ResponseEntity<List<Question>>
    getAllQuestions() {

        return ResponseEntity.ok(
                questionService.getAllQuestions()
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<Question>
    getQuestion(
            @PathVariable String id
    ) {

        return ResponseEntity.ok(
                questionService.getQuestion(id)
        );
    }

    @PostMapping
    public ResponseEntity<Question>
    createQuestion(
            @RequestBody Question question
    ) {

        return ResponseEntity.ok(
                questionService.createQuestion(
                        question
                )
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<Question>
    updateQuestion(
            @PathVariable String id,
            @RequestBody Question question
    ) {

        return ResponseEntity.ok(
                questionService.updateQuestion(
                        id,
                        question
                )
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void>
    deleteQuestion(
            @PathVariable String id
    ) {

        questionService.deleteQuestion(id);

        return ResponseEntity.noContent()
                .build();
    }
}