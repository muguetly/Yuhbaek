package com.example.Yuhbaek.controller.aichat;

import com.example.Yuhbaek.dto.aichat.AIChatRoomCreateRequest;
import com.example.Yuhbaek.dto.aichat.AIChatRoomResponse;
import com.example.Yuhbaek.service.aichat.AIChatRoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/aichat/rooms")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "AI 채팅방 API", description = "발제문 선택 후 AI 채팅방 생성")
public class AIChatRoomController {

    private final AIChatRoomService aiChatRoomService;

    @Operation(summary = "AI 채팅방 생성", description = "사용자가 선택한 발제문으로 AI 채팅방을 생성합니다.")
    @PostMapping
    public ResponseEntity<?> createRoom(@RequestBody AIChatRoomCreateRequest request) {
        try {
            AIChatRoomResponse response = aiChatRoomService.createRoom(request);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "AI 채팅방이 생성되었습니다.");
            result.put("data", response);

            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            log.error("채팅방 생성 실패: {}", e.getMessage());

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());

            return ResponseEntity.badRequest().body(result);

        } catch (Exception e) {
            log.error("채팅방 생성 실패", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "채팅방 생성 중 오류가 발생했습니다.");

            return ResponseEntity.status(500).body(result);
        }
    }
}