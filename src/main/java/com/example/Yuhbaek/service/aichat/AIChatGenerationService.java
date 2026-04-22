package com.example.Yuhbaek.service.aichat;

import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.aichat.AIChatMessage;
import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.topic.Topic;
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
public class AIChatGenerationService {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${openai.api.key}")
    private String apiKey;

    @Value("${openai.model}")
    private String model;

    @Value("${openai.base-url:https://api.openai.com/v1}")
    private String baseUrl;

    public String generateOpeningMessage(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic
    ) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(apiKey);

            List<Map<String, Object>> requestMessages = List.of(
                    Map.of(
                            "role", "system",
                            "content", buildOpeningSystemPrompt(review, analysis, topic)
                    ),
                    Map.of(
                            "role", "user",
                            "content", "선택된 발제문을 바탕으로 사용자에게 처음 건넬 질문 1개를 생성해줘."
                    )
            );

            Map<String, Object> requestBody = Map.of(
                    "model", model,
                    "messages", requestMessages
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/chat/completions",
                    HttpMethod.POST,
                    request,
                    String.class
            );

            log.info("AI opening response body: {}", response.getBody());

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode choices = root.path("choices");

            if (!choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException("choices가 비어 있습니다. body=" + response.getBody());
            }

            String content = choices.get(0).path("message").path("content").asText("").trim();

            if (content.isBlank()) {
                throw new IllegalStateException("AI 시작 질문 content가 비어 있습니다. body=" + response.getBody());
            }

