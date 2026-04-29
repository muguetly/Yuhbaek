package com.example.Yuhbaek.service.topic;

import com.example.Yuhbaek.dto.topic.TopicResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.topic.Topic;
import com.example.Yuhbaek.entity.topic.TopicRole;
import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.repository.thinking.ThinkingAnalysisRepository;
import com.example.Yuhbaek.repository.thinking.UserStrategyWeightRepository;
import com.example.Yuhbaek.repository.topic.TopicRepository;
import com.example.Yuhbaek.service.rag.EmbeddingService;
import com.example.Yuhbaek.service.rag.PineconeService;
import com.example.Yuhbaek.service.thinking.UserStrategyWeightService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TopicService {

    private final TopicRepository topicRepository;
    private final ThinkingAnalysisRepository thinkingAnalysisRepository;
    private final BookReviewRepository bookReviewRepository;
    private final TopicAiGenerationService topicAiGenerationService;
    private final UserStrategyWeightService userStrategyWeightService;
    private final UserStrategyWeightRepository userStrategyWeightRepository;
    private final EmbeddingService embeddingService;
    private final PineconeService pineconeService;

    @Transactional
    public List<TopicResponse> generateTopics(Long reviewId) {
        ThinkingAnalysis analysis = thinkingAnalysisRepository.findByReviewId(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("먼저 독후감 분석을 진행해주세요."));

        BookReview review = bookReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다."));

        topicRepository.deleteByReviewId(reviewId);

        // 가중치 곱한 점수로 TOP/MIDDLE/GROWTH 결정
        List<ThinkingType> ranked = getRankedTypes(analysis);

        ThinkingType topType    = ranked.get(0);
        ThinkingType middleType = ranked.get(2);
        ThinkingType growthType = ranked.get(4);

        log.info("발제문 타입 결정 - TOP: {}, MIDDLE: {}, GROWTH: {}", topType, middleType, growthType);

        // Pinecone에서 과거 유사 요약본 검색
        List<Map<String, Object>> pastSummaries = List.of();
        try {
            String currentText = review.getContent();
            if (currentText != null && !currentText.isBlank()) {
                List<Double> currentVector = embeddingService.embed(currentText);
                List<Map<String, Object>> results = pineconeService.query(
                        currentVector,
                        3,
                        String.valueOf(analysis.getUserId())
                );
                // 현재 독후감 자신은 제외
                String currentReviewId = "review_" + reviewId;
                pastSummaries = results.stream()
                        .filter(p -> !p.get("id").equals(currentReviewId))
                        .toList();

                log.info("과거 독서 패턴 검색 완료 - userId: {}, 결과: {}개",
                        analysis.getUserId(), pastSummaries.size());
            }
        } catch (Exception e) {
            log.warn("Pinecone 검색 실패 - 기본 발제문 생성으로 진행", e);
        }

        // 발제문 생성 (과거 패턴 반영)
        List<Map<String, Object>> finalPastSummaries = pastSummaries;
        List<Topic> topics = new ArrayList<>();
        topics.add(createTopic(review, analysis, TopicRole.TOP, topType, finalPastSummaries));
        topics.add(createTopic(review, analysis, TopicRole.MIDDLE, middleType, finalPastSummaries));
        topics.add(createTopic(review, analysis, TopicRole.GROWTH, growthType, finalPastSummaries));

        List<Topic> saved = topicRepository.saveAll(topics);

        log.info("AI 발제문 생성 완료 - reviewId: {}, userId: {}", reviewId, analysis.getUserId());

        return saved.stream().map(this::toResponse).toList();
    }

    private List<ThinkingType> getRankedTypes(ThinkingAnalysis analysis) {
        Long userId = analysis.getUserId();

        Map<ThinkingType, Double> weights = new EnumMap<>(ThinkingType.class);
        for (ThinkingType type : ThinkingType.values()) {
            weights.put(type, getWeight(userId, type));
        }

        Map<ThinkingType, Integer> rawScores = new EnumMap<>(ThinkingType.class);
        rawScores.put(ThinkingType.EMOTION,    analysis.getEmotionScore());
        rawScores.put(ThinkingType.ANALYSIS,   analysis.getAnalysisScore());
        rawScores.put(ThinkingType.CRITICISM,  analysis.getCriticismScore());
        rawScores.put(ThinkingType.EMPATHY,    analysis.getEmpathyScore());
        rawScores.put(ThinkingType.CREATIVITY, analysis.getCreativityScore());

        Map<ThinkingType, Double> weightedScores = new EnumMap<>(ThinkingType.class);
        for (ThinkingType type : ThinkingType.values()) {
            weightedScores.put(type, rawScores.get(type) * weights.get(type));
        }

        log.info("가중치 적용 점수: {}", weightedScores);

        List<ThinkingType> ranked = weightedScores.entrySet().stream()
                .sorted((a, b) -> {
                    int scoreCompare = Double.compare(b.getValue(), a.getValue());
                    if (scoreCompare != 0) return scoreCompare;

                    int rawCompare = Integer.compare(
                            rawScores.get(b.getKey()),
                            rawScores.get(a.getKey())
                    );
                    if (rawCompare != 0) return rawCompare;

                    return a.getKey().name().compareTo(b.getKey().name());
                })
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());

        ensureDistinct(ranked, rawScores);

        return ranked;
    }

    private void ensureDistinct(List<ThinkingType> ranked, Map<ThinkingType, Integer> rawScores) {
        ThinkingType top    = ranked.get(0);
        ThinkingType middle = ranked.get(2);
        ThinkingType growth = ranked.get(4);

        if (growth.equals(top) || growth.equals(middle)) {
            log.warn("GROWTH 타입 중복 감지 - fallback 적용");

            ThinkingType fallbackGrowth = rawScores.entrySet().stream()
                    .filter(e -> !e.getKey().equals(top) && !e.getKey().equals(middle))
                    .min(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(ranked.get(4));

            ranked.set(4, fallbackGrowth);
            log.info("GROWTH fallback 적용: {}", fallbackGrowth);
        }

        if (top.equals(middle) || top.equals(ranked.get(4))) {
            log.warn("TOP 타입 중복 감지 - fallback 적용");

            ThinkingType fallbackTop = rawScores.entrySet().stream()
                    .filter(e -> !e.getKey().equals(ranked.get(2)) && !e.getKey().equals(ranked.get(4)))
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(ranked.get(0));

            ranked.set(0, fallbackTop);
            log.info("TOP fallback 적용: {}", fallbackTop);
        }
    }

    private double getWeight(Long userId, ThinkingType type) {
        return userStrategyWeightRepository
                .findByUserIdAndThinkingType(userId, type)
                .map(w -> w.getWeight())
                .orElse(1.0);
    }

    @Transactional(readOnly = true)
    public List<TopicResponse> getTopics(Long reviewId) {
        return topicRepository.findByReviewIdOrderByIdAsc(reviewId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private Topic createTopic(BookReview review, ThinkingAnalysis analysis,
                              TopicRole role, ThinkingType type,
                              List<Map<String, Object>> pastSummaries) {
        String question = topicAiGenerationService.generateQuestion(
                review, analysis, role, type, pastSummaries);

        return Topic.builder()
                .reviewId(analysis.getReviewId())
                .userId(analysis.getUserId())
                .topicRole(role)
                .thinkingType(type)
                .question(question)
                .build();
    }

    private TopicResponse toResponse(Topic topic) {
        return TopicResponse.builder()
                .id(topic.getId())
                .reviewId(topic.getReviewId())
                .userId(topic.getUserId())
                .topicRole(topic.getTopicRole())
                .thinkingType(topic.getThinkingType())
                .question(topic.getQuestion())
                .build();
    }
}