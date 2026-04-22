package com.example.Yuhbaek.controller.thinking;

import com.example.Yuhbaek.dto.thinking.ThinkingAnalysisResponse;
import com.example.Yuhbaek.service.thinking.ThinkingAnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/thinking-analysis")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "사고유형 분석 API", description = "독후감 기반 사고유형 분석")
public class ThinkingAnalysisController {

    private final ThinkingAnalysisService thinkingAnalysisService;

    @Operation(summary = "독후감 분석", description = "독후감 내용을 분석해 5가지 사고유형 점수를 계산합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "분석 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청"),
            @ApiResponse(responseCode = "500", description = "서버 오류")
    })
    @PostMapping("/{reviewId}")
    public ResponseEntity<?> analyzeReview(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            ThinkingAnalysisResponse response = thinkingAnalysisService.analyzeReview(reviewId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "독후감 분석이 완료되었습니다.");
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("독후감 분석 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("독후감 분석 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "독후감 분석 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    @Operation(summary = "분석 결과 조회", description = "특정 독후감의 사고유형 분석 결과를 조회합니다.")
    @GetMapping("/{reviewId}")
    public ResponseEntity<?> getAnalysis(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            ThinkingAnalysisResponse response = thinkingAnalysisService.getAnalysis(reviewId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("분석 결과 조회 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("분석 결과 조회 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "분석 결과 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }
}