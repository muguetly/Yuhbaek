package com.example.Yuhbaek.controller.topic;

import com.example.Yuhbaek.dto.topic.TopicResponse;
import com.example.Yuhbaek.service.topic.TopicService;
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
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/topics")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "발제문 API", description = "독후감 분석 결과 기반 발제문 생성")
public class TopicController {

    private final TopicService topicService;

    @Operation(summary = "발제문 생성", description = "독후감 분석 결과를 기반으로 발제문 3개를 생성합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "생성 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청"),
            @ApiResponse(responseCode = "500", description = "서버 오류")
    })
    @PostMapping("/{reviewId}")
    public ResponseEntity<?> generateTopics(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            List<TopicResponse> responses = topicService.generateTopics(reviewId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "발제문 3개가 생성되었습니다.");
            result.put("data", responses);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("발제문 생성 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("발제문 생성 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "발제문 생성 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    @Operation(summary = "발제문 조회", description = "특정 독후감의 발제문 목록을 조회합니다.")
    @GetMapping("/{reviewId}")
    public ResponseEntity<?> getTopics(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            List<TopicResponse> responses = topicService.getTopics(reviewId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", responses);

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error("발제문 조회 실패: {}", e.getMessage(), e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "발제문 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }
}