package com.example.Yuhbaek.service.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class PineconeService {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${pinecone.api-key}")
    private String apiKey;

    @Value("${pinecone.host}")
    private String host;

    // 벡터 저장
    public void upsert(String id, List<Double> vector, Map<String, String> metadata) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Api-Key", apiKey);

            Map<String, Object> vectorData = Map.of(
                    "id", id,
                    "values", vector,
                    "metadata", metadata
            );

            Map<String, Object> requestBody = Map.of(
                    "vectors", List.of(vectorData)
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            restTemplate.exchange(
                    host + "/vectors/upsert",
                    HttpMethod.POST,
                    request,
                    String.class
            );

            log.info("Pinecone upsert 완료 - id: {}", id);

        } catch (Exception e) {
            log.error("Pinecone upsert 실패 - id: {}", id, e);
            throw new RuntimeException("Pinecone upsert 실패", e);
        }
    }

    // 유사 벡터 검색
    public List<Map<String, Object>> query(List<Double> vector, int topK, String userId) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Api-Key", apiKey);

            Map<String, Object> requestBody = Map.of(
                    "vector", vector,
                    "topK", topK,
                    "includeMetadata", true,
                    "filter", Map.of("userId", Map.of("$eq", userId))
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    host + "/query",
                    HttpMethod.POST,
                    request,
                    String.class
            );

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode matches = root.path("matches");

            List<Map<String, Object>> results = new ArrayList<>();
            for (JsonNode match : matches) {
                JsonNode metadata = match.path("metadata");
                results.add(Map.of(
                        "id", match.path("id").asText(),
                        "score", match.path("score").asDouble(),
                        "summary", metadata.path("summary").asText(),
                        "bookTitle", metadata.path("bookTitle").asText()
                ));
            }

            return results;

        } catch (Exception e) {
            log.error("Pinecone query 실패", e);
            return List.of();
        }
    }
}