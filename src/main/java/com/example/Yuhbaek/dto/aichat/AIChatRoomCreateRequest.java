package com.example.Yuhbaek.dto.aichat;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AIChatRoomCreateRequest {
    private Long userId;
    private Long reviewId;
    private Long topicId; //사용자가 선택한 발제문 ID
}