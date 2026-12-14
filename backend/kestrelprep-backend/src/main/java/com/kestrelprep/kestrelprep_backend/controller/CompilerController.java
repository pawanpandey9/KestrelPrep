package com.kestrelprep.kestrelprep_backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.kestrelprep.kestrelprep_backend.dto.CodeReviewRequest;
import com.kestrelprep.kestrelprep_backend.dto.CodeRunRequest;
import com.kestrelprep.kestrelprep_backend.dto.CodeRunResponse;
import com.kestrelprep.kestrelprep_backend.service.AIService;
import com.kestrelprep.kestrelprep_backend.service.CodeCompilerService;
import com.kestrelprep.kestrelprep_backend.service.CodeCompilerService.LanguageInfo;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/interview/compiler")
public class CompilerController {

    private final CodeCompilerService compilerService;
    private final AIService aiService;

    public CompilerController(
            CodeCompilerService compilerService,
            @Qualifier("fallbackAIService") AIService aiService
    ) {
        this.compilerService = compilerService;
        this.aiService = aiService;
    }

    @GetMapping("/languages")
    public ResponseEntity<List<LanguageInfo>> getLanguages() {
        return ResponseEntity.ok(compilerService.getSupportedLanguages());
    }

    @PostMapping("/run")
    public ResponseEntity<CodeRunResponse> runCode(@Valid @RequestBody CodeRunRequest request) {
        // Submitted programs must never run inside the hosted API process environment.
        if ("true".equalsIgnoreCase(System.getenv("RENDER")) ||
                !"true".equalsIgnoreCase(System.getenv("ALLOW_LOCAL_CODE_EXECUTION"))) {
            return ResponseEntity.status(503).build();
        }
        CodeRunResponse response = compilerService.runCode(
                request.getLanguage(),
                request.getCode(),
                request.getStdin()
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping("/review")
    public ResponseEntity<?> reviewCode(@Valid @RequestBody CodeReviewRequest request) {
        String reviewJson = aiService.reviewCode(
                request.getRole(),
                request.getQuestion(),
                request.getLanguage(),
                request.getCode()
        );
        return ResponseEntity.ok(Map.of("review", reviewJson));
    }
}
