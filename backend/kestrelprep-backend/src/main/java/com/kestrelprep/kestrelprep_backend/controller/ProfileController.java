package com.kestrelprep.kestrelprep_backend.controller;

import com.kestrelprep.kestrelprep_backend.model.User;
import com.kestrelprep.kestrelprep_backend.model.UserRepository;
import com.kestrelprep.kestrelprep_backend.service.FileStorageService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Handles profile-picture and resume upload/fetch for the authenticated user.
 *
 * All endpoints require a valid JWT (Authentication header: Bearer <token>).
 *
 * POST /api/profile/image       – upload / replace profile picture
 * POST /api/profile/resume      – upload / replace resume
 * GET  /api/profile/image       – download profile picture bytes
 * GET  /api/profile/resume      – download resume bytes
 * GET  /api/profile/me          – get profile metadata (IDs, resumeName, name, email, targetRole)
 */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    public ProfileController(
            UserRepository userRepository,
            FileStorageService fileStorageService
    ) {
        this.userRepository = userRepository;
        this.fileStorageService = fileStorageService;
    }

    // -------------------------------------------------------------------------
    // GET /api/profile/me  – lightweight metadata (no file bytes)
    // -------------------------------------------------------------------------
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getProfile(Authentication authentication) {
        User user = resolveUser(authentication);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id",             user.getId());
        resp.put("name",           user.getName());
        resp.put("email",          user.getEmail());
        resp.put("targetRole",     user.getTargetRole());
        resp.put("role",           user.getRole());
        resp.put("profileImageId", user.getProfileImageId());
        resp.put("resumeId",       user.getResumeId());
        resp.put("resumeName",     user.getResumeName());

        return ResponseEntity.ok(resp);
    }

    // -------------------------------------------------------------------------
    // POST /api/profile/image  – upload profile picture
    // -------------------------------------------------------------------------
    @PostMapping(value = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadImage(
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) throws IOException {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "No file provided"));
        }

        String ct = file.getContentType();
        if (ct == null || !ct.startsWith("image/")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Only image files are accepted"));
        }

        if (file.getSize() > 5L * 1024 * 1024) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Profile picture must be smaller than 5 MB"));
        }

        User user = resolveUser(authentication);
        String newId = fileStorageService.store(file, user.getProfileImageId());
        user.setProfileImageId(newId);
        userRepository.save(user);

        return ResponseEntity.ok(Map.of("profileImageId", newId));
    }

    // -------------------------------------------------------------------------
    // POST /api/profile/resume  – upload resume
    // -------------------------------------------------------------------------
    @PostMapping(value = "/resume", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> uploadResume(
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) throws IOException {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "No file provided"));
        }

        String ct = file.getContentType();
        boolean allowed = ct != null && (
            ct.equals("application/pdf") ||
            ct.equals("application/msword") ||
            ct.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        );
        if (!allowed) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Only PDF, DOC, or DOCX files are accepted"));
        }

        if (file.getSize() > 10L * 1024 * 1024) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Resume must be smaller than 10 MB"));
        }

        User user = resolveUser(authentication);
        String newId = fileStorageService.store(file, user.getResumeId());
        user.setResumeId(newId);
        user.setResumeName(file.getOriginalFilename());
        userRepository.save(user);

        return ResponseEntity.ok(Map.of(
                "resumeId",   newId,
                "resumeName", file.getOriginalFilename()
        ));
    }

    // -------------------------------------------------------------------------
    // GET /api/profile/image  – serve profile picture bytes
    // -------------------------------------------------------------------------
    @GetMapping("/image")
    public ResponseEntity<byte[]> getImage(Authentication authentication) throws IOException {
        User user = resolveUser(authentication);

        if (user.getProfileImageId() == null || user.getProfileImageId().isBlank()) {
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

    // -------------------------------------------------------------------------
    // GET /api/profile/resume  – serve resume bytes
    // -------------------------------------------------------------------------
    @GetMapping("/resume")
    public ResponseEntity<byte[]> getResume(Authentication authentication) throws IOException {
        User user = resolveUser(authentication);

        if (user.getResumeId() == null || user.getResumeId().isBlank()) {
            return ResponseEntity.notFound().build();
        }

        byte[] data = fileStorageService.retrieve(user.getResumeId());
        if (data == null) {
            return ResponseEntity.notFound().build();
        }

        String ct = fileStorageService.getContentType(user.getResumeId());
        String filename = user.getResumeName() != null ? user.getResumeName() : "resume";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, ct)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .body(data);
    }

    // -------------------------------------------------------------------------
    // POST /api/profile/update  – update name / targetRole in the User document
    // -------------------------------------------------------------------------
    @PostMapping("/update")
    public ResponseEntity<Map<String, Object>> updateProfile(
            @RequestBody Map<String, String> body,
            Authentication authentication
    ) {
        User user = resolveUser(authentication);

        String name = body.get("name");
        String targetRole = body.get("targetRole");

        if (name != null && !name.isBlank()) {
            user.setName(name.trim());
        }
        if (targetRole != null) {
            user.setTargetRole(targetRole);
        }

        userRepository.save(user);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id",         user.getId());
        resp.put("name",       user.getName());
        resp.put("email",      user.getEmail());
        resp.put("targetRole", user.getTargetRole());
        resp.put("role",       user.getRole());
        resp.put("profileImageId", user.getProfileImageId());
        resp.put("resumeId",       user.getResumeId());
        resp.put("resumeName",     user.getResumeName());

        return ResponseEntity.ok(resp);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------
    private User resolveUser(Authentication authentication) {
        String email = (String) authentication.getPrincipal();
        User user = userRepository.findByEmail(email);
        if (user == null) {
            throw new RuntimeException("User not found: " + email);
        }
        return user;
    }
}
