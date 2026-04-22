package com.example.Yuhbaek.service.diagnosis;

import com.example.Yuhbaek.dto.diagnosis.DiagnosisCompleteResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisHistoryItemResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisLatestResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisRadarResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisTrendResponse;
import com.example.Yuhbaek.dto.diagnosis.DiagnosisTrendSummaryResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.aichat.AIChatMessage;
import com.example.Yuhbaek.entity.aichat.AIChatRoom;
import com.example.Yuhbaek.entity.aichat.MessageRole;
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
import com.example.Yuhbaek.service.thinking.UserStrategyWeightService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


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

        ScoreResult chatScore = calculateChatScores(messages);
        ScoreResult finalScore = mergeScores(initial, selectedTopic, chatScore);

        room.close();
        aiChatRoomRepository.save(room);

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
                .summaryComment(buildSummaryComment(initial, finalScore))
                .build();

        FinalDiagnosis saved = finalDiagnosisRepository.save(diagnosis);

        // 채팅 점수 Map 변환 후 가중치 업데이트
        Map<ThinkingType, Integer> chatScoreMap = new EnumMap<>(ThinkingType.class);
        chatScoreMap.put(ThinkingType.EMOTION,    chatScore.emotionScore());
        chatScoreMap.put(ThinkingType.ANALYSIS,   chatScore.analysisScore());
        chatScoreMap.put(ThinkingType.CRITICISM,  chatScore.criticismScore());
        chatScoreMap.put(ThinkingType.EMPATHY,    chatScore.empathyScore());
        chatScoreMap.put(ThinkingType.CREATIVITY, chatScore.creativityScore());

        userStrategyWeightService.updateWeights(room.getUserId(), chatScoreMap);

        log.info("최종 자가진단 생성 완료 - roomId: {}, reviewId: {}", roomId, room.getReviewId());

        return toCompleteResponse(saved);
    }

    @Transactional(readOnly = true)
    public DiagnosisLatestResponse getLatestDiagnosis(Long userId) {
        FinalDiagnosis diagnosis = finalDiagnosisRepository.findTopByUserIdOrderByCreatedAtDesc(userId)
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
                .build();
    }

    @Transactional(readOnly = true)
    public List<DiagnosisHistoryItemResponse> getHistory(Long userId) {
        List<FinalDiagnosis> diagnoses = finalDiagnosisRepository.findTop10ByUserIdOrderByCreatedAtDesc(userId);

        List<DiagnosisHistoryItemResponse> result = new ArrayList<>();

        for (FinalDiagnosis diagnosis : diagnoses) {
            BookReview review = bookReviewRepository.findById(diagnosis.getReviewId())
                    .orElse(null);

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
        FinalDiagnosis diagnosis = finalDiagnosisRepository.findTopByUserIdOrderByCreatedAtDesc(userId)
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

        List<FinalDiagnosis> ordered = new ArrayList<>(diagnoses);
        ordered.sort(Comparator.comparing(FinalDiagnosis::getCreatedAt));

        List<String> books = new ArrayList<>();
        List<Integer> emotionScores = new ArrayList<>();
        List<Integer> analysisScores = new ArrayList<>();
        List<Integer> criticismScores = new ArrayList<>();
        List<Integer> empathyScores = new ArrayList<>();
        List<Integer> creativityScores = new ArrayList<>();

        for (FinalDiagnosis diagnosis : ordered) {
            BookReview review = bookReviewRepository.findById(diagnosis.getReviewId())
                    .orElse(null);

            books.add(review != null ? review.getBookTitle() : "알 수 없는 책");
            emotionScores.add(diagnosis.getFinalEmotionScore());
            analysisScores.add(diagnosis.getFinalAnalysisScore());
            criticismScores.add(diagnosis.getFinalCriticismScore());
            empathyScores.add(diagnosis.getFinalEmpathyScore());
            creativityScores.add(diagnosis.getFinalCreativityScore());
        }

        DiagnosisTrendSummaryResponse summary = DiagnosisTrendSummaryResponse.builder()
                .emotion(buildTrendComment("감정형", emotionScores))
                .analysis(buildTrendComment("분석형", analysisScores))
                .criticism(buildTrendComment("비평형", criticismScores))
                .empathy(buildTrendComment("공감형", empathyScores))
                .creativity(buildTrendComment("창의형", creativityScores))
                .build();

        return DiagnosisTrendResponse.builder()
                .books(books)
                .emotionScores(emotionScores)
                .analysisScores(analysisScores)
                .criticismScores(criticismScores)
                .empathyScores(empathyScores)
                .creativityScores(creativityScores)
                .summary(summary)
                .build();
    }

    private DiagnosisCompleteResponse toCompleteResponse(FinalDiagnosis diagnosis) {
        return DiagnosisCompleteResponse.builder()
                .reviewId(diagnosis.getReviewId())
                .roomId(diagnosis.getRoomId())
                .initialEmotionScore(diagnosis.getInitialEmotionScore())
                .initialAnalysisScore(diagnosis.getInitialAnalysisScore())
                .initialCriticismScore(diagnosis.getInitialCriticismScore())
                .initialEmpathyScore(diagnosis.getInitialEmpathyScore())
                .initialCreativityScore(diagnosis.getInitialCreativityScore())
                .finalEmotionScore(diagnosis.getFinalEmotionScore())
                .finalAnalysisScore(diagnosis.getFinalAnalysisScore())
                .finalCriticismScore(diagnosis.getFinalCriticismScore())
                .finalEmpathyScore(diagnosis.getFinalEmpathyScore())
                .finalCreativityScore(diagnosis.getFinalCreativityScore())
                .topType(diagnosis.getTopType())
                .middleType(diagnosis.getMiddleType())
                .growthType(diagnosis.getGrowthType())
                .summaryComment(diagnosis.getSummaryComment())
                .build();
    }

    private ScoreResult calculateChatScores(List<AIChatMessage> messages) {
        StringBuilder sb = new StringBuilder();

        for (AIChatMessage message : messages) {
            if (message.getRole() == MessageRole.USER) {
                sb.append(message.getContent()).append(" ");
            }
        }

        String text = sb.toString().toLowerCase();

        Map<ThinkingType, Integer> scores = new EnumMap<>(ThinkingType.class);
        for (ThinkingType type : ThinkingType.values()) {
            scores.put(type, 20);
        }

        addKeywordScores(text, scores, ThinkingType.EMOTION, List.of(
                "슬펐", "기뻤", "행복", "감동", "마음", "눈물", "설렜", "두려", "불안", "화가", "즐거", "외롭"
        ));

        addKeywordScores(text, scores, ThinkingType.ANALYSIS, List.of(
                "이유", "원인", "구조", "전개", "의미", "상징", "분석", "관계", "맥락", "의도", "논리", "설명"
        ));

        addKeywordScores(text, scores, ThinkingType.CRITICISM, List.of(
                "아쉽", "부족", "문제", "한계", "비판", "설득력", "모순", "불필요", "약하", "개선"
        ));

        addKeywordScores(text, scores, ThinkingType.EMPATHY, List.of(
                "이해", "공감", "입장", "마음이 갔", "비슷", "나도", "함께", "위로", "안타까", "닮았"
        ));

        addKeywordScores(text, scores, ThinkingType.CREATIVITY, List.of(
                "상상", "만약", "새롭", "다르게", "창의", "독특", "흥미롭", "재미있", "그려", "떠올랐"
        ));

        List<Map.Entry<ThinkingType, Integer>> sorted = scores.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .collect(Collectors.toList());

        return new ScoreResult(
                clamp(scores.get(ThinkingType.EMOTION)),
                clamp(scores.get(ThinkingType.ANALYSIS)),
                clamp(scores.get(ThinkingType.CRITICISM)),
                clamp(scores.get(ThinkingType.EMPATHY)),
                clamp(scores.get(ThinkingType.CREATIVITY)),
                sorted.get(0).getKey(),
                sorted.get(2).getKey(),
                sorted.get(sorted.size() - 1).getKey()
        );
    }

    private ScoreResult mergeScores(ThinkingAnalysis initial, Topic selectedTopic, ScoreResult chatScore) {
        Map<ThinkingType, Integer> merged = new EnumMap<>(ThinkingType.class);

        merged.put(ThinkingType.EMOTION,
                clamp((int) Math.round(initial.getEmotionScore() * 0.5 + chatScore.emotionScore() * 0.4)));
        merged.put(ThinkingType.ANALYSIS,
                clamp((int) Math.round(initial.getAnalysisScore() * 0.5 + chatScore.analysisScore() * 0.4)));
        merged.put(ThinkingType.CRITICISM,
                clamp((int) Math.round(initial.getCriticismScore() * 0.5 + chatScore.criticismScore() * 0.4)));
        merged.put(ThinkingType.EMPATHY,
                clamp((int) Math.round(initial.getEmpathyScore() * 0.5 + chatScore.empathyScore() * 0.4)));
        merged.put(ThinkingType.CREATIVITY,
                clamp((int) Math.round(initial.getCreativityScore() * 0.5 + chatScore.creativityScore() * 0.4)));

        switch (selectedTopic.getTopicRole()) {
            case TOP -> merged.put(selectedTopic.getThinkingType(),
                    clamp(merged.get(selectedTopic.getThinkingType()) + 3));
            case MIDDLE -> merged.put(selectedTopic.getThinkingType(),
                    clamp(merged.get(selectedTopic.getThinkingType()) + 4));
            case GROWTH -> merged.put(selectedTopic.getThinkingType(),
                    clamp(merged.get(selectedTopic.getThinkingType()) + 6));
        }

        List<Map.Entry<ThinkingType, Integer>> sorted = merged.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .collect(Collectors.toList());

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

    private String buildSummaryComment(ThinkingAnalysis initial, ScoreResult finalScore) {
        int emotionDiff = finalScore.emotionScore() - initial.getEmotionScore();
        int analysisDiff = finalScore.analysisScore() - initial.getAnalysisScore();
        int criticismDiff = finalScore.criticismScore() - initial.getCriticismScore();
        int empathyDiff = finalScore.empathyScore() - initial.getEmpathyScore();
        int creativityDiff = finalScore.creativityScore() - initial.getCreativityScore();

        ThinkingType maxGrowthType = ThinkingType.EMOTION;
        int maxDiff = emotionDiff;

        if (analysisDiff > maxDiff) {
            maxDiff = analysisDiff;
            maxGrowthType = ThinkingType.ANALYSIS;
        }
        if (criticismDiff > maxDiff) {
            maxDiff = criticismDiff;
            maxGrowthType = ThinkingType.CRITICISM;
        }
        if (empathyDiff > maxDiff) {
            maxDiff = empathyDiff;
            maxGrowthType = ThinkingType.EMPATHY;
        }
        if (creativityDiff > maxDiff) {
            maxDiff = creativityDiff;
            maxGrowthType = ThinkingType.CREATIVITY;
        }

        if (maxDiff <= 0) {
            return "이번 대화에서는 기존 사고스타일이 안정적으로 유지되었습니다.";
        }

        return "이전보다 " + toKorean(maxGrowthType) + " 사고가 " + maxDiff + "점 상승했습니다.";
    }

    private String buildTrendComment(String typeName, List<Integer> scores) {
        if (scores.isEmpty()) {
            return typeName + " 데이터가 없습니다.";
        }

        if (scores.size() == 1) {
            return typeName + "은 현재 " + scores.get(0) + "점입니다.";
        }

        int last = scores.get(scores.size() - 1);
        int prev = scores.get(scores.size() - 2);
        int diff = last - prev;

        if (diff > 0) {
            return typeName + "은 이전 책보다 " + diff + "점 상승했습니다.";
        } else if (diff < 0) {
            return typeName + "은 이전 책보다 " + Math.abs(diff) + "점 감소했습니다.";
        } else {
            return typeName + "은 이전 책과 같은 수준을 유지했습니다.";
        }
    }

    private void addKeywordScores(
            String text,
            Map<ThinkingType, Integer> scores,
            ThinkingType type,
            List<String> keywords
    ) {
        int add = 0;
        for (String keyword : keywords) {
            if (text.contains(keyword.toLowerCase())) {
                add += 10;
            }
        }
        scores.put(type, scores.get(type) + add);
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private String toKorean(ThinkingType type) {
        return switch (type) {
            case EMOTION -> "감정형";
            case ANALYSIS -> "분석형";
            case CRITICISM -> "비평형";
            case EMPATHY -> "공감형";
            case CREATIVITY -> "창의형";
        };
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