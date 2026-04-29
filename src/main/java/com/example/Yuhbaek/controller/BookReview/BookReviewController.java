package com.example.Yuhbaek.controller.BookReview;

import com.example.Yuhbaek.common.ApiResponse;
import com.example.Yuhbaek.dto.BookReview.BookReviewCreateRequest;
import com.example.Yuhbaek.dto.BookReview.BookReviewUpdateRequest;
import com.example.Yuhbaek.dto.BookReview.BookReviewResponse;
import com.example.Yuhbaek.service.BookReview.BookReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/book-reviews")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "독후감 API", description = "독후감 작성/조회/수정/삭제 API")
public class BookReviewController {

    private final BookReviewService bookReviewService;

    @Operation(summary = "독후감 작성", description = "책을 선택하고 독후감을 작성합니다.")
    @PostMapping
    public ResponseEntity<?> createReview(@RequestBody BookReviewCreateRequest request) {
        try {
            BookReviewResponse response = bookReviewService.createReview(request);
            return ResponseEntity.ok(ApiResponse.ok("독후감이 작성되었습니다.", response));
        } catch (IllegalArgumentException e) {
            log.error("독후감 작성 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("독후감 작성 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("독후감 작성 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "내 독후감 전체 조회", description = "사용자의 독후감 목록을 조회합니다.")
    @GetMapping
    public ResponseEntity<?> getMyReviews(
            @Parameter(description = "사용자 ID", required = true)
            @RequestParam Long userId) {
        try {
            List<BookReviewResponse> reviews = bookReviewService.getMyReviews(userId);
            return ResponseEntity.ok(ApiResponse.ok(reviews));
        } catch (Exception e) {
            log.error("독후감 조회 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("독후감 조회 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "독후감 단건 조회", description = "특정 독후감을 조회합니다.")
    @GetMapping("/{reviewId}")
    public ResponseEntity<?> getReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            BookReviewResponse response = bookReviewService.getReview(reviewId);
            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (IllegalArgumentException e) {
            log.error("독후감 단건 조회 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("독후감 단건 조회 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("독후감 조회 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "독후감 수정", description = "독후감 내용과 별점을 수정합니다.")
    @PutMapping("/{reviewId}")
    public ResponseEntity<?> updateReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId,
            @Parameter(description = "사용자 ID", required = true)
            @RequestParam Long userId,
            @RequestBody BookReviewUpdateRequest request) {
        try {
            BookReviewResponse response = bookReviewService.updateReview(reviewId, userId, request);
            return ResponseEntity.ok(ApiResponse.ok("독후감이 수정되었습니다.", response));
        } catch (IllegalArgumentException e) {
            log.error("독후감 수정 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("독후감 수정 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("독후감 수정 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "독후감 삭제", description = "독후감을 삭제합니다.")
    @DeleteMapping("/{reviewId}")
    public ResponseEntity<?> deleteReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId,
            @Parameter(description = "사용자 ID", required = true)
            @RequestParam Long userId) {
        try {
            bookReviewService.deleteReview(reviewId, userId);
            return ResponseEntity.ok(ApiResponse.ok("독후감이 삭제되었습니다.", null));
        } catch (IllegalArgumentException e) {
            log.error("독후감 삭제 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("독후감 삭제 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("독후감 삭제 중 오류가 발생했습니다."));
        }
    }
}