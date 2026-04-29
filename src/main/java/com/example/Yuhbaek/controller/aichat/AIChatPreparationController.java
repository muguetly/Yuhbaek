package com.example.Yuhbaek.controller.aichat;

import com.example.Yuhbaek.common.ApiResponse;
import com.example.Yuhbaek.dto.topic.TopicResponse;
import com.example.Yuhbaek.service.aichat.AIChatPreparationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/aichat")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "AI 채팅 준비 API", description = "AI 채팅 진입 전 분석/발제문 준비")
public class AIChatPreparationController {

    private final AIChatPreparationService aiChatPreparationService;

    @Operation(summary = "AI 채팅용 발제문 준비")
    @PostMapping("/reviews/{reviewId}/prepare")
    public ResponseEntity<?> prepareTopics(
            @Parameter(description = "독후감 ID", required = true)
            @PathVariable Long reviewId) {
        try {
            List<TopicResponse> topics = aiChatPreparationService.prepareTopics(reviewId);
            return ResponseEntity.ok(ApiResponse.ok("AI 채팅 준비가 완료되었습니다.", topics));
        } catch (IllegalArgumentException e) {
            log.error("AI 채팅 준비 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("AI 채팅 준비 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("AI 채팅 준비 중 오류가 발생했습니다."));
        }
    }


}