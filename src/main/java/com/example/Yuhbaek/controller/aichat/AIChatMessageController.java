package com.example.Yuhbaek.controller.aichat;

import com.example.Yuhbaek.dto.aichat.AIChatExchangeResponse;
import com.example.Yuhbaek.dto.aichat.AIChatMessageCreateRequest;
import com.example.Yuhbaek.dto.aichat.AIChatMessageResponse;
import com.example.Yuhbaek.service.aichat.AIChatMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/aichat/rooms/{roomId}/messages")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "AI 채팅 메시지 API", description = "AI 채팅 메시지 전송 및 조회")
public class AIChatMessageController {

    private final AIChatMessageService aiChatMessageService;

    @Operation(summary = "메시지 전송", description = "사용자 메시지를 저장하고 AI 응답을 생성합니다.")
    @PostMapping
    public ResponseEntity<?> sendMessage(
            @Parameter(description = "채팅방 ID", required = true)
            @PathVariable Long roomId,
            @RequestBody AIChatMessageCreateRequest request) {
        try {
            AIChatExchangeResponse response = aiChatMessageService.sendMessage(roomId, request);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "메시지가 전송되었습니다.");
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("메시지 전송 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("메시지 전송 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "메시지 전송 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }

    @Operation(summary = "채팅 메시지 조회", description = "채팅방의 전체 메시지를 조회합니다.")
    @GetMapping
    public ResponseEntity<?> getMessages(
            @Parameter(description = "채팅방 ID", required = true)
            @PathVariable Long roomId) {
        try {
            List<AIChatMessageResponse> responses = aiChatMessageService.getMessages(roomId);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("data", responses);

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error("메시지 조회 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "메시지 조회 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }
}