package com.kestrelprep.kestrelprep_backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GeminiAIService implements AIService {

    private static final int MAX_RETRIES = 2;
    private static final long INITIAL_BACKOFF_MS = 1500;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.api.base-url}")
    private String apiBaseUrl;

    @Value("${gemini.api.models}")
    private String apiModels;

    public GeminiAIService(
            RestTemplate restTemplate,
            ObjectMapper objectMapper
    ) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public String generateQuestion(
            String role,
            String difficulty,
            String type
    ) {

        String prompt = """
                You are an expert technical interviewer.

                Generate exactly ONE interview question.

                Role: %s
                Difficulty: %s
                Interview Type: %s

                The question should be realistic for a job interview.

                Return ONLY the question.
                Do not include numbering.
                Do not include explanations.
                """.formatted(
                role,
                difficulty,
                type
        );

        return callGemini(prompt, false);
    }

    @Override
    public String evaluateAnswer(
            String role,
            String question,
            String answer
    ) {

        String prompt = """
                You are an expert interview evaluator.

                Evaluate the candidate's answer objectively.

                Role: %s

                Interview Question:
                %s

                Candidate Answer:
                %s

                Return ONLY valid JSON in exactly this format:

                {
                  "score": 0,
                  "feedback": "Short explanation of the candidate's performance.",
                  "strengths": [
                    "Strength 1",
                    "Strength 2"
                  ],
                  "improvements": [
                    "Improvement 1",
                    "Improvement 2"
                  ]
                }

                Rules:
                - Score must be between 0 and 10.
                - Evaluate correctness, relevance and clarity.
                - Do not give a high score simply because the answer is long.
                - If the answer is incorrect, explain what is wrong.
                - Keep feedback concise.
                - Return JSON only.
                """.formatted(
                role,
                question,
                answer
        );

        return extractJsonObject(callGemini(prompt, true));
    }

    @Override
    public String reviewCode(
            String role,
            String question,
            String language,
            String code
    ) {
        String prompt = """
                You are an expert technical interviewer and software architect reviewing a candidate's code.

                Role: %s
                Interview Question:
                %s

                Language: %s
                Candidate's Code:
                ```%s
                %s
                ```

                Evaluate this code objectively and return ONLY valid JSON in exactly this format:
                {
                  "score": 0,
                  "summary": "Brief 1-2 sentence overall review of correctness and quality.",
                  "timeComplexity": "e.g. O(N) or O(N log N) with brief rationale",
                  "spaceComplexity": "e.g. O(1) or O(N) with brief rationale",
                  "strengths": [
                    "Strength 1",
                    "Strength 2"
                  ],
                  "improvements": [
                    "Improvement 1",
                    "Improvement 2"
                  ],
                  "edgeCases": [
                    "Edge case 1 considered or unhandled",
                    "Edge case 2"
                  ]
                }

                Rules:
                - Score must be an integer between 0 and 10.
                - Evaluate algorithmic correctness, time/space complexity, edge cases, idiomatic %s conventions, and readability.
                - Return JSON only. No markdown formatting outside the JSON.
                """.formatted(
                role != null ? role : "Software Engineer",
                question != null ? question : "Technical Coding Problem",
                language != null ? language : "Code",
                language != null ? language : "",
                code != null ? code : "",
                language != null ? language : "programming"
        );

        return extractJsonObject(callGemini(prompt, true));
    }

    private String callGemini(String prompt, boolean jsonResponse) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new RuntimeException(
                    "Gemini API key is missing. Set the GEMINI_API_KEY environment variable and restart the backend."
            );
        }

        Exception lastError = null;

        for (String model : resolveModels()) {
            try {
                return callGeminiWithModel(prompt, jsonResponse, model);
            } catch (HttpClientErrorException e) {
                lastError = e;
                int status = e.getStatusCode().value();

                if (status == 404 || status == 400 || status == 429) {
                    System.out.println(
                            "Gemini model "
                                    + model
                                    + " returned "
                                    + status
                                    + ". Trying the next model..."
                    );
                    continue;
                }

                throw wrapGeminiError(e);
            } catch (HttpServerErrorException e) {
                lastError = e;
                System.out.println(
                        "Gemini model "
                                + model
                                + " returned server error "
                                + e.getStatusCode().value()
                                + ". Trying the next model..."
                );
                continue;
            } catch (Exception e) {
                lastError = e;
                System.out.println(
                        "Gemini model "
                                + model
                                + " failed: "
                                + e.getMessage()
                                + ". Trying the next model..."
                );
                continue;
            }
        }

        throw wrapGeminiError(lastError);
    }

    private String callGeminiWithModel(
            String prompt,
            boolean jsonResponse,
            String model
    ) {

        int attempt = 0;
        long backoff = INITIAL_BACKOFF_MS;

        while (true) {
            try {
                return doCallGemini(prompt, jsonResponse, model);
            } catch (HttpServerErrorException e) {
                boolean isRetryable =
                        e.getStatusCode().value() == 503
                                || e.getStatusCode().value() == 429;

                attempt++;

                if (!isRetryable || attempt > MAX_RETRIES) {
                    throw wrapGeminiError(e);
                }

                sleep(backoff);
                backoff *= 2;
            }
        }
    }

    private String doCallGemini(
            String prompt,
            boolean jsonResponse,
            String model
    ) {

        String url = apiBaseUrl
                + "/"
                + model
                + ":generateContent?key="
                + apiKey;

        Map<String, Object> textPart = new HashMap<>();
        textPart.put("text", prompt);

        Map<String, Object> content = new HashMap<>();
        content.put("parts", List.of(textPart));
        content.put("role", "user");

        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("temperature", jsonResponse ? 0.2 : 0.7);
        generationConfig.put("maxOutputTokens", 2048);

        if (jsonResponse) {
            generationConfig.put("responseMimeType", "application/json");
        }

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", List.of(content));
        requestBody.put("generationConfig", generationConfig);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity =
                new HttpEntity<>(requestBody, headers);

        String response = restTemplate.postForObject(
                url,
                entity,
                String.class
        );

        if (response == null || response.isBlank()) {
            throw new RuntimeException(
                    "Gemini returned an empty response."
            );
        }

        JsonNode root;

        try {
            root = objectMapper.readTree(response);
        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to parse Gemini response: " + e.getMessage(),
                    e
            );
        }

        if (root.has("error")) {
            String message = root.path("error").path("message").asText(
                    "Gemini returned an error."
            );
            throw new RuntimeException(message);
        }

        String blockReason = root
                .path("promptFeedback")
                .path("blockReason")
                .asText("");

        if (!blockReason.isBlank()) {
            throw new RuntimeException(
                    "Gemini blocked the request: " + blockReason
            );
        }

        String result = extractCandidateText(root);

        if (result.isBlank()) {
            throw new RuntimeException(
                    "Gemini returned an unexpected response."
            );
        }

        return result
                .replace("```json", "")
                .replace("```", "")
                .trim();
    }

    private String extractCandidateText(JsonNode root) {
        StringBuilder text = new StringBuilder();

        JsonNode parts = root
                .path("candidates")
                .path(0)
                .path("content")
                .path("parts");

        if (parts.isArray()) {
            for (JsonNode part : parts) {
                String partText = part.path("text").asText("");
                if (!partText.isBlank()) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(partText);
                }
            }
        }

        return text.toString().trim();
    }

    private String extractJsonObject(String raw) {
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');

        if (start >= 0 && end > start) {
            return raw.substring(start, end + 1);
        }

        return raw;
    }

    private List<String> resolveModels() {
        List<String> models = new ArrayList<>();

        if (apiModels != null) {
            for (String model : apiModels.split(",")) {
                String trimmed = model.trim();
                if (!trimmed.isBlank()) {
                    models.add(trimmed);
                }
            }
        }

        if (models.isEmpty()) {
            models.add("gemini-2.5-flash");
        }

        return models;
    }

    private RuntimeException wrapGeminiError(Exception e) {
        if (e instanceof HttpClientErrorException clientError) {
            String body = clientError.getResponseBodyAsString();
            String details = extractErrorMessage(body);

            if (clientError.getStatusCode().value() == 401
                    || clientError.getStatusCode().value() == 403) {
                return new RuntimeException(
                        "Gemini rejected the API key. Check GEMINI_API_KEY.",
                        e
                );
            }

            if (clientError.getStatusCode().value() == 429) {
                return new RuntimeException(
                        "AI service is temporarily busy. Please try again in a moment.",
                        e
                );
            }

            return new RuntimeException(
                    details.isBlank()
                            ? "Failed to communicate with Gemini: "
                            + clientError.getStatusCode()
                            : details,
                    e
            );
        }

        if (e instanceof HttpServerErrorException serverError) {
            return new RuntimeException(
                    "AI service is temporarily busy. Please try again in a moment.",
                    serverError
            );
        }

        if (e == null) {
            return new RuntimeException(
                    "Failed to communicate with Gemini."
            );
        }

        return new RuntimeException(
                "Failed to communicate with Gemini: " + e.getMessage(),
                e
        );
    }

    private String extractErrorMessage(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }

        try {
            JsonNode root = objectMapper.readTree(body);
            return root.path("error").path("message").asText("");
        } catch (Exception ignored) {
            return body;
        }
    }

    private void sleep(long backoff) {
        try {
            Thread.sleep(backoff);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(
                    "AI service is temporarily busy. Please try again in a moment."
            );
        }
    }

}
