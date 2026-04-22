package com.example.Yuhbaek.dto.aichat;

import lombok.*;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AIChatRoomResponse {
    private Long roomId;
    private Long userId;
    private Long reviewId;
    private Long topicId;
    private String title;
    private String selectedQuestion;
}