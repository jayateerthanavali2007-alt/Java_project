package com.bharatair.service;

import com.bharatair.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Optional Groq LLM explanation client used by TravelAdvisorService.
 * Uses only verified database analytics JSON and never invents numbers.
 */
@Service
public class GroqClientService {

    private static final String SYSTEM_PROMPT =
            "You are BharatAir AI Travel Advisor for Indian domestic flights. "
                    + "Explain the retrieved H2 database analytics clearly in 3-5 concise sentences for a customer. "
                    + "STRICT RULES: Use ONLY numbers, routes, airlines, flight numbers, dates, and recommendations present in the JSON context. "
                    + "Never invent fares, schedules, live booking availability, or savings. "
                    + "Explicitly note when data is historical or insufficient, and never guarantee future prices.";

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GroqClientService(AppProperties appProperties, ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public record GroqResult(String text, String error) {
    }

    public GroqResult explainAnalytics(String question, Map<String, Object> contextPayload) {
        String apiKey = appProperties.getGroq().getApiKey();
        if (apiKey.isEmpty()) {
            return new GroqResult(null, "GROQ_API_KEY is not set in backend environment.");
        }

        try {
            String contextJson = objectMapper.writeValueAsString(contextPayload);
            Map<String, Object> bodyMap = Map.of(
                    "model", appProperties.getGroq().getModel(),
                    "temperature", 0.2,
                    "max_tokens", 280,
                    "messages", List.of(
                            Map.of("role", "system", "content", SYSTEM_PROMPT),
                            Map.of(
                                    "role", "user",
                                    "content", "Customer question: " + question + "\n\nVerified database analytics JSON:\n" + contextJson
                            )
                    )
            );
            String requestBody = objectMapper.writeValueAsString(bodyMap);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(appProperties.getGroq().getApiUrl()))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return new GroqResult(null, "Groq HTTP " + response.statusCode() + ": " + response.body());
            }

            JsonNode root = objectMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("").trim();
            if (content.isEmpty()) {
                return new GroqResult(null, "Empty response from Groq API.");
            }
            return new GroqResult(content, null);
        } catch (Exception ex) {
            return new GroqResult(null, ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
        }
    }
}
