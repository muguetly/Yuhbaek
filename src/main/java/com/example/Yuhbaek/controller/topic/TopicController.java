package com.example.Yuhbaek.controller.topic;

import com.example.Yuhbaek.common.ApiResponse;
import com.example.Yuhbaek.dto.topic.TopicResponse;
import com.example.Yuhbaek.service.topic.TopicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/topics")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "발제문 API", description = "독후감 분석 결과 기반 발제문 생성")
public class TopicController {

    private final TopicService topicService;

    @Operation(summary = "발제문 생성", description = "독후감 분석 결과를 기반으로 발제문 3개를 생성합니다.")
    @PostMapping("/{reviewId}")
    public ResponseEntity<?> generateTopics(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            List<TopicResponse> responses = topicService.generateTopics(reviewId);
            return ResponseEntity.ok(ApiResponse.ok("발제문 3개가 생성되었습니다.", responses));
        } catch (IllegalArgumentException e) {
            log.error("발제문 생성 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("발제문 생성 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("발제문 생성 중 오류가 발생했습니다."));
        }
    }

    @Operation(summary = "발제문 조회", description = "특정 독후감의 발제문 목록을 조회합니다.")
    @GetMapping("/{reviewId}")
    public ResponseEntity<?> getTopics(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            List<TopicResponse> responses = topicService.getTopics(reviewId);
            return ResponseEntity.ok(ApiResponse.ok(responses));
        } catch (Exception e) {
            log.error("발제문 조회 실패: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(ApiResponse.fail("발제문 조회 중 오류가 발생했습니다."));
        }
    }
}