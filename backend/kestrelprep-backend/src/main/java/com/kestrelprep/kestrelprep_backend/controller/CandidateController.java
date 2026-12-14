package com.kestrelprep.kestrelprep_backend.controller;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.service.CandidateService;
import com.kestrelprep.kestrelprep_backend.service.FileStorageService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Public candidate search and profile inspection endpoints.
 * Exposes only non-sensitive profile & interview performance summaries.
 */
@RestController
@RequestMapping("/api/candidates")
public class CandidateController {

    private final CandidateService candidateService;
    private final FileStorageService fileStorageService;

    public CandidateController(
            CandidateService candidateService,
            FileStorageService fileStorageService
    ) {
        this.candidateService = candidateService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping("/search")
    public ResponseEntity<List<Map<String, Object>>> searchCandidates(
            @RequestParam(value = "q", required = false, defaultValue = "") String query
    ) {
        return ResponseEntity.ok(candidateService.searchCandidates(query));
    }

    @GetMapping("/{identifier}")
    public ResponseEntity<Map<String, Object>> getCandidateProfile(
            @PathVariable String identifier
    ) {
        return candidateService.getCandidateProfile(identifier)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> getCandidateImage(@PathVariable String id) throws IOException {
        User user = candidateService.resolveCandidateById(id);
        if (user == null || user.getProfileImageId() == null || user.getProfileImageId().isBlank()) {
            return ResponseEntity.notFound().build();
        }

        byte[] data = fileStorageService.retrieve(user.getProfileImageId());
        if (data == null) {
            return ResponseEntity.notFound().build();
        }

        String ct = fileStorageService.getContentType(user.getProfileImageId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, ct)
                .header(HttpHeaders.CACHE_CONTROL, "max-age=3600")
                .body(data);
    }
}
