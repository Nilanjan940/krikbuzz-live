package com.krikbuzz.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Service
public class OllamaService {

    private final ObjectMapper mapper;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public OllamaService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String generate(String prompt, int maxTokens) {
        try {
            Map<String, Object> payload = Map.of(
                "model", "qwen2.5:0.5b",
                "prompt", prompt,
                "stream", false,
                "options", Map.of(
                    "temperature", 0.3,
                    "num_predict", maxTokens
                )
            );

            String json = mapper.writeValueAsString(payload);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("http://localhost:11434/api/generate"))
                    .timeout(Duration.ofSeconds(40))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            if (response.statusCode() != 200) {
                return "";
            }

            JsonNode result = mapper.readTree(response.body());
            return result.path("response").asText("").trim();

        } catch (Exception ex) {
            System.err.println("Ollama generation unavailable: " + ex.getMessage());
            return "";
        }
    }
}