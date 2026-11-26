package com.kestrelprep.kestrelprep_backend.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.kestrelprep.kestrelprep_backend.dto.AnswerEvaluationRequest;
import com.kestrelprep.kestrelprep_backend.dto.InterviewQuestionRequest;
import com.kestrelprep.kestrelprep_backend.dto.TtsRequest;
import com.kestrelprep.kestrelprep_backend.service.AIService;
import com.kestrelprep.kestrelprep_backend.service.GeminiTtsService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/interview")
public class InterviewController {

    private final AIService aiService;
    private final GeminiTtsService geminiTtsService;

    public InterviewController(
            @Qualifier("fallbackAIService")
            AIService aiService,
            GeminiTtsService geminiTtsService
    ) {
        this.aiService = aiService;
        this.geminiTtsService = geminiTtsService;
    }

    @PostMapping("/question")
    public ResponseEntity<?> generateQuestion(
            @RequestBody InterviewQuestionRequest request
    ) {

        try {

            String question =
                    aiService.generateQuestion(
                            request.getRole(),
                            request.getDifficulty(),
                            request.getType()
                    );

            return ResponseEntity.ok(
                    Map.of("question", question)
            );

        } catch (Exception e) {

            e.printStackTrace();

            return ResponseEntity
                    .status(500)
                    .body(
                            Map.of(
                                    "error",
                                    e.getMessage()
                            )
                    );
        }
    }

    @PostMapping("/evaluate")
    public ResponseEntity<?> evaluateAnswer(
            @RequestBody AnswerEvaluationRequest request
    ) {

        try {

            String evaluation =
                    aiService.evaluateAnswer(
                            request.getRole(),
                            request.getQuestion(),
                            request.getAnswer()
                    );

            return ResponseEntity.ok(
                    Map.of("evaluation", evaluation)
            );

        } catch (Exception e) {

            e.printStackTrace();

            return ResponseEntity
                    .status(500)
                    .body(
                            Map.of(
                                    "error",
                                    e.getMessage()
                            )
                    );
        }
    }

    @PostMapping("/tts")
    public ResponseEntity<?> synthesizeSpeech(@Valid @RequestBody TtsRequest request) {
        try {
            byte[] wavBytes = geminiTtsService.synthesizeWav(request.getText());
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, "audio/wav")
                    .body(wavBytes);
        } catch (Exception e) {
            return ResponseEntity.status(503).body(Map.of("error", e.getMessage()));
        }
    }
}
