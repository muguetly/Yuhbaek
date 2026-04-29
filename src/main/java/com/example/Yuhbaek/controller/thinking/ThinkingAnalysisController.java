package com.example.Yuhbaek.controller.thinking;

import com.example.Yuhbaek.common.ApiResponse;
import com.example.Yuhbaek.dto.thinking.ThinkingAnalysisResponse;
import com.example.Yuhbaek.service.thinking.ThinkingAnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/thinking-analysis")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "사고유형 분석 API", description = "독후감 기반 사고유형 분석")
public class ThinkingAnalysisController {

    private final ThinkingAnalysisService thinkingAnalysisService;

    @Operation(summary = "독후감 분석", description = "독후감 내용을 분석해 5가지 사고유형 점수를 계산합니다.")
    @PostMapping("/{reviewId}")
    public ResponseEntity<?> analyzeReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            ThinkingAnalysisResponse response = thinkingAnalysisService.analyzeReview(reviewId);
            return ResponseEntity.ok(ApiResponse.ok("독후감 분석이 완료되었습니다.", response));
        } catch (IllegalArgumentException e) {
            log.error("독후감 분석 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("독후감 분석 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("독후감 분석 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "분석 결과 조회", description = "특정 독후감의 사고유형 분석 결과를 조회합니다.")
    @GetMapping("/{reviewId}")
    public ResponseEntity<?> getAnalysis(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            ThinkingAnalysisResponse response = thinkingAnalysisService.getAnalysis(reviewId);
            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (IllegalArgumentException e) {
            log.error("분석 결과 조회 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("분석 결과 조회 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("분석 결과 조회 중 오류가 발생했습니다."));
        }
    }
}