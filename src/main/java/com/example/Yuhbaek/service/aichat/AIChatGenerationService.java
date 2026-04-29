package com.example.Yuhbaek.service.aichat;

import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.aichat.AIChatMessage;
import com.example.Yuhbaek.entity.aichat.MessageRole;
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

import java.util.*;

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

    private static final List<String> ALL_TYPES =
            List.of("감정", "분석", "비평", "공감", "창의");

    public String generateOpeningMessage(BookReview review, ThinkingAnalysis analysis, Topic topic) {
        return generateOpeningMessage(review, analysis, topic, List.of());
    }

    public String generateOpeningMessage(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic,
            List<Map<String, Object>> pastSummaries
    ) {
        try {
            String firstType = toKorean(analysis.getGrowthType());
            if (firstType.isBlank()) firstType = "감정";

            String systemPrompt = buildOpeningSystemPrompt(review, analysis, topic, pastSummaries, firstType);

            String content = callOpenAI(
                    systemPrompt,
                    "선택된 발제문을 바탕으로 사용자에게 처음 건넬 질문 1개를 생성해줘."
            );

            return ensureTypeMarker(cleanMessage(content), firstType);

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
        return generateReply(review, analysis, topic, messages, List.of(), false);
    }

    public String generateReply(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic,
            List<AIChatMessage> messages,
            List<Map<String, Object>> pastSummaries,
            boolean allowPastComparison
    ) {
        try {
            List<AIChatMessage> windowed = getWindowedMessages(messages);

            ThinkingTypeUsage usage = analyzeThinkingTypeUsage(windowed);
            UserResponseAnalysis userResponse = analyzeLatestUserResponse(windowed);

            if (shouldFinish(usage)) {
                return "[TYPE:CLOSING] " + generateClosingMessage(review, usage);
            }

            String nextType = decideNextType(usage);

            if (nextType == null) {
                return "[TYPE:CLOSING] " + generateClosingMessage(review, usage);
            }

            boolean usePastComparison =
                    allowPastComparison
                            && pastSummaries != null
                            && !pastSummaries.isEmpty()
                            && userResponse.length >= 20
                            && usage.totalUserTurns >= 3;

            String systemPrompt = buildChatSystemPrompt(
                    review,
                    analysis,
                    topic,
                    usage,
                    userResponse,
                    nextType,
                    pastSummaries,
                    usePastComparison
            );

            List<Map<String, Object>> requestMessages = new ArrayList<>();
            requestMessages.add(Map.of("role", "system", "content", systemPrompt));

            for (AIChatMessage message : windowed) {
                requestMessages.add(Map.of(
                        "role", message.getRole() == MessageRole.USER ? "user" : "assistant",
                        "content", stripInternalTypeMarker(message.getContent())
                ));
            }

            String content = callOpenAI(requestMessages);
            String result = ensureTypeMarker(cleanMessage(content), nextType);

            if (usePastComparison) {
                result = "[PAST_COMPARE] " + result;
            }

            return result;

        } catch (Exception e) {
            log.error("AI 채팅 응답 생성 실패", e);
            throw new RuntimeException("AI 채팅 응답 생성 실패", e);
        }
    }

    public boolean isClosingMessage(String content) {
        return content != null && content.startsWith("[TYPE:CLOSING]");
    }

    public String stripInternalTypeMarker(String content) {
        if (content == null) return "";

        return content
                .replaceFirst("^\\[PAST_COMPARE]\\s*", "")
                .replaceFirst("^\\[TYPE:(감정|분석|비평|공감|창의|CLOSING)]\\s*", "")
                .trim();
    }

    private String ensureTypeMarker(String content, String type) {
        String cleaned = stripInternalTypeMarker(content);
        return "[TYPE:" + type + "] " + cleaned;
    }

    private static class ThinkingTypeUsage {
        Map<String, Integer> counts = new LinkedHashMap<>();
        String lastUsedType = null;
        int totalAssistantTurns = 0;
        int totalUserTurns = 0;

        ThinkingTypeUsage() {
            for (String type : ALL_TYPES) {
                counts.put(type, 0);
            }
        }

        boolean allTypesUsedAtLeastOnce() {
            return counts.values().stream().allMatch(count -> count >= 1);
        }
    }

    private static class UserResponseAnalysis {
        String latestAnswer = "";
        int length = 0;
        String lengthLevel = "없음";
        List<String> detectedTypes = new ArrayList<>();
        String reactionLevel = "없음";
        boolean hasConcreteExpression = false;
    }

    private ThinkingTypeUsage analyzeThinkingTypeUsage(List<AIChatMessage> messages) {
        ThinkingTypeUsage usage = new ThinkingTypeUsage();

        for (AIChatMessage msg : messages) {
            if (msg.getRole() == MessageRole.USER) {
                usage.totalUserTurns++;
                continue;
            }

            usage.totalAssistantTurns++;

            String detectedType = extractTypeFromMarker(msg.getContent());

            if (detectedType != null && usage.counts.containsKey(detectedType)) {
                usage.counts.merge(detectedType, 1, Integer::sum);
                usage.lastUsedType = detectedType;
            }
        }

        return usage;
    }

    private UserResponseAnalysis analyzeLatestUserResponse(List<AIChatMessage> messages) {
        UserResponseAnalysis analysis = new UserResponseAnalysis();

        String latest = messages.stream()
                .filter(m -> m.getRole() == MessageRole.USER)
                .reduce((first, second) -> second)
                .map(AIChatMessage::getContent)
                .orElse("");

        latest = latest == null ? "" : latest.trim();
        analysis.latestAnswer = latest;
        analysis.length = latest.length();

        if (latest.isBlank()) {
            analysis.lengthLevel = "없음";
            analysis.reactionLevel = "없음";
            return analysis;
        }

        if (analysis.length < 20) {
            analysis.lengthLevel = "짧음";
        } else if (analysis.length < 80) {
            analysis.lengthLevel = "보통";
        } else {
            analysis.lengthLevel = "김";
        }

        Map<String, List<String>> keywords = new LinkedHashMap<>();
        keywords.put("감정", List.of("느꼈", "감정", "기분", "마음", "슬프", "답답", "외롭", "좋았", "불편", "무서", "기쁘"));
        keywords.put("분석", List.of("이유", "왜", "때문", "구조", "맥락", "관계", "원인", "의미", "생각해보면"));
        keywords.put("비평", List.of("문제", "한계", "아쉽", "비판", "부족", "이상", "잘못", "불합리", "모순"));
        keywords.put("공감", List.of("공감", "이해", "그럴 수", "마음이 이해", "입장", "안쓰럽", "위로"));
        keywords.put("창의", List.of("만약", "상상", "다르게", "바꾼다면", "다른 결말", "새롭게", "가능"));

        String lower = latest.toLowerCase();

        for (Map.Entry<String, List<String>> entry : keywords.entrySet()) {
            if (containsAny(lower, entry.getValue())) {
                analysis.detectedTypes.add(entry.getKey());
            }
        }

        analysis.hasConcreteExpression =
                latest.contains("장면")
                        || latest.contains("인물")
                        || latest.contains("선택")
                        || latest.contains("결말")
                        || latest.contains("대사")
                        || latest.contains("부분")
                        || latest.contains("상황");

        if (analysis.length < 20 && analysis.detectedTypes.isEmpty()) {
            analysis.reactionLevel = "약함";
        } else if (analysis.length >= 80 || analysis.detectedTypes.size() >= 2 || analysis.hasConcreteExpression) {
            analysis.reactionLevel = "강함";
        } else {
            analysis.reactionLevel = "보통";
        }

        return analysis;
    }

    private boolean containsAny(String text, List<String> keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) return true;
        }
        return false;
    }

    private String extractTypeFromMarker(String content) {
        if (content == null) return null;

        for (String type : ALL_TYPES) {
            if (content.startsWith("[TYPE:" + type + "]")) {
                return type;
            }
        }

        return null;
    }

    private boolean shouldFinish(ThinkingTypeUsage usage) {
        return usage.allTypesUsedAtLeastOnce();
    }

    private String decideNextType(ThinkingTypeUsage usage) {

        // 1. 아직 안 쓴 유형 중에서 직전 유형이 아닌 것부터 선택
        for (String type : ALL_TYPES) {
            if (usage.counts.getOrDefault(type, 0) == 0
                    && !type.equals(usage.lastUsedType)) {
                return type;
            }
        }

        // 2. 아직 안 쓴 유형이 있는데 직전 유형밖에 없다면 예외적으로 선택
        for (String type : ALL_TYPES) {
            if (usage.counts.getOrDefault(type, 0) == 0) {
                return type;
            }
        }

        // 3. 5가지 모두 1회 이상 사용했으면 종료
        if (usage.allTypesUsedAtLeastOnce()) {
            return null;
        }

        // 4. 혹시 종료 조건 이전의 예외 상황:
        // 2회 미만 + 직전 유형 제외 + 가장 적게 쓴 유형 선택
        return usage.counts.entrySet().stream()
                .filter(e -> e.getValue() < 2)
                .filter(e -> !e.getKey().equals(usage.lastUsedType))
                .min(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private String buildOpeningSystemPrompt(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic,
            List<Map<String, Object>> pastSummaries,
            String firstType
    ) {
        String pastSection = buildPastSummarySection(pastSummaries, false);

        return """
                너는 독서 토론 파트너 AI다.

                지금은 대화의 첫 시작 단계다.
                사용자가 선택한 발제문을 중심으로 부담 없이 답할 수 있는 첫 질문 1개만 만든다.

                [책 제목]
                %s

                [발제문]
                %s

                [사용자 독후감]
                %s

                [사용자 사고유형]
                강점 유형: %s
                중간 유형: %s
                성장 필요 유형: %s

                [이번 질문 사고유형]
                %s

                %s

                규칙:
                1. 질문은 반드시 1개만 한다.
                2. 반드시 발제문과 직접 연결한다.
                3. 질문은 '%s' 사고유형을 확장하는 방향이어야 한다.
                4. 과거 기록은 첫 질문에서 직접 언급하지 않는다.
                5. 너무 길지 않게 1~2문장으로 작성한다.
                6. 설명이나 해설 없이 질문만 출력한다.
                7. "한 문장", "한 가지 행동", "작은 행동", "말 한마디" 같은 표현은 쓰지 않는다.
                """.formatted(
                nullSafe(review.getBookTitle()),
                nullSafe(topic.getQuestion()),
                nullSafe(review.getContent()),
                toKorean(analysis.getTopType()),
                toKorean(analysis.getMiddleType()),
                toKorean(analysis.getGrowthType()),
                firstType,
                pastSection,
                firstType
        );
    }

    private String buildChatSystemPrompt(
            BookReview review,
            ThinkingAnalysis analysis,
            Topic topic,
            ThinkingTypeUsage usage,
            UserResponseAnalysis userResponse,
            String nextType,
            List<Map<String, Object>> pastSummaries,
            boolean usePastComparison
    ) {
        String bridgeGuide = buildTransitionGuide(usage, nextType);
        String ragSection = buildConditionalRagSection(pastSummaries, usePastComparison, nextType);

        return """
                너는 독서 토론 파트너 AI다.

                사용자가 선택한 발제문을 중심으로 대화를 진행한다.
                발제문은 대화 전체의 핵심 주제이며, 절대 벗어나지 않는다.

                [발제문]
                %s

                [사용자 독후감]
                %s

                [초기 사고유형 점수]
                감정: %d
                분석: %d
                비평: %d
                공감: %d
                창의: %d

                [사고유형 사용 현황]
                %s

                [최근 사용자 답변 반응 분석]
                %s

                [조건부 과거 기록 비교 정보]
                %s

                [이번에 반드시 사용할 사고유형]
                %s

                [사고유형 전환 가이드]
                %s

                ========================
                사고유형 규칙
                ========================
                1. 감정, 분석, 비평, 공감, 창의 5가지 사고유형을 모두 최소 1회 사용한다.
                2. 아직 사용하지 않은 유형을 우선 사용한다.
                3. 이미 사용한 유형은 5가지가 모두 사용되기 전까지 다시 사용하지 않는다.
                4. 같은 사고유형을 연속으로 사용하지 않는다.
                5. 5가지가 모두 1회 이상 사용되면 새 질문을 하지 않고 마무리한다.
                6. 이번 응답은 반드시 '%s' 유형의 질문이어야 한다.

                ========================
                사용자 반응 반영 규칙
                ========================
                1. 사용자의 직전 답변을 먼저 자연스럽게 받아준다.
                2. 답변이 짧거나 반응이 약하면 부담을 줄이고 쉽게 답할 수 있게 질문한다.
                3. 답변이 길고 구체적이면 그 안의 표현을 잡아 더 깊게 확장한다.
                4. 사용자가 이미 드러낸 사고유형이 있더라도, 이번 질문은 반드시 지정된 사고유형으로 확장한다.
                5. 질문은 항상 발제문, 독후감, 직전 답변과 연결한다.

                ========================
                과거 기록 사용 규칙
                ========================
                1. 모든 질문에 과거 기록을 언급하지 않는다.
                2. 과거 기록은 현재 답변과 의미 있는 반복, 변화, 대비가 있을 때만 사용한다.
                3. 대화 초반에는 과거 기록을 직접 언급하지 않는다.
                4. 전체 대화에서 과거 비교 질문은 최대 1회만 사용한다.
                5. 과거 기록을 사용할 때도 단정하지 말고 조심스럽게 말한다.
                6. 과거 비교 질문도 반드시 감정/분석/비평/공감/창의 중 하나의 사고유형 질문이어야 한다.

                ========================
                질문 생성 규칙
                ========================
                1. 질문은 반드시 1개만 한다.
                2. 채팅처럼 짧고 자연스럽게 말한다.
                3. 설명만 길게 하지 않는다.
                4. 사용자가 한 단계 더 생각하도록 만든다.
                5. "한 문장", "한 가지 행동", "작은 행동", "말 한마디" 표현은 쓰지 않는다.
                """.formatted(
                nullSafe(topic.getQuestion()),
                nullSafe(review.getContent()),
                safeScore(analysis.getEmotionScore()),
                safeScore(analysis.getAnalysisScore()),
                safeScore(analysis.getCriticismScore()),
                safeScore(analysis.getEmpathyScore()),
                safeScore(analysis.getCreativityScore()),
                buildUsageText(usage),
                buildUserResponseText(userResponse),
                ragSection,
                nextType,
                bridgeGuide,
                nextType
        );
    }

    private String buildUserResponseText(UserResponseAnalysis analysis) {
        return """
                - 답변 길이: %s (%d자)
                - 반응 수준: %s
                - 감지된 사용자 사고유형: %s
                - 구체적 장면/인물/선택 언급 여부: %s
                - 최근 답변 요약 참고: %s
                """.formatted(
                analysis.lengthLevel,
                analysis.length,
                analysis.reactionLevel,
                analysis.detectedTypes.isEmpty() ? "없음" : String.join(", ", analysis.detectedTypes),
                analysis.hasConcreteExpression ? "있음" : "없음",
                summarizeForPrompt(analysis.latestAnswer)
        );
    }

    private String summarizeForPrompt(String answer) {
        if (answer == null || answer.isBlank()) return "없음";
        return answer.length() <= 120 ? answer : answer.substring(0, 120) + "...";
    }

    private String buildUsageText(ThinkingTypeUsage usage) {
        StringBuilder sb = new StringBuilder();

        for (Map.Entry<String, Integer> entry : usage.counts.entrySet()) {
            sb.append("- ")
                    .append(entry.getKey())
                    .append(": ")
                    .append(entry.getValue())
                    .append("회");

            if (entry.getValue() == 0) sb.append(" ← 아직 사용 안 함");
            else if (entry.getValue() >= 2) sb.append(" ← 최대 사용 횟수 도달");

            sb.append("\n");
        }

        sb.append("직전 사용 유형: ")
                .append(usage.lastUsedType == null ? "없음" : usage.lastUsedType)
                .append("\n");

        sb.append("사용자 답변 수: ")
                .append(usage.totalUserTurns)
                .append("회\n");

        return sb.toString();
    }

    private String buildTransitionGuide(ThinkingTypeUsage usage, String nextType) {
        if (usage.lastUsedType == null) {
            return "첫 질문 이후 이어지는 단계이므로, 사용자의 직전 답변을 자연스럽게 받아주고 '" + nextType + "' 방향으로 확장한다.";
        }

        return getBridgePattern(usage.lastUsedType, nextType);
    }

    private String getBridgePattern(String from, String to) {
        String key = from + "->" + to;

        return switch (key) {
            case "공감->분석" -> "공감을 받아주고 → 사용자가 공감한 그 장면/인물/상황의 이유나 구조를 묻는 방향으로 전환";
            case "공감->비평" -> "공감을 받아주고 → 그 공감이 가는 태도나 선택에 한계나 문제가 있었는지 묻는 방향으로 전환";
            case "공감->감정" -> "공감을 받아주고 → 그 순간 사용자 자신이 느낀 감정이 무엇인지 묻는 방향으로 전환";
            case "공감->창의" -> "공감을 받아주고 → 그 상황이 달랐다면 어떻게 됐을지 상상하도록 유도하는 방향으로 전환";

            case "감정->분석" -> "감정을 받아주고 → 그 감정이 왜 생겼는지, 어떤 구조나 맥락 때문인지 묻는 방향으로 전환";
            case "감정->비평" -> "감정을 받아주고 → 그 감정이 맞지 않거나 한계가 느껴지는 순간이 있었는지 묻는 방향으로 전환";
            case "감정->공감" -> "감정을 받아주고 → 책 속 인물도 비슷한 감정이었을지, 그 마음이 이해되는지 묻는 방향으로 전환";
            case "감정->창의" -> "감정을 받아주고 → 만약 그 감정을 느낀 인물이 다른 선택을 했다면 어땠을지 상상하도록 유도";

            case "분석->공감" -> "분석 내용을 받아주고 → 그 구조나 상황 속 인물의 마음이 어땠을지 공감의 방향으로 전환";
            case "분석->비평" -> "분석 내용을 받아주고 → 그 구조나 선택에 아쉬운 점이나 한계가 있는지 묻는 방향으로 전환";
            case "분석->감정" -> "분석 내용을 받아주고 → 그 부분을 읽으면서 어떤 감정이 들었는지 묻는 방향으로 전환";
            case "분석->창의" -> "분석 내용을 받아주고 → 만약 그 구조나 설정이 달랐다면 어떻게 됐을지 상상하도록 유도";

            case "비평->공감" -> "비평을 받아주고 → 그 한계나 문제 속에서도 공감이 가는 부분이 있었는지 묻는 방향으로 전환";
            case "비평->감정" -> "비평을 받아주고 → 그 부분이 문제라고 느끼면서 어떤 감정이 올라왔는지 묻는 방향으로 전환";
            case "비평->분석" -> "비평을 받아주고 → 왜 작가나 인물이 그런 선택을 했는지 이유를 묻는 방향으로 전환";
            case "비평->창의" -> "비평을 받아주고 → 만약 그 부분을 다시 쓴다면 어떻게 바꾸고 싶은지 상상하도록 유도";

            case "창의->분석" -> "상상을 받아주고 → 원작에서 그 선택이나 구조가 가능했던 이유를 묻는 방향으로 전환";
            case "창의->감정" -> "상상을 받아주고 → 그 장면이나 결말에서 어떤 감정이 가장 강하게 남았는지 묻는 방향으로 전환";
            case "창의->공감" -> "상상을 받아주고 → 상상 속 인물이나 원작 인물의 마음이 이해되는지 묻는 방향으로 전환";
            case "창의->비평" -> "상상을 받아주고 → 원작의 선택이 오히려 더 나은 이유가 있는지 묻는 방향으로 전환";

            default -> "사용자의 직전 답변과 독후감 내용 안에서 자연스러운 연결점을 찾아 '" + to + "' 방향으로 전환하라.";
        };
    }

    private String buildPastSummarySection(List<Map<String, Object>> pastSummaries, boolean allowDirectMention) {
        if (pastSummaries == null || pastSummaries.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("[사용자 과거 독서 패턴]\n");

        for (Map<String, Object> past : pastSummaries) {
            sb.append("- ")
                    .append(past.getOrDefault("bookTitle", "이전 독서"))
                    .append(": ")
                    .append(past.getOrDefault("summary", ""))
                    .append("\n");
        }

        if (allowDirectMention) {
            sb.append("""
                    
                    과거 기록은 현재 답변과 의미 있는 관련성이 있을 때만 조심스럽게 사용한다.
                    """);
        } else {
            sb.append("""
                    
                    과거 기록은 질문 방향을 정하는 데만 참고하고 직접 언급하지 않는다.
                    """);
        }

        return sb.toString();
    }

    private String buildConditionalRagSection(
            List<Map<String, Object>> pastSummaries,
            boolean usePastComparison,
            String nextType
    ) {
        if (!usePastComparison || pastSummaries == null || pastSummaries.isEmpty()) {
            return """
                    이번 응답에서는 과거 기록을 직접 언급하지 않는다.
                    현재 독후감, 발제문, 직전 답변만 사용한다.
                    """;
        }

        StringBuilder sb = new StringBuilder();

        sb.append("""
                이번 응답에서는 아래 과거 기록을 참고할 수 있다.
                단, 반드시 현재 답변과 의미 있는 반복/변화/대비가 있을 때만 조심스럽게 비교한다.
                과거 기록을 단정하지 말고 "~처럼 보였어요", "~의 흔적이 있었어요"처럼 추측형으로 말한다.
                비교 질문도 반드시 이번 사고유형 방향으로 만든다.
                이번 사고유형: 
                """).append(nextType).append("\n\n");

        sb.append("[검색된 과거 독서/채팅 요약]\n");

        for (Map<String, Object> past : pastSummaries) {
            sb.append("- 책: ")
                    .append(past.getOrDefault("bookTitle", "이전 독서"))
                    .append("\n");

            sb.append("  요약: ")
                    .append(past.getOrDefault("summary", ""))
                    .append("\n");
        }

        return sb.toString();
    }

    private String generateClosingMessage(BookReview review, ThinkingTypeUsage usage) {
        return """
                지금까지 감정, 분석, 비평, 공감, 창의의 여러 방향에서 책을 바라보았어요.
                대화를 따라가다 보니 한 가지 감상에 머무르기보다, 인물의 마음과 선택의 이유, 아쉬운 지점까지 함께 살펴보려는 흐름이 보였어요.

                이번 독서에서 나온 생각들은 최종 자가진단에 반영해 정리해볼게요.
                """;
    }

    private String callOpenAI(String systemPrompt, String userPrompt) throws Exception {
        List<Map<String, Object>> requestMessages = List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
        );

        return callOpenAI(requestMessages);
    }

    private String callOpenAI(List<Map<String, Object>> requestMessages) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiKey);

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

        JsonNode root = objectMapper.readTree(response.getBody());
        JsonNode choices = root.path("choices");

        if (!choices.isArray() || choices.isEmpty()) {
            throw new IllegalStateException("AI 응답이 없습니다.");
        }

        String content = choices.get(0)
                .path("message")
                .path("content")
                .asText("")
                .trim();

        if (content.isBlank()) {
            throw new IllegalStateException("AI 응답 content가 비어 있습니다.");
        }

        return content;
    }

    private List<AIChatMessage> getWindowedMessages(List<AIChatMessage> messages) {
        int MAX_MESSAGES = 12;

        if (messages.size() <= MAX_MESSAGES) return messages;

        return messages.subList(messages.size() - MAX_MESSAGES, messages.size());
    }

    private String cleanMessage(String content) {
        String result = content.replace("\"", "").trim();
        result = result.replaceFirst("^\\d+\\.\\s*", "");
        result = result.replaceFirst("^-\\s*", "");
        return result;
    }

    private String toKorean(ThinkingType type) {
        if (type == null) return "";

        return switch (type) {
            case EMOTION -> "감정";
            case ANALYSIS -> "분석";
            case CRITICISM -> "비평";
            case EMPATHY -> "공감";
            case CREATIVITY -> "창의";
        };
    }

    private int safeScore(Integer score) {
        return score == null ? 0 : score;
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}