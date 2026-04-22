package com.example.Yuhbaek.service.topic;

import com.example.Yuhbaek.dto.topic.TopicResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.entity.topic.Topic;
import com.example.Yuhbaek.entity.topic.TopicRole;
import com.example.Yuhbaek.entity.thinking.ThinkingAnalysis;
import com.example.Yuhbaek.entity.thinking.ThinkingType;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.repository.thinking.ThinkingAnalysisRepository;
import com.example.Yuhbaek.repository.topic.TopicRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import com.example.Yuhbaek.service.thinking.UserStrategyWeightService;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class TopicService {

    private final TopicRepository topicRepository;
    private final ThinkingAnalysisRepository thinkingAnalysisRepository;
    private final BookReviewRepository bookReviewRepository;
    private final TopicAiGenerationService topicAiGenerationService;
    private final UserStrategyWeightService userStrategyWeightService;
    private ThinkingType getAdjustedType(Long userId,
                                         ThinkingType defaultType,
                                         boolean isTop) {
        ThinkingType weighted = isTop
                ? userStrategyWeightService.getHighestWeightType(userId)
                : userStrategyWeightService.getLowestWeightType(userId);

        // 가중치 데이터 없으면 기존 분석 결과 사용
        return weighted != null ? weighted : defaultType;
    }

    @Transactional
    public List<TopicResponse> generateTopics(Long reviewId) {
        ThinkingAnalysis analysis = thinkingAnalysisRepository.findByReviewId(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("먼저 독후감 분석을 진행해주세요."));

        BookReview review = bookReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다."));

        topicRepository.deleteByReviewId(reviewId);

        List<Topic> topics = new ArrayList<>();

        ThinkingType topType = getAdjustedType(
                analysis.getUserId(),
                analysis.getTopType(),
                true);

        ThinkingType growthType = getAdjustedType(
                analysis.getUserId(),
                analysis.getGrowthType(),
                false);

        topics.add(createTopic(review, analysis, TopicRole.TOP, topType));
        topics.add(createTopic(review, analysis, TopicRole.MIDDLE,
                analysis.getMiddleType()));
        topics.add(createTopic(review, analysis, TopicRole.GROWTH, growthType));

        List<Topic> saved = topicRepository.saveAll(topics);

        log.info("AI 발제문 생성 완료 - reviewId: {}, userId: {}", reviewId, analysis.getUserId());

        return saved.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<TopicResponse> getTopics(Long reviewId) {
        return topicRepository.findByReviewIdOrderByIdAsc(reviewId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private Topic createTopic(BookReview review, ThinkingAnalysis analysis, TopicRole role, ThinkingType type) {
        String question = topicAiGenerationService.generateQuestion(review, analysis, role, type);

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