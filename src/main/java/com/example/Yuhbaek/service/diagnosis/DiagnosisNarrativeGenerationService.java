package com.example.Yuhbaek.service.diagnosis;

import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.aichat.AIChatMessage;
import com.example.Yuhbaek.entity.aichat.MessageRole;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.topic.Topic;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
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
public class DiagnosisNarrativeGenerationService {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${openai.api.key}")
    private String apiKey;

    @Value("${openai.model}")
    private String model;

    @Value("${openai.base-url:https://api.openai.com/v1}")
    private String baseUrl;

    public DiagnosisNarrative generate(
            BookReview review,
            Topic selectedTopic,
            List<AIChatMessage> messages,
            ThinkingType topType,
            ThinkingType middleType,
            ThinkingType growthType,
            List<Map<String, Object>> pastSummaries
    ) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(apiKey);

            List<Map<String, Object>> requestMessages = new ArrayList<>();
            requestMessages.add(Map.of(
                    "role", "system",
                    "content", buildSystemPrompt(review, selectedTopic, topType, middleType, growthType, pastSummaries)
            ));
            requestMessages.add(Map.of(
                    "role", "user",
                    "content", buildConversationPayload(messages)
            ));

            Map<String, Object> requestBody = Map.of(
                    "model", model,
                    "response_format", Map.of("type", "json_object"),
                    "messages", requestMessages
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/chat/completions",
                    HttpMethod.POST,
                    request,
                    String.class
            );

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode choices = root.path("choices");

            if (!choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException("choices가 비어 있습니다.");
            }

            String content = choices.get(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new IllegalStateException("진단 내러티브 content가 비어 있습니다.");
            }

            JsonNode json = objectMapper.readTree(content);

            String summaryComment = json.path("summaryComment").asText("").trim();

            List<String> conversationSummary = new ArrayList<>();
            JsonNode summaryNode = json.path("conversationSummary");
            if (summaryNode.isArray()) {
                for (JsonNode node : summaryNode) {
                    String line = node.asText("").trim();
                    if (!line.isBlank()) {
                        conversationSummary.add(line);
                    }
                }
            }

            List<String> hashtags = new ArrayList<>();
            JsonNode hashtagNode = json.path("hashtags");
            if (hashtagNode.isArray()) {
                for (JsonNode node : hashtagNode) {
                    String tag = normalizeTag(node.asText(""));
                    if (!tag.isBlank()) {
                        hashtags.add(tag);
                    }
                }
            }

            JsonNode scoresNode = json.path("scores");
            ChatScores chatScores = ChatScores.builder()
                    .emotionScore(clampScore(scoresNode.path("emotion").asInt(0)))
                    .analysisScore(clampScore(scoresNode.path("analysis").asInt(0)))
                    .criticismScore(clampScore(scoresNode.path("criticism").asInt(0)))
                    .empathyScore(clampScore(scoresNode.path("empathy").asInt(0)))
                    .creativityScore(clampScore(scoresNode.path("creativity").asInt(0)))
                    .build();

