package com.kestrelprep.kestrelprep_backend.controller;

import com.kestrelprep.kestrelprep_backend.model.Interview;
import com.kestrelprep.kestrelprep_backend.service.InterviewService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/interviews")
public class InterviewHistoryController {

    private final InterviewService interviewService;

    public InterviewHistoryController(
            InterviewService interviewService
    ) {
        this.interviewService = interviewService;
    }

    @PostMapping
    public ResponseEntity<Interview> saveInterview(
            @RequestBody Interview interview
    ) {

        Interview savedInterview =
                interviewService.saveInterview(interview);

        return ResponseEntity.ok(savedInterview);
    }

    @GetMapping
    public ResponseEntity<List<Interview>> getUserInterviews(
            @RequestParam String email
    ) {

        List<Interview> interviews =
                interviewService.getUserInterviews(email);

        return ResponseEntity.ok(interviews);
    }
}