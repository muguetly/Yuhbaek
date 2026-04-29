package com.example.Yuhbaek.service.aichat;

import com.example.Yuhbaek.dto.topic.TopicResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.repository.topic.TopicRepository;
import com.example.Yuhbaek.repository.thinking.ThinkingAnalysisRepository;
import com.example.Yuhbaek.service.thinking.ThinkingAnalysisService;
import com.example.Yuhbaek.service.topic.TopicService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AIChatPreparationService {

    private final BookReviewRepository bookReviewRepository;
    private final ThinkingAnalysisRepository thinkingAnalysisRepository;
    private final TopicRepository topicRepository;
    private final ThinkingAnalysisService thinkingAnalysisService;
    private final TopicService topicService;

    @Transactional
    public List<TopicResponse> prepareTopics(Long reviewId) {
        BookReview review = bookReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다."));

        if (!thinkingAnalysisRepository.existsByReviewId(reviewId)) {
            log.info("사고유형 분석 없음 - 새로 생성, reviewId: {}", reviewId);
            thinkingAnalysisService.analyzeReview(reviewId);
        } else {
            log.info("기존 사고유형 분석 재사용, reviewId: {}", reviewId);
        }

        if (!topicRepository.findByReviewIdOrderByIdAsc(reviewId).isEmpty()) {
            log.info("기존 발제문 재사용, reviewId: {}", reviewId);
            return topicService.getTopics(reviewId);
        }

        log.info("발제문 없음 - 새로 생성, reviewId: {}, bookTitle: {}", reviewId, review.getBookTitle());
        return topicService.generateTopics(reviewId);
    }
}