            return DiagnosisNarrative.builder()
                    .summaryComment(summaryComment)
                    .conversationSummary(limit(conversationSummary, 2))
                    .hashtags(limit(hashtags, 4))
                    .chatScores(chatScores)
                    .build();

        } catch (Exception e) {
            log.error("진단 내러티브 생성 실패", e);
            throw new RuntimeException("진단 내러티브 생성 실패", e);
        }
    }

    private String buildSystemPrompt(
            BookReview review,
            Topic selectedTopic,
            ThinkingType topType,
            ThinkingType middleType,
            ThinkingType growthType,
            List<Map<String, Object>> pastSummaries
    ) {
        // 과거 독서 패턴 섹션 - 더 구체적으로 비교 지시
        StringBuilder pastSection = new StringBuilder();
        if (pastSummaries != null && !pastSummaries.isEmpty()) {
            pastSection.append("\n[사용자 과거 독서 패턴]\n");
            for (Map<String, Object> past : pastSummaries) {
                pastSection.append("- ")
                        .append(past.get("bookTitle"))
                        .append(": ")
                        .append(past.get("summary"))
                        .append("\n");
            }
            pastSection.append("""

                    과거 패턴 활용 규칙:
                    - summaryComment에 반드시 과거 패턴과 이번 독서를 비교하는 내용을 포함한다.
                    - 변화가 있으면 "이전보다 ~가 강해졌어요" 또는 "~에서 ~로 변화하고 있어요" 형식으로 작성한다.
                    - 변화가 없으면 "~패턴이 이번에도 이어졌어요" 형식으로 작성한다.
                    - 과거 책 제목을 직접 언급해도 된다.
                    - 1~2권 이상의 패턴이 있으면 전체적인 흐름을 언급한다.
                    """);
        } else {
            pastSection.append("""

                    과거 패턴 없음:
                    - 이번이 첫 독서 기록이므로 현재 사고유형만 분석한다.
                    - summaryComment는 이번 대화에서 드러난 사고 특성을 설명한다.
                    """);
        }

        return """
                너는 독서 대화 분석가다.
                아래 독후감과 AI 채팅 대화를 바탕으로 최종 자가진단용 JSON만 생성하라.

                목표:
                1. summaryComment: 사고유형 해설 1문장 (과거 패턴 비교 포함)
                2. conversationSummary: 대화 내용 요약 2문장
                3. hashtags: 핵심 키워드 3~4개
                4. scores: 채팅 대화에서 드러난 사고유형 점수 (0~100)

                %s

                규칙:
                - 반드시 JSON 객체만 출력한다.
                - summaryComment는 과거 패턴이 있으면 반드시 비교 내용을 포함한다.
                - summaryComment는 사고유형 설명이어야 하며 지나치게 추상적이지 않게 작성한다.
                - conversationSummary는 실제 대화 내용을 요약해야 한다.
                - hashtags는 짧은 한국어 명사형으로 만들고 #은 붙이지 마라.
                - scores는 AI가 유도한 방향이 아니라 사용자가 스스로 꺼낸 표현과 관점을 기준으로 분석한다.
                - scores의 각 항목은 0~100 사이 정수로 반환한다.
                - JSON 형식:
                  {
                    "summaryComment": "...",
                    "conversationSummary": ["...", "..."],
                    "hashtags": ["...", "...", "...", "..."],
                    "scores": {
                      "emotion": 0,
                      "analysis": 0,
                      "criticism": 0,
                      "empathy": 0,
                      "creativity": 0
                    }
                  }

                [책 제목]
                %s

                [독후감]
                %s

                [선택 발제문]
                %s

                [최종 사고유형]
                강점: %s
                중간: %s
                성장: %s
                """.formatted(
                pastSection.toString(),
                nullSafe(review.getBookTitle()),
                nullSafe(review.getContent()),
                selectedTopic != null ? nullSafe(selectedTopic.getQuestion()) : "",
                toKorean(topType),
                toKorean(middleType),
                toKorean(growthType)
        );
    }

    private String buildConversationPayload(List<AIChatMessage> messages) {
        StringBuilder sb = new StringBuilder();
        sb.append("[채팅 대화]\n");

        for (AIChatMessage message : messages) {
            String speaker = message.getRole() == MessageRole.USER ? "사용자" : "AI";
            sb.append(speaker)
                    .append(": ")
                    .append(nullSafe(message.getContent()))
                    .append("\n");
        }

        return sb.toString();
    }

    private List<String> limit(List<String> values, int size) {
        if (values.size() <= size) return values;
        return values.subList(0, size);
    }

    private String normalizeTag(String raw) {
        String tag = raw == null ? "" : raw.trim();
        tag = tag.replace("#", "").trim();
        return tag;
    }

    private int clampScore(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private String toKorean(ThinkingType type) {
        if (type == null) return "";
        return switch (type) {
            case EMOTION -> "감정형";
            case ANALYSIS -> "분석형";
            case CRITICISM -> "비평형";
            case EMPATHY -> "공감형";
            case CREATIVITY -> "창의형";
        };
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ChatScores {
        private Integer emotionScore;
        private Integer analysisScore;
        private Integer criticismScore;
        private Integer empathyScore;
        private Integer creativityScore;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class DiagnosisNarrative {
        private String summaryComment;
        private List<String> conversationSummary;
        private List<String> hashtags;
        private ChatScores chatScores;
    }
}