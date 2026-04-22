package com.example.Yuhbaek.service.BookReview;

import com.example.Yuhbaek.dto.BookReview.BookReviewCreateRequest;
import com.example.Yuhbaek.dto.BookReview.BookReviewUpdateRequest;
import com.example.Yuhbaek.dto.BookReview.BookReviewResponse;
import com.example.Yuhbaek.entity.BookReview.BookReview;
import com.example.Yuhbaek.repository.BookReview.BookReviewRepository;
import com.example.Yuhbaek.service.thinking.ThinkingAnalysisService;
import com.example.Yuhbaek.service.topic.TopicService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookReviewService {

    private final BookReviewRepository bookReviewRepository;
    private final ThinkingAnalysisService thinkingAnalysisService;
    private final TopicService topicService;

    @Transactional
    public BookReviewResponse createReview(BookReviewCreateRequest request) {

        if (bookReviewRepository.existsByUserIdAndBookIsbn(
                request.getUserId(), request.getBookIsbn())) {
            throw new IllegalArgumentException("이미 작성한 독후감이 있는 책입니다.");
        }

        BookReview review = BookReview.builder()
                .userId(request.getUserId())
                .bookTitle(request.getBookTitle())
                .bookAuthor(request.getBookAuthor())
                .bookPublisher(request.getBookPublisher())
                .bookCover(request.getBookCover())
                .bookIsbn(request.getBookIsbn())
                .bookCategory(request.getBookCategory())
                .bookDescription(request.getBookDescription())
                .content(request.getContent())
                .rating(request.getRating())
                .build();

        BookReview saved = bookReviewRepository.save(review);
        log.info("독후감 작성 완료 - 사용자 ID: {}, 책: {}", request.getUserId(), request.getBookTitle());

        // 사고유형 분석 + 발제문 생성 자동 체이닝
        thinkingAnalysisService.analyzeReview(saved.getId());
        topicService.generateTopics(saved.getId());

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<BookReviewResponse> getMyReviews(Long userId) {
        return bookReviewRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public BookReviewResponse getReview(Long reviewId) {
        BookReview review = bookReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다. ID: " + reviewId));
        return toResponse(review);
    }

    @Transactional
    public BookReviewResponse updateReview(Long reviewId, Long userId, BookReviewUpdateRequest request) {
        BookReview review = bookReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다. ID: " + reviewId));

        if (!review.getUserId().equals(userId)) {
            throw new IllegalArgumentException("본인의 독후감만 수정할 수 있습니다.");
        }

        review.update(request.getContent(), request.getRating());
        log.info("독후감 수정 완료 - 독후감 ID: {}", reviewId);

        return toResponse(review);
    }

    @Transactional
    public void deleteReview(Long reviewId, Long userId) {
        BookReview review = bookReviewRepository.findById(reviewId)
                .orElseThrow(() -> new IllegalArgumentException("독후감을 찾을 수 없습니다. ID: " + reviewId));

        if (!review.getUserId().equals(userId)) {
            throw new IllegalArgumentException("본인의 독후감만 삭제할 수 있습니다.");
        }

        bookReviewRepository.delete(review);
        log.info("독후감 삭제 완료 - 독후감 ID: {}", reviewId);
    }

    private BookReviewResponse toResponse(BookReview review) {
        return BookReviewResponse.builder()
                .id(review.getId())
                .userId(review.getUserId())
                .bookTitle(review.getBookTitle())
                .bookAuthor(review.getBookAuthor())
                .bookPublisher(review.getBookPublisher())
                .bookCover(review.getBookCover())
                .bookIsbn(review.getBookIsbn())
                .bookCategory(review.getBookCategory())
                .bookDescription(review.getBookDescription())
                .content(review.getContent())
                .rating(review.getRating())
                .createdAt(review.getCreatedAt())
                .updatedAt(review.getUpdatedAt())
                .build();
    }
}