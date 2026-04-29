package com.example.Yuhbaek.service.diagnosis;

import com.example.Yuhbaek.dto.diagnosis.DiagnosisCompleteResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisHistoryItemResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisLatestResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisRadarResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisTrendItemResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisTrendResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisTrendSummaryResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.MyPage.UserReadCompletion;
import com.example.Yuhbaek.entity.aichat.AIChatMessage;
import com.example.Yuhbaek.entity.aichat.AIChatRoom;
import com.example.Yuhbaek.entity.diagnosis.FinalDiagnosis;
import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.entity.topic.Topic;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.repository.aichat.AIChatMessageRepository;
import com.example.Yuhbaek.repository.aichat.AIChatRoomRepository;
import com.example.Yuhbaek.repository.diagnosis.FinalDiagnosisRepository;
import com.example.Yuhbaek.repository.thinking.ThinkingAnalysisRepository;
import com.example.Yuhbaek.repository.topic.TopicRepository;
import com.example.Yuhbaek.service.MyPage.ReadCompletionService;
import com.example.Yuhbaek.service.rag.EmbeddingService;
import com.example.Yuhbaek.service.rag.PineconeService;
import com.example.Yuhbaek.service.thinking.UserStrategyWeightService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class FinalDiagnosisService {

    private final FinalDiagnosisRepository finalDiagnosisRepository;
    private final AIChatRoomRepository aiChatRoomRepository;
    private final AIChatMessageRepository aiChatMessageRepository;
    private final BookReviewRepository bookReviewRepository;
    private final ThinkingAnalysisRepository thinkingAnalysisRepository;
    private final TopicRepository topicRepository;
    private final UserStrategyWeightService userStrategyWeightService;
    private final ReadCompletionService readCompletionService;
    private final DiagnosisNarrativeGenerationService diagnosisNarrativeGenerationService;
    private final EmbeddingService embeddingService;
    private final PineconeService pineconeService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Transactional
    public DiagnosisCompleteResponse completeDiagnosis(Long roomId) {
        AIChatRoom room = aiChatRoomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("채팅방을 찾을 수 없습니다."));

        if (finalDiagnosisRepository.existsByRoomId(roomId)) {
            throw new IllegalArgumentException("이미 최종 자가진단이 생성된 채팅방입니다.");
        }

        BookReview review = bookReviewRepository.findById(room.getReviewId())
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다."));

        ThinkingAnalysis initial = thinkingAnalysisRepository.findByReviewId(room.getReviewId())
                .orElseThrow(() -> new IllegalArgumentException("초기 사고유형 분석 결과가 없습니다."));

        Topic selectedTopic = topicRepository.findById(room.getTopicId())
                .orElseThrow(() -> new IllegalArgumentException("선택한 발제문을 찾을 수 없습니다."));

        List<AIChatMessage> messages = aiChatMessageRepository.findByRoomIdOrderByCreatedAtAsc(roomId);

        if (messages.isEmpty()) {
            throw new IllegalArgumentException("채팅 로그가 없습니다.");
        }

        room.close();
        aiChatRoomRepository.save(room);

        // Pinecone에서 과거 유사 요약본 검색
        List<Map<String, Object>> pastSummaries = List.of();
        try {
            String currentText = review.getContent();
            if (currentText != null && !currentText.isBlank()) {
                List<Double> currentVector = embeddingService.embed(currentText);
                pastSummaries = pineconeService.query(
                        currentVector,
                        3,
                        String.valueOf(room.getUserId())
                );
                String currentReviewId = "review_" + room.getReviewId();
                pastSummaries = pastSummaries.stream()
                        .filter(p -> !p.get("id").equals(currentReviewId))
                        .toList();
            }
        } catch (Exception e) {
            log.warn("Pinecone 검색 실패 - 일반 요약으로 진행", e);
        }

        // 임시로 initial 점수로 topType/middleType/growthType 계산
        ScoreResult tempScore = rankByScore(initial);

        // AI로 요약 + 점수 동시에 생성
        DiagnosisNarrativeGenerationService.DiagnosisNarrative narrative =
                diagnosisNarrativeGenerationService.generate(
                        review,
                        selectedTopic,
                        messages,
                        tempScore.topType(),
                        tempScore.middleType(),
                        tempScore.growthType(),
                        pastSummaries
                );

        // AI가 반환한 채팅 점수로 최종 점수 계산
        DiagnosisNarrativeGenerationService.ChatScores chatScores = narrative.getChatScores();
        ScoreResult chatScore = new ScoreResult(
                chatScores.getEmotionScore(),
                chatScores.getAnalysisScore(),
                chatScores.getCriticismScore(),
                chatScores.getEmpathyScore(),
                chatScores.getCreativityScore(),
                ThinkingType.EMOTION,
                ThinkingType.ANALYSIS,
                ThinkingType.CREATIVITY
        );

        ScoreResult finalScore = mergeScores(initial, selectedTopic, chatScore);

        FinalDiagnosis diagnosis = FinalDiagnosis.builder()
                .userId(room.getUserId())
                .reviewId(room.getReviewId())
                .roomId(room.getId())
                .selectedTopicId(selectedTopic.getId())
                .selectedTopicRole(selectedTopic.getTopicRole())
                .selectedThinkingType(selectedTopic.getThinkingType())
                .initialEmotionScore(initial.getEmotionScore())
                .initialAnalysisScore(initial.getAnalysisScore())
                .initialCriticismScore(initial.getCriticismScore())
                .initialEmpathyScore(initial.getEmpathyScore())
                .initialCreativityScore(initial.getCreativityScore())
                .finalEmotionScore(finalScore.emotionScore())
                .finalAnalysisScore(finalScore.analysisScore())
                .finalCriticismScore(finalScore.criticismScore())
                .finalEmpathyScore(finalScore.empathyScore())
                .finalCreativityScore(finalScore.creativityScore())
                .topType(finalScore.topType())
                .middleType(finalScore.middleType())
                .growthType(finalScore.growthType())
                .summaryComment(narrative.getSummaryComment())
                .conversationSummaryJson(toJson(narrative.getConversationSummary()))
                .hashtagsJson(toJson(narrative.getHashtags()))
                .build();

        FinalDiagnosis saved = finalDiagnosisRepository.save(diagnosis);

        Map<ThinkingType, Integer> chatScoreMap = new EnumMap<>(ThinkingType.class);
        chatScoreMap.put(ThinkingType.EMOTION, chatScore.emotionScore());
        chatScoreMap.put(ThinkingType.ANALYSIS, chatScore.analysisScore());
        chatScoreMap.put(ThinkingType.CRITICISM, chatScore.criticismScore());
        chatScoreMap.put(ThinkingType.EMPATHY, chatScore.empathyScore());
        chatScoreMap.put(ThinkingType.CREATIVITY, chatScore.creativityScore());

        userStrategyWeightService.updateWeights(room.getUserId(), chatScoreMap);

        if (review.getBookIsbn() != null && !review.getBookIsbn().isBlank()) {
            readCompletionService.markAsCompleted(
                    room.getUserId(),
                    review.getBookIsbn(),
                    review.getBookTitle(),
                    review.getBookAuthor(),
                    review.getBookCover(),
                    UserReadCompletion.CompletionType.AI_CHAT,
                    roomId
            );
        } else {
            log.warn("독후감에 ISBN 없음 - 완독 처리 생략. roomId: {}, reviewId: {}", roomId, room.getReviewId());
        }

        // 요약본 벡터화해서 Pinecone에 저장
        try {
            String summaryText = String.join(" ", narrative.getConversationSummary());
            if (!summaryText.isBlank()) {
                List<Double> vector = embeddingService.embed(summaryText);

                Map<String, String> metadata = Map.of(
                        "userId", String.valueOf(room.getUserId()),
                        "reviewId", String.valueOf(room.getReviewId()),
                        "bookTitle", review.getBookTitle(),
                        "summary", summaryText
                );

                pineconeService.upsert(
                        "review_" + room.getReviewId(),
                        vector,
                        metadata
                );
            }
        } catch (Exception e) {
            log.warn("Pinecone 벡터 저장 실패 - 진단 저장은 유지됨", e);
        }

        log.info("최종 자가진단 및 완독 저장 완료 - roomId: {}, reviewId: {}", roomId, room.getReviewId());

        return toCompleteResponse(saved, narrative);
    }

    @Transactional(readOnly = true)
    public DiagnosisLatestResponse getLatestDiagnosis(Long userId) {
        FinalDiagnosis diagnosis = finalDiagnosisRepository
                .findTopByUserIdOrderByCreatedAtDesc(userId)
                .orElseThrow(() -> new IllegalArgumentException("최신 자가진단 결과가 없습니다."));

        return DiagnosisLatestResponse.builder()
                .reviewId(diagnosis.getReviewId())
                .roomId(diagnosis.getRoomId())
                .emotionScore(diagnosis.getFinalEmotionScore())
                .analysisScore(diagnosis.getFinalAnalysisScore())
                .criticismScore(diagnosis.getFinalCriticismScore())
                .empathyScore(diagnosis.getFinalEmpathyScore())
                .creativityScore(diagnosis.getFinalCreativityScore())
                .topType(diagnosis.getTopType())
                .middleType(diagnosis.getMiddleType())
                .growthType(diagnosis.getGrowthType())
                .summaryComment(diagnosis.getSummaryComment())
                .conversationSummary(fromJson(diagnosis.getConversationSummaryJson()))
                .hashtags(fromJson(diagnosis.getHashtagsJson()))
                .build();
    }

    @Transactional(readOnly = true)
    public List<DiagnosisHistoryItemResponse> getHistory(Long userId) {
        List<FinalDiagnosis> diagnoses = finalDiagnosisRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId);

        List<DiagnosisHistoryItemResponse> result = new ArrayList<>();

        for (FinalDiagnosis diagnosis : diagnoses) {
            BookReview review = bookReviewRepository.findById(diagnosis.getReviewId()).orElse(null);

            result.add(DiagnosisHistoryItemResponse.builder()
                    .reviewId(diagnosis.getReviewId())
                    .bookTitle(review != null ? review.getBookTitle() : "알 수 없는 책")
                    .emotionScore(diagnosis.getFinalEmotionScore())
                    .analysisScore(diagnosis.getFinalAnalysisScore())
                    .criticismScore(diagnosis.getFinalCriticismScore())
                    .empathyScore(diagnosis.getFinalEmpathyScore())
                    .creativityScore(diagnosis.getFinalCreativityScore())
                    .createdAt(diagnosis.getCreatedAt())
                    .build());
        }

        return result;
    }

    @Transactional(readOnly = true)
    public DiagnosisRadarResponse getRadarDiagnosis(Long userId) {
        FinalDiagnosis diagnosis = finalDiagnosisRepository
                .findTopByUserIdOrderByCreatedAtDesc(userId)
                .orElseThrow(() -> new IllegalArgumentException("최신 자가진단 결과가 없습니다."));

        return DiagnosisRadarResponse.builder()
                .labels(List.of("감정", "분석", "비평", "공감", "창의"))
                .scores(List.of(
                        diagnosis.getFinalEmotionScore(),
                        diagnosis.getFinalAnalysisScore(),
                        diagnosis.getFinalCriticismScore(),
                        diagnosis.getFinalEmpathyScore(),
                        diagnosis.getFinalCreativityScore()
                ))
                .topType(diagnosis.getTopType())
                .middleType(diagnosis.getMiddleType())
                .growthType(diagnosis.getGrowthType())
                .summaryComment(diagnosis.getSummaryComment())
                .build();
    }

    @Transactional(readOnly = true)
    public DiagnosisTrendResponse getTrend(Long userId) {
        List<FinalDiagnosis> diagnoses = finalDiagnosisRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId);

        if (diagnoses.isEmpty()) {
            throw new IllegalArgumentException("자가진단 이력이 없습니다.");
        }

        List<DiagnosisTrendItemResponse> items = new ArrayList<>();

        for (int i = 0; i < diagnoses.size(); i++) {
            FinalDiagnosis current = diagnoses.get(i);
            FinalDiagnosis previous = (i + 1 < diagnoses.size()) ? diagnoses.get(i + 1) : null;

            BookReview review = bookReviewRepository.findById(current.getReviewId()).orElse(null);

            Integer emotionChange = previous != null
                    ? current.getFinalEmotionScore() - previous.getFinalEmotionScore() : null;
            Integer analysisChange = previous != null
                    ? current.getFinalAnalysisScore() - previous.getFinalAnalysisScore() : null;
            Integer criticismChange = previous != null
                    ? current.getFinalCriticismScore() - previous.getFinalCriticismScore() : null;
            Integer empathyChange = previous != null
                    ? current.getFinalEmpathyScore() - previous.getFinalEmpathyScore() : null;
            Integer creativityChange = previous != null
                    ? current.getFinalCreativityScore() - previous.getFinalCreativityScore() : null;

            items.add(DiagnosisTrendItemResponse.builder()
                    .reviewId(current.getReviewId())
                    .bookTitle(review != null ? review.getBookTitle() : "알 수 없는 책")
                    .emotionScore(current.getFinalEmotionScore())
                    .analysisScore(current.getFinalAnalysisScore())
                    .criticismScore(current.getFinalCriticismScore())
                    .empathyScore(current.getFinalEmpathyScore())
                    .creativityScore(current.getFinalCreativityScore())
                    .emotionChange(emotionChange)
                    .analysisChange(analysisChange)
                    .criticismChange(criticismChange)
                    .empathyChange(empathyChange)
                    .creativityChange(creativityChange)
                    .emotionInsight(buildTrendInsight("감정", emotionChange))
                    .analysisInsight(buildTrendInsight("분석", analysisChange))
                    .criticismInsight(buildTrendInsight("비평", criticismChange))
                    .empathyInsight(buildTrendInsight("공감", empathyChange))
                    .creativityInsight(buildTrendInsight("창의", creativityChange))
                    .build());
        }

        DiagnosisTrendSummaryResponse summary = DiagnosisTrendSummaryResponse.builder()
                .emotion(buildOverallTrendComment("감정형", diagnoses, FinalDiagnosis::getFinalEmotionScore))
                .analysis(buildOverallTrendComment("분석형", diagnoses, FinalDiagnosis::getFinalAnalysisScore))
                .criticism(buildOverallTrendComment("비평형", diagnoses, FinalDiagnosis::getFinalCriticismScore))
                .empathy(buildOverallTrendComment("공감형", diagnoses, FinalDiagnosis::getFinalEmpathyScore))
                .creativity(buildOverallTrendComment("창의형", diagnoses, FinalDiagnosis::getFinalCreativityScore))
                .build();

        return DiagnosisTrendResponse.builder()
                .items(items)
                .summary(summary)
                .build();
    }

    private DiagnosisCompleteResponse toCompleteResponse(
            FinalDiagnosis diagnosis,
            DiagnosisNarrativeGenerationService.DiagnosisNarrative narrative) {
        return DiagnosisCompleteResponse.builder()
                .reviewId(diagnosis.getReviewId())
                .roomId(diagnosis.getRoomId())
                .initialEmotionScore(diagnosis.getInitialEmotionScore())
                .initialAnalysisScore(diagnosis.getInitialAnalysisScore())
                .initialCriticismScore(diagnosis.getInitialCriticismScore())
                .initialEmpathyScore(diagnosis.getInitialEmpathyScore())
                .initialCreativityScore(diagnosis.getInitialCreativityScore())
                .emotionScore(diagnosis.getFinalEmotionScore())
                .analysisScore(diagnosis.getFinalAnalysisScore())
                .criticismScore(diagnosis.getFinalCriticismScore())
                .empathyScore(diagnosis.getFinalEmpathyScore())
                .creativityScore(diagnosis.getFinalCreativityScore())
                .topType(diagnosis.getTopType())
                .middleType(diagnosis.getMiddleType())
                .growthType(diagnosis.getGrowthType())
                .summaryComment(diagnosis.getSummaryComment())
                .conversationSummary(narrative != null ? narrative.getConversationSummary() : List.of())
                .hashtags(narrative != null ? narrative.getHashtags() : List.of())
                .build();
    }

    private ScoreResult rankByScore(ThinkingAnalysis initial) {
        Map<ThinkingType, Integer> scores = new EnumMap<>(ThinkingType.class);
        scores.put(ThinkingType.EMOTION,    initial.getEmotionScore());
        scores.put(ThinkingType.ANALYSIS,   initial.getAnalysisScore());
        scores.put(ThinkingType.CRITICISM,  initial.getCriticismScore());
        scores.put(ThinkingType.EMPATHY,    initial.getEmpathyScore());
        scores.put(ThinkingType.CREATIVITY, initial.getCreativityScore());

        List<Map.Entry<ThinkingType, Integer>> sorted = scores.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .toList();

        return new ScoreResult(
                initial.getEmotionScore(),
                initial.getAnalysisScore(),
                initial.getCriticismScore(),
                initial.getEmpathyScore(),
                initial.getCreativityScore(),
                sorted.get(0).getKey(),
                sorted.get(2).getKey(),
                sorted.get(sorted.size() - 1).getKey()
        );
    }

    private ScoreResult mergeScores(ThinkingAnalysis initial, Topic selectedTopic, ScoreResult chatScore) {
        Map<ThinkingType, Integer> merged = new EnumMap<>(ThinkingType.class);

        merged.put(ThinkingType.EMOTION,
                clamp((int) Math.round(initial.getEmotionScore() * 0.4 + chatScore.emotionScore() * 0.6)));
        merged.put(ThinkingType.ANALYSIS,
                clamp((int) Math.round(initial.getAnalysisScore() * 0.4 + chatScore.analysisScore() * 0.6)));
        merged.put(ThinkingType.CRITICISM,
                clamp((int) Math.round(initial.getCriticismScore() * 0.4 + chatScore.criticismScore() * 0.6)));
        merged.put(ThinkingType.EMPATHY,
                clamp((int) Math.round(initial.getEmpathyScore() * 0.4 + chatScore.empathyScore() * 0.6)));
        merged.put(ThinkingType.CREATIVITY,
                clamp((int) Math.round(initial.getCreativityScore() * 0.4 + chatScore.creativityScore() * 0.6)));

        switch (selectedTopic.getTopicRole()) {
            case TOP -> merged.put(
                    selectedTopic.getThinkingType(),
                    clamp(merged.get(selectedTopic.getThinkingType()) + 3));
            case MIDDLE -> merged.put(
                    selectedTopic.getThinkingType(),
                    clamp(merged.get(selectedTopic.getThinkingType()) + 4));
            case GROWTH -> merged.put(
                    selectedTopic.getThinkingType(),
                    clamp(merged.get(selectedTopic.getThinkingType()) + 6));
        }

        List<Map.Entry<ThinkingType, Integer>> sorted = merged.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .toList();

        return new ScoreResult(
                merged.get(ThinkingType.EMOTION),
                merged.get(ThinkingType.ANALYSIS),
                merged.get(ThinkingType.CRITICISM),
                merged.get(ThinkingType.EMPATHY),
                merged.get(ThinkingType.CREATIVITY),
                sorted.get(0).getKey(),
                sorted.get(2).getKey(),
                sorted.get(sorted.size() - 1).getKey()
        );
    }

    private String toJson(List<String> list) {
        try {
            return objectMapper.writeValueAsString(list);
        } catch (JsonProcessingException e) {
            log.warn("JSON 직렬화 실패", e);
            return "[]";
        }
    }

    private List<String> fromJson(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (Exception e) {
            log.warn("JSON 역직렬화 실패", e);
            return List.of();
        }
    }

    private int clamp(Integer value) {
        if (value == null) return 0;
        return Math.max(0, Math.min(100, value));
    }

    private String buildTrendInsight(String typeName, Integer diff) {
        if (diff == null) return "첫 독서 기록이라 이전 책과 직접 비교하긴 어려워요.";
        if (diff > 0) return "이번 책에서는 " + typeName + " 흐름이 이전보다 더 또렷하게 드러났어요.";
        if (diff < 0) return "이번 책에서는 " + typeName + "보다 다른 사고 흐름이 조금 더 두드러졌어요.";
        return "이전 책과 비슷한 " + typeName + " 흐름을 유지했어요.";
    }

    @FunctionalInterface
    private interface ScoreExtractor {
        Integer get(FinalDiagnosis diagnosis);
    }

    private String buildOverallTrendComment(String typeName, List<FinalDiagnosis> diagnoses,
                                            ScoreExtractor extractor) {
        if (diagnoses.isEmpty()) return typeName + " 데이터가 없습니다.";
        if (diagnoses.size() == 1) return typeName + "은 현재 " + extractor.get(diagnoses.get(0)) + "점입니다.";

        int latest = extractor.get(diagnoses.get(0));
        int oldest = extractor.get(diagnoses.get(diagnoses.size() - 1));
        int diff = latest - oldest;

        if (diff > 0) return typeName + "은 최근 독서 흐름에서 점차 강화되고 있어요.";
        if (diff < 0) return typeName + "은 최근 독서 흐름에서 다른 성향에 비해 조금 약해졌어요.";
        return typeName + "은 최근 독서에서도 비교적 안정적으로 유지되고 있어요.";
    }

    private record ScoreResult(
            Integer emotionScore,
            Integer analysisScore,
            Integer criticismScore,
            Integer empathyScore,
            Integer creativityScore,
            ThinkingType topType,
            ThinkingType middleType,
            ThinkingType growthType
    ) {}
}