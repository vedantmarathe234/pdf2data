package com.pdf2data.platform.document.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AiExtractionService {

    private static final Logger log = LoggerFactory.getLogger(AiExtractionService.class);

    @Value("${groq.api.key:}")
    private String apiKey;

    @Value("${groq.api.model:llama-3.1-8b-instant}")
    private String modelName;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public AiExtractionService() {
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    public String extractDataWithAI(String text, String userPrompt) {
        if (text == null) {
            text = "";
        }

        String compressedText = text.replaceAll("[ \\t]+", " ")
                .replaceAll("(?m)^\\s*\n", "\n")
                .trim();

        if (compressedText.length() > 6500) {
            compressedText = compressedText.substring(0, 6500);
        }

        String prompt = userPrompt + "\n\nDOCUMENT TEXT:\n" + compressedText;
        return callGroq(prompt);
    }

    public String generateText(String prompt) {
        return callGroq(prompt);
    }

    private String callGroq(String promptText) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Groq API Key is not configured. Please set 'groq.api.key' in application.properties.");
        }

        List<String> modelsToTry = List.of(
                modelName,
                "meta-llama/llama-4-scout-17b-16e-instruct",
                "llama-3.3-70b-versatile"
        );

        for (String currentModel : modelsToTry) {
            try {
                return executeGroqCall(promptText, currentModel);
            } catch (HttpClientErrorException.TooManyRequests e) {
                log.warn("Rate limit 429 hit on model [{}]. Retrying with fallback model...", currentModel);
                try {
                    Thread.sleep(2000); // 2-second buffer before fallback
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
            } catch (Exception e) {
                log.error("Groq call failed on model [{}]: {}", currentModel, e.getMessage());
            }
        }

        throw new RuntimeException("Groq API rate limit reached (429) across all models. Please pause briefly or check your API key.");
    }

    private String executeGroqCall(String promptText, String targetModel) {
        String url = "https://api.groq.com/openai/v1/chat/completions";

        Map<String, Object> body = new HashMap<>();
        body.put("model", targetModel);
        body.put("temperature", 0.0);
        body.put("max_tokens", 1500);

        Map<String, String> responseFormat = new HashMap<>();
        responseFormat.put("type", "json_object");
        body.put("response_format", responseFormat);

        List<Map<String, String>> messages = new ArrayList<>();
        Map<String, String> systemMessage = new HashMap<>();
        systemMessage.put("role", "system");
        systemMessage.put("content", """
            You are a strict, literal OCR document processing assistant.
            RULES FOR EXTRACTION:
            1. Extract text word-for-word without summarizing, omitting, or rephrasing any sentences.
            2. Reconstruct text accurately and output valid JSON only.
            """);
        messages.add(systemMessage);

        Map<String, String> userMessage = new HashMap<>();
        userMessage.put("role", "user");
        userMessage.put("content", promptText);
        messages.add(userMessage);

        body.put("messages", messages);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
        if (response.getBody() == null) {
            throw new RuntimeException("Received empty response body from Groq API.");
        }

        try {
            JsonNode rootNode = objectMapper.readTree(response.getBody());
            return rootNode.path("choices")
                    .get(0)
                    .path("message")
                    .path("content")
                    .asText()
                    .trim();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse Groq response JSON", e);
        }
    }
}