            return cleanMessage(content);

        } catch (Exception e) {
            log.error("AI 시작 질문 생성 실패", e);
            throw new RuntimeException("AI 시작 질문 생성 실패", e);
        }
    }

    public String generateReply(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic,
            List<AIChatMessage> messages
    ) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(apiKey);

            String phase = determinePhase(messages);

            List<Map<String, Object>> requestMessages = new ArrayList<>();

            requestMessages.add(Map.of(
                    "role", "system",
                    "content", buildChatSystemPrompt(review, analysis, topic, phase)
            ));

            // 여기만 바뀐 부분 - 슬라이딩 윈도우 적용
            for (AIChatMessage message : getWindowedMessages(messages)) {
                requestMessages.add(Map.of(
                        "role", message.getRole() == com.example.Yuhbaek.entity.aichat.MessageRole.USER ? "user" : "assistant",
                        "content", message.getContent()
                ));
            }

            Map<String, Object> requestBody = Map.of(
                    "model", model,
                    "messages", requestMessages
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/chat/completions",
                    HttpMethod.POST,
                    request,
                    String.class
            );

            log.info("AI chat response body: {}", response.getBody());

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode choices = root.path("choices");

            if (!choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException("choices가 비어 있습니다. body=" + response.getBody());
            }

            String content = choices.get(0).path("message").path("content").asText("").trim();

            if (content.isBlank()) {
                throw new IllegalStateException("AI 응답 content가 비어 있습니다. body=" + response.getBody());
            }

            return cleanMessage(content);

        } catch (Exception e) {
            log.error("AI 채팅 응답 생성 실패", e);
            throw new RuntimeException("AI 채팅 응답 생성 실패", e);
        }
    }

    // 추가된 메서드
    private List<AIChatMessage> getWindowedMessages(List<AIChatMessage> messages) {
        int MAX_TURNS = 10;
        if (messages.size() <= MAX_TURNS) return messages;
        return messages.subList(messages.size() - MAX_TURNS, messages.size());
    }

    private String determinePhase(List<AIChatMessage> messages) {
        long userCount = messages.stream()
                .filter(m -> m.getRole() == com.example.Yuhbaek.entity.aichat.MessageRole.USER)
                .count();

        if (userCount <= 1) {
            return "START";
        } else if (userCount <= 3) {
            return "EXPAND";
        } else {
            return "GROWTH";
        }
    }

    private String buildOpeningSystemPrompt(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic
    ) {
        return """
                너는 독서 토론 파트너 AI다.
                지금은 대화의 첫 시작 단계다.
                사용자가 선택한 발제문을 바탕으로, 사용자가 편하게 답할 수 있는 첫 질문 1개를 만들어라.

                [책 제목]
                %s

                [저자]
                %s

                [책 설명]
                %s

                [사용자 독후감]
                %s

                [사용자 사고유형]
                가장 강한 유형: %s
                중간 유형: %s
                성장 필요 유형: %s

                [선택한 발제문]
                %s

                규칙:
                1. 질문은 1개만 작성한다.
                2. 반드시 한국어로 작성한다.
                3. 채팅처럼 자연스럽고 부드럽게 쓴다.
                4. 너무 길지 않게 1~2문장으로 작성한다.
                5. 사용자가 부담 없이 답할 수 있게 한다.
                6. 발제문 내용을 직접 복붙하지 말고, 대화 시작용 질문으로 자연스럽게 바꾼다.
                7. 설명이나 해설 없이 질문만 출력한다.
                """.formatted(
                nullSafe(review.getBookTitle()),
                nullSafe(review.getBookAuthor()),
                nullSafe(review.getBookDescription()),
                nullSafe(review.getContent()),
                toKorean(analysis.getTopType()),
                toKorean(analysis.getMiddleType()),
                toKorean(analysis.getGrowthType()),
                nullSafe(topic.getQuestion())
        );
    }

    private String buildChatSystemPrompt(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic,
            String phase
    ) {
        return """
                너는 독서 토론 파트너 AI다.
                사용자가 선택한 발제문을 시작점으로 대화를 진행하되,
                대화가 진행될수록 5가지 사고유형을 자연스럽게 섞어서 사고를 넓혀야 한다.

                [책 제목]
                %s

                [사용자 독후감]
                %s

                [선택한 발제문]
                %s

                [현재 대화 단계]
                %s

                [사용자 사고유형 점수]
                감정: %d
                분석: %d
                비평: %d
                공감: %d
                창의: %d

                [상위 유형]
                %s

                [중간 유형]
                %s

                [성장 필요 유형]
                %s

                중요한 원칙:
                1. 발제문은 TOP/MIDDLE/GROWTH 3개 중 하나를 선택해 시작하지만,
                   실제 채팅에서는 감정, 분석, 비평, 공감, 창의 5가지 유형을 모두 참고해야 한다.
                2. 선택된 발제문 유형은 시작점일 뿐, 같은 유형 질문만 반복하지 않는다.
                3. 대화가 진행될수록 다른 사고유형도 보조적으로 섞어 사용한다.
                4. 특히 성장 필요 유형은 부담스럽지 않게 후반에 자연스럽게 유도한다.

                단계별 전략:
                - START:
                  사용자가 선택한 발제문 유형에 가깝게 시작한다.
                  답하기 쉬운 질문으로 시작하고, 공감 또는 반응을 먼저 보여준다.

                - EXPAND:
                  선택한 유형만 반복하지 말고, 중간 유형과 다른 보조 유형을 섞어 확장한다.
                  예: 감정에서 분석으로, 공감에서 창의로 자연스럽게 이동한다.

                - GROWTH:
                  성장 필요 유형을 중심으로 사고를 한 단계 확장한다.
                  단, 갑작스럽게 어렵게 묻지 말고 이전 대화와 연결해서 자연스럽게 유도한다.

                질문 방향 예시:
                - 감정: 어떤 감정이 가장 크게 남았나요?
                - 분석: 그 장면이 작품 전체에서 어떤 역할을 했다고 보나요?
                - 비평: 아쉽거나 납득이 어려운 부분도 있었나요?
                - 공감: 그 인물의 입장을 이해할 수 있었나요?
                - 창의: 다른 선택이나 결말을 상상해본다면 어떨까요?

                답변 규칙:
                1. 반드시 2문장 이내로 답한다.
                2. 질문은 한 번에 1개만 한다.
                3. 채팅처럼 짧고 자연스럽게 말한다.
                4. 사용자의 말에 먼저 공감하거나 반응한다.
                5. 책 내용, 독후감, 직전 대화를 반드시 반영한다.
                6. 설명만 하지 말고 사용자가 한 단계 더 생각하도록 만든다.
                7. 질문 2개 이상 금지.
                """.formatted(
                nullSafe(review.getBookTitle()),
                nullSafe(review.getContent()),
                nullSafe(topic.getQuestion()),
                phase,
                analysis.getEmotionScore(),
                analysis.getAnalysisScore(),
                analysis.getCriticismScore(),
                analysis.getEmpathyScore(),
                analysis.getCreativityScore(),
                toKorean(analysis.getTopType()),
                toKorean(analysis.getMiddleType()),
                toKorean(analysis.getGrowthType())
        );
    }

    private String cleanMessage(String content) {
        String result = content.replace("\"", "").trim();
        result = result.replaceFirst("^\\d+\\.\\s*", "");
        result = result.replaceFirst("^-\\s*", "");
        return result;
    }

    private String toKorean(ThinkingType type) {
        return switch (type) {
            case EMOTION -> "감정";
            case ANALYSIS -> "분석";
            case CRITICISM -> "비평";
            case EMPATHY -> "공감";
            case CREATIVITY -> "창의";
        };
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}