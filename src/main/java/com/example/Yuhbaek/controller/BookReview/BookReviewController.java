package com.example.Yuhbaek.controller.BookReview;

import com.example.Yuhbaek.dto.BookReview.BookReviewCreateRequest;
import com.example.Yuhbaek.dto.BookReview.BookReviewUpdateRequest;
import com.example.Yuhbaek.dto.BookReview.BookReviewResponse;
import com.example.Yuhbaek.service.BookReview.BookReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/book-reviews")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "독후감 API", description = "독후감 작성/조회/수정/삭제 API")
public class BookReviewController {

    private final BookReviewService bookReviewService;

    /**
     * 독후감 작성
     */
    @Operation(summary = "독후감 작성", description = "책을 선택하고 독후감을 작성합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "작성 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청"),
            @ApiResponse(responseCode = "404", description = "사용자를 찾을 수 없음")
    })
    @PostMapping
    public ResponseEntity<?> createReview(
            @RequestBody BookReviewCreateRequest request) {
        try {
            BookReviewResponse response = bookReviewService.createReview(request);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "독후감이 작성되었습니다.");
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("독후감 작성 실패 (잘못된 요청): {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("독후감 작성 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "독후감 작성 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    /**
     * 내 독후감 전체 조회
     */
    @Operation(summary = "내 독후감 전체 조회", description = "사용자의 독후감 목록을 조회합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "404", description = "사용자를 찾을 수 없음")
    })
    @GetMapping
    public ResponseEntity<?> getMyReviews(
            @Parameter(description = "사용자 ID", required = true)
            @RequestParam Long userId) {
        try {
            List<BookReviewResponse> reviews = bookReviewService.getMyReviews(userId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", reviews);

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error("독후감 조회 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "독후감 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    /**
     * 독후감 단건 조회
     */
    @Operation(summary = "독후감 단건 조회", description = "특정 독후감을 조회합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "404", description = "독후감을 찾을 수 없음")
    })
    @GetMapping("/{reviewId}")
    public ResponseEntity<?> getReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            BookReviewResponse response = bookReviewService.getReview(reviewId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("독후감 단건 조회 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("독후감 단건 조회 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "독후감 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    /**
     * 독후감 수정
     */
    @Operation(summary = "독후감 수정", description = "독후감 내용과 별점을 수정합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "수정 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청"),
            @ApiResponse(responseCode = "404", description = "독후감을 찾을 수 없음")
    })
    @PutMapping("/{reviewId}")
    public ResponseEntity<?> updateReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId,

            @Parameter(description = "사용자 ID", required = true)
            @RequestParam Long userId,

            @RequestBody BookReviewUpdateRequest request) {
        try {
            BookReviewResponse response = bookReviewService.updateReview(reviewId, userId, request);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "독후감이 수정되었습니다.");
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("독후감 수정 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("독후감 수정 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "독후감 수정 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    /**
     * 독후감 삭제
     */
    @Operation(summary = "독후감 삭제", description = "독후감을 삭제합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "삭제 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청"),
            @ApiResponse(responseCode = "404", description = "독후감을 찾을 수 없음")
    })
    @DeleteMapping("/{reviewId}")
    public ResponseEntity<?> deleteReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId,

            @Parameter(description = "사용자 ID", required = true)
            @RequestParam Long userId) {
        try {
            bookReviewService.deleteReview(reviewId, userId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "독후감이 삭제되었습니다.");

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("독후감 삭제 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("독후감 삭제 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "독후감 삭제 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }
}