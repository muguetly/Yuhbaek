package com.example.Yuhbaek.service.topic;

import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.topic.TopicRole;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TopicAiGenerationService {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${openai.api.key}")
    private String apiKey;

    @Value("${openai.model}")
    private String model;

    @Value("${openai.base-url:https://api.openai.com/v1}")
    private String baseUrl;

    // 과거 요약본 없을 때 기존 방식
    public String generateQuestion(
            BookReview review,
            ThinkingAnalysis analysis,
            TopicRole role,
            ThinkingType type
    ) {
        return generateQuestion(review, analysis, role, type, List.of());
    }

    // 과거 요약본 있을 때 개인화 방식
    public String generateQuestion(
            BookReview review,
            ThinkingAnalysis analysis,
            TopicRole role,
            ThinkingType type,
            List<Map<String, Object>> pastSummaries
    ) {
        try {
            String prompt = buildPrompt(review, analysis, role, type, pastSummaries);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(apiKey);

            Map<String, Object> systemMessage = Map.of(
                    "role", "system",
                    "content", """
                            너는 독서 토론 발제문 생성 도우미다.
                            사용자의 독후감, 책 정보, 사고유형을 바탕으로
                            토론하기 좋은 발제문 질문 1개를 생성해야 한다.

                            규칙:
                                                1. 질문은 반드시 1개만 작성한다.
                                                2. 한국어로 자연스럽게 작성한다.
                                                3. 책 내용과 독후감 내용을 반영한다.
                                                4. 단답형이 아니라 대화가 이어질 수 있어야 한다.
                                                5. 너무 추상적이지 않게 한다.
                                                6. 90자 이내로 작성한다.
                                                7. 질문 외의 설명은 쓰지 않는다.
                                                8. 과거 독서 패턴이 있으면 같은 질문 방식을 반복하지 말고
                                                   새로운 관점에서 질문을 만든다.
                                                9. 발제문은 반드시 감정, 분석, 비평, 공감, 창의 여러 방향으로
                                                   확장될 수 있는 열린 구조여야 한다.
                                                10. 단일 감정, 단일 행동, 역할극 형식의 질문은 절대 만들지 않는다.
                                                    나쁜 예: "데미안으로서 어떤 위로를 건네겠니?"
                                                    나쁜 예: "한 문장으로 말해본다면?"
                                                    나쁜 예: "하나를 골라본다면?"
                                                11. 좋은 발제문은 책의 핵심 주제와 연결되면서
                                                    사용자가 자신의 경험, 감정, 비판적 시각, 상상력을
                                                    모두 꺼낼 수 있는 질문이어야 한다.
                                                    좋은 예: "싱클레어가 두 세계 사이에서 한 선택이
                                                    지금의 나에게 어떤 의미인가요?"
                            """
            );

            Map<String, Object> userMessage = Map.of(
                    "role", "user",
                    "content", prompt
            );

            Map<String, Object> requestBody = Map.of(
                    "model", model,
                    "messages", List.of(systemMessage, userMessage)
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    baseUrl + "/chat/completions",
                    HttpMethod.POST,
                    request,
                    String.class
            );

            log.info("OpenAI response body: {}", response.getBody());

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode choices = root.path("choices");

            if (!choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException("choices가 비어 있습니다. body=" + response.getBody());
            }

            String content = choices.get(0).path("message").path("content").asText("").trim();

            if (content.isBlank()) {
                throw new IllegalStateException("AI 응답 content가 비어 있습니다. body=" + response.getBody());
            }

            return cleanQuestion(content);

        } catch (Exception e) {
            log.error("AI 발제문 생성 실패 - role={}, type={}", role, type, e);
            throw new RuntimeException("AI 발제문 생성 실패", e);
        }
    }

    private String buildPrompt(
            BookReview review,
            ThinkingAnalysis analysis,
            TopicRole role,
            ThinkingType type,
            List<Map<String, Object>> pastSummaries
    ) {
        // 과거 독서 패턴 섹션 생성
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
            pastSection.append("\n주의: 과거 패턴과 같은 방식의 질문은 피하고 새로운 관점을 제시하라.\n");
        }

        return """
                다음 정보를 바탕으로 독서 토론용 발제문 질문 1개를 생성해줘.

                [책 제목]
                %s

                [저자]
                %s

                [출판사]
                %s

                [책 설명]
                %s

                [사용자 독후감]
                %s

                [사용자 사고유형 점수]
                감정: %d
                분석: %d
                비평: %d
                공감: %d
                창의: %d

                [가장 강한 유형]
                %s

                [중간 유형]
                %s

                [성장 필요 유형]
                %s

                [현재 생성해야 하는 발제문 역할]
                %s

                [현재 반영해야 하는 사고유형]
                %s
                %s
                조건:
                - TOP이면 사용자가 가장 편하게 시작할 수 있는 질문
                - MIDDLE이면 적당히 확장할 수 있는 질문
                - GROWTH이면 부족한 사고유형을 자연스럽게 끌어내는 질문
                - 질문은 책 내용과 독후감에 연결되어야 함
                - 질문은 1개만 출력
                """.formatted(
                nullSafe(review.getBookTitle()),
                nullSafe(review.getBookAuthor()),
                nullSafe(review.getBookPublisher()),
                nullSafe(review.getBookDescription()),
                nullSafe(review.getContent()),
                analysis.getEmotionScore(),
                analysis.getAnalysisScore(),
                analysis.getCriticismScore(),
                analysis.getEmpathyScore(),
                analysis.getCreativityScore(),
                toKorean(analysis.getTopType()),
                toKorean(analysis.getMiddleType()),
                toKorean(analysis.getGrowthType()),
                role.name(),
                toKorean(type),
                pastSection.toString()
        );
    }

    private String cleanQuestion(String content) {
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