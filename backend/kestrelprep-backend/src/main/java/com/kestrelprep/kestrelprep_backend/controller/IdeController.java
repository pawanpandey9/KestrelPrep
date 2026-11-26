package com.kestrelprep.kestrelprep_backend.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.kestrelprep.kestrelprep_backend.dto.IdeClaimRequest;
import com.kestrelprep.kestrelprep_backend.dto.IdeReviewRequest;
import com.kestrelprep.kestrelprep_backend.dto.IdeShareRequest;
import com.kestrelprep.kestrelprep_backend.service.AIService;
import com.kestrelprep.kestrelprep_backend.service.IdeIntegrationService;
import com.kestrelprep.kestrelprep_backend.service.IdeIntegrationService.PairingSession;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/interview/ide")
public class IdeController {

    private final IdeIntegrationService ideService;
    private final AIService aiService;

    public IdeController(
            IdeIntegrationService ideService,
            @Qualifier("fallbackAIService") AIService aiService
    ) {
        this.ideService = ideService;
        this.aiService = aiService;
    }

    /**
     * Called by the web frontend to initiate a pairing session.
     */
    @PostMapping("/pair")
    public ResponseEntity<?> createPairingSession(Authentication authentication) {
        try {
            String userEmail = authentication != null ? authentication.getName() : "candidate@kestrelprep.com";
            PairingSession session = ideService.createPairingSession(userEmail);

            return ResponseEntity.ok(Map.of(
                    "sessionId", session.getSessionId(),
                    "pairingCode", session.getPairingCode(),
                    "expiresAt", session.getExpiresAt(),
                    "connected", session.isConnected()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Polled by the web frontend to check connection status and receive shared code.
     */
    @GetMapping("/poll/{sessionId}")
    public ResponseEntity<?> pollSession(@PathVariable("sessionId") String sessionId) {
        try {
            PairingSession session = ideService.getSession(sessionId);
            if (session == null) {
                return ResponseEntity.status(404).body(Map.of("error", "Session not found or expired"));
            }

            return ResponseEntity.ok(Map.of(
                    "sessionId", session.getSessionId(),
                    "pairingCode", session.getPairingCode(),
                    "connected", session.isConnected(),
                    "deviceName", session.getDeviceName() != null ? session.getDeviceName() : "",
                    "latestSnippet", session.getLatestSnippet() != null ? session.getLatestSnippet() : ""
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Called by VS Code extension to claim pairing with a 6-character code.
     */
    @PostMapping("/claim")
    public ResponseEntity<?> claimPairing(@Valid @RequestBody IdeClaimRequest request) {
        try {
            PairingSession session = ideService.claimPairing(request.getPairingCode(), request.getDeviceName());

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "ideToken", session.getIdeToken(),
                    "sessionId", session.getSessionId(),
                    "userEmail", session.getUserEmail(),
                    "message", "Successfully connected to KestrelPrep interview session!"
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Called by VS Code extension to push code snippet to candidate's interview session.
     */
    @PostMapping("/share")
    public ResponseEntity<?> shareCode(
            @RequestHeader(value = "X-IDE-Token", required = false) String ideHeaderToken,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody IdeShareRequest request
    ) {
        try {
            String token = ideHeaderToken;
            if ((token == null || token.isBlank()) && authHeader != null && authHeader.startsWith("Bearer ")) {
                token = authHeader.substring(7);
            }

            if (token == null || token.isBlank()) {
                return ResponseEntity.status(401).body(Map.of("error", "Missing IDE authorization token."));
            }

            boolean shared = ideService.shareCode(
                    token,
                    request.getFileName(),
                    request.getLanguage(),
                    request.getContent()
            );

            return ResponseEntity.ok(Map.of(
                    "success", shared,
                    "message", "Code shared successfully with KestrelPrep interview session!"
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Calls Gemini AI to perform a code review on shared code.
     */
    @PostMapping("/review")
    public ResponseEntity<?> reviewCode(@RequestBody IdeReviewRequest request) {
        try {
            String reviewJson = aiService.reviewCode(
                    request.getRole(),
                    request.getQuestion(),
                    request.getLanguage(),
                    request.getCode()
            );

            return ResponseEntity.ok(Map.of("review", reviewJson));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }
}
