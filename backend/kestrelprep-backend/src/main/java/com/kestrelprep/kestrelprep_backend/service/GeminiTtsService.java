package com.kestrelprep.kestrelprep_backend.service;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kestrelprep.kestrelprep_backend.audio.WavPcmEncoder;

@Service
public class GeminiTtsService {

    private static final Pattern RATE_PATTERN = Pattern.compile("rate=(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final int DEFAULT_SAMPLE_RATE = 24000;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.api.base-url}")
    private String apiBaseUrl;

    @Value("${gemini.tts.models:gemini-2.5-flash-preview-tts,gemini-2.5-pro-preview-tts}")
    private String ttsModels;

    @Value("${gemini.tts.voice:Kore}")
    private String voiceName;

    public GeminiTtsService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public byte[] synthesizeWav(String text) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Gemini API key is missing. Set GEMINI_API_KEY to enable interviewer voice."
            );
        }

        String spoken = sanitize(text);
        Exception lastError = null;

        for (String model : resolveModels()) {
            try {
                return callTts(spoken, model);
            } catch (HttpClientErrorException | HttpServerErrorException e) {
                lastError = e;
            } catch (Exception e) {
                lastError = e;
            }
        }

        throw new IllegalStateException(
                lastError == null
                        ? "Gemini TTS is unavailable."
                        : "Gemini TTS is unavailable: " + lastError.getMessage(),
                lastError
        );
    }

    private byte[] callTts(String text, String model) {
        String url = apiBaseUrl + "/" + model + ":generateContent?key=" + apiKey;

        Map<String, Object> textPart = new HashMap<>();
        textPart.put("text", "Speak the following interview question or feedback naturally:\n" + text);

        Map<String, Object> content = new HashMap<>();
        content.put("parts", List.of(textPart));
        content.put("role", "user");

        Map<String, Object> prebuiltVoice = new HashMap<>();
        prebuiltVoice.put("voiceName", voiceName);

        Map<String, Object> voiceConfig = new HashMap<>();
        voiceConfig.put("prebuiltVoiceConfig", prebuiltVoice);

        Map<String, Object> speechConfig = new HashMap<>();
        speechConfig.put("voiceConfig", voiceConfig);

        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("responseModalities", List.of("AUDIO"));
        generationConfig.put("speechConfig", speechConfig);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", List.of(content));
        requestBody.put("generationConfig", generationConfig);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        String response = restTemplate.postForObject(
                url,
                new HttpEntity<>(requestBody, headers),
                String.class
        );

        if (response == null || response.isBlank()) {
            throw new IllegalStateException("Gemini TTS returned an empty response.");
        }

        try {
            JsonNode root = objectMapper.readTree(response);
            JsonNode inline = root
                    .path("candidates")
                    .path(0)
                    .path("content")
                    .path("parts")
                    .path(0)
                    .path("inlineData");

            String mimeType = inline.path("mimeType").asText("");
            String data = inline.path("data").asText("");
            if (data.isBlank()) {
                throw new IllegalStateException("Gemini TTS did not return audio data.");
            }

            byte[] audio = Base64.getDecoder().decode(data);
            if (mimeType.toLowerCase(Locale.ROOT).contains("wav")) {
                return audio;
            }

            int sampleRate = parseSampleRate(mimeType);
            return WavPcmEncoder.wrapPcm(audio, sampleRate, 1, 16);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse Gemini TTS audio.", e);
        }
    }

    private int parseSampleRate(String mimeType) {
        Matcher matcher = RATE_PATTERN.matcher(mimeType == null ? "" : mimeType);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return DEFAULT_SAMPLE_RATE;
    }

    private List<String> resolveModels() {
        List<String> models = new ArrayList<>();
        if (ttsModels != null) {
            for (String model : ttsModels.split(",")) {
                String trimmed = model.trim();
                if (!trimmed.isBlank()) {
                    models.add(trimmed);
                }
            }
        }
        if (models.isEmpty()) {
            models.add("gemini-2.5-flash-preview-tts");
        }
        return models;
    }

    private String sanitize(String text) {
        if (text == null) {
            return "";
        }
        String cleaned = text.replaceAll("\\s+", " ").trim();
        if (cleaned.length() > 4000) {
            return cleaned.substring(0, 4000);
        }
        return cleaned;
    }
}
