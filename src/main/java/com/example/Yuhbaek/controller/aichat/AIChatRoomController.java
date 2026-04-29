package com.example.Yuhbaek.controller.aichat;

import com.example.Yuhbaek.common.ApiResponse;
import com.example.Yuhbaek.dto.aichat.AIChatRoomCreateRequest;
import com.example.Yuhbaek.dto.aichat.AIChatRoomResponse;
import com.example.Yuhbaek.service.aichat.AIChatRoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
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
            return ResponseEntity.ok(ApiResponse.ok("AI 채팅방이 생성되었습니다.", response));
        } catch (IllegalArgumentException e) {
            log.error("채팅방 생성 실패: {}", e.getMessage());
            return ResponseEntity.badRequest().body(ApiResponse.fail(e.getMessage()));
        } catch (Exception e) {
            log.error("채팅방 생성 실패", e);
            return ResponseEntity.status(500).body(ApiResponse.fail("채팅방 생성 중 오류가 발생했습니다."));
        }
    }
    @GetMapping("/rooms")
    public ResponseEntity<?> getRooms(
            @RequestParam(required = false) String status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(List.of()));
    }